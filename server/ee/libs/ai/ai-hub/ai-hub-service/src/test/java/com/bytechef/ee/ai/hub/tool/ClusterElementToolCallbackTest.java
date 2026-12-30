/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.connection.AgentConnectionLister;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.connection.tool.WorkspaceAgentConnectionLister;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.exception.AgentToolOnlyException;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.tool.PropertyOptionsResolver;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementToolCallbackTest {

    private static final long WORKSPACE_ID = 7L;
    private static final long OTHER_WORKSPACE_ID = 8L;
    private static final long ENVIRONMENT_ID = 1L;
    private static final long USER_ID = 3L;

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade =
        mock(ClusterElementDefinitionFacade.class);
    private final ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);
    private final ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
    private final WorkspaceConnectionFacade workspaceConnectionFacade = mock(WorkspaceConnectionFacade.class);

    private ClusterElementToolCallback clusterElementToolCallback;
    private WorkspaceAgentConnectionLister workspaceAgentConnectionLister;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

        when(securityContextRehydrator.withUserSecurityContext(any(), any()))
            .thenAnswer(invocation -> invocation.getArgument(1, Supplier.class)
                .get());

        workspaceAgentConnectionLister = new WorkspaceAgentConnectionLister(
            workspaceConnectionFacade, new PropertyOptionsResolver(securityContextRehydrator));

        clusterElementToolCallback = createClusterElementToolCallback(List.of());
    }

    @Test
    void testABlockingComponentRuleDeniesTheCallWithoutRunningTheTool() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(componentRuleEnforcer.enforceBeforeCall(any()))
            .thenReturn(new Decision.Block("Tool 'sendMessage' of component 'slack' was blocked.", List.of()));

        ClusterElementToolCallback ruleEnforcingToolCallback = createClusterElementToolCallback(
            List.of(componentRuleEnforcer));

        String result = ruleEnforcingToolCallback.call("{\"text\":\"hi\"}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("was blocked");
        verifyNothingExecuted();

        ArgumentCaptor<ToolCall> toolCallArgumentCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallArgumentCaptor.capture());

        ToolCall toolCall = toolCallArgumentCaptor.getValue();

        assertThat(toolCall.componentName()).isEqualTo("slack");
        assertThat(toolCall.toolName()).isEqualTo("sendMessage");
        assertThat(toolCall.toolCallName()).isEqualTo("slack_sendMessage");
        assertThat(toolCall.inputParameters()).isEqualTo(Map.of("text", "hi"));
        assertThat(toolCall.connectionId()).isEqualTo(11L);
        assertThat(toolCall.workspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
    }

    @Test
    void testADisabledToolIsRefusedBeforeAConnectionIsAskedForAndBeforeAnyRule() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";

        doThrow(new ComponentDisabledException(message, mock(ErrorType.class))).when(clusterElementDefinitionFacade)
            .checkToolEnabled("slack", 1, "sendMessage");

        ClusterElementToolCallback ruleEnforcingToolCallback = createClusterElementToolCallback(
            List.of(componentRuleEnforcer));

        String result = ruleEnforcingToolCallback.call("{\"text\":\"hi\"}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains(message)
            .doesNotContain("connectionRequired");
        verifyNoInteractions(workspaceConnectionFacade, componentRuleEnforcer);
        verifyNothingExecuted();
    }

    @Test
    void testAFailedCheckRefusesTheToolWithoutTechnicalText() {
        doThrow(new IllegalStateException("ERROR: relation component_policy does not exist"))
            .when(clusterElementDefinitionFacade)
            .checkToolEnabled("slack", 1, "sendMessage");

        String result = clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains("The tool was not run because ByteChef could not check whether an administrator disabled it.")
            .doesNotContain("component_policy", "IllegalStateException");
        verifyNoInteractions(workspaceConnectionFacade);
        verifyNothingExecuted();
    }

    @Test
    void testAComponentRuleRequiringApprovalDeniesTheCallBecauseTheChatCannotPause() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(componentRuleEnforcer.enforceBeforeCall(any()))
            .thenReturn(
                new Decision.RequireApproval(
                    List.of(7L), "Approve tool call: slack_sendMessage", "Rule 7", Instant.now(), List.of(), List.of(),
                    null, null));

        ClusterElementToolCallback ruleEnforcingToolCallback = createClusterElementToolCallback(
            List.of(componentRuleEnforcer));

        String result = ruleEnforcingToolCallback.call("{\"text\":\"hi\"}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("Approve tool call: slack_sendMessage")
            .contains("cannot pause for an approval");
        verifyNothingExecuted();
    }

    @Test
    void testAnAllowedCallRunsTheToolAndRecordsTheAfterPhase() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), anyMap(), eq(11L), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION)))
                .thenReturn(Map.of("ok", true));

        ClusterElementToolCallback ruleEnforcingToolCallback = createClusterElementToolCallback(
            List.of(componentRuleEnforcer));

        String result = ruleEnforcingToolCallback.call("{\"text\":\"hi\"}", toolContext(WORKSPACE_ID));

        assertThat(result).isEqualTo("{\"ok\":true}");
        verify(componentRuleEnforcer).recordAfterCall(any(), eq(Map.of("ok", true)));
    }

    @Test
    void testADisabledToolTellsTheModelThatAnAdministratorDisabledIt() {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));

        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(clusterElementDefinitionFacade.executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any()))
                .thenThrow(componentDisabledException);

        String result = clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(JsonUtils.readMap(result)).isEqualTo(Map.of("error", message));
    }

    @Test
    void testRunsWithTheOnlyConnectionOfTheChatsWorkspaceAndEnvironment() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(workspaceConnectionFacade.getConnections(eq(OTHER_WORKSPACE_ID), anyString(), any(), any(), any()))
            .thenReturn(List.of(connection(22L, "Other Slack")));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), anyMap(), eq(11L), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION)))
                .thenReturn(Map.of("ok", true));

        String result = clusterElementToolCallback.call("{\"text\":\"hi\"}", toolContext(WORKSPACE_ID));

        assertThat(result).isEqualTo("{\"ok\":true}");
        verify(clusterElementDefinitionFacade).executeTool(
            "slack", 1, "sendMessage", Map.of("text", "hi"), 11L, ENVIRONMENT_ID, PlatformType.AUTOMATION);
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), eq(22L), anyLong(), any());
    }

    @Test
    void testAConnectionOfAnotherWorkspaceIsNeitherFoundNorUsed() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of());
        when(workspaceConnectionFacade.getConnections(eq(OTHER_WORKSPACE_ID), anyString(), any(), any(), any()))
            .thenReturn(List.of(connection(22L, "Other Slack")));

        String result = clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(result).contains("\"connectionRequired\":true");
        verify(workspaceConnectionFacade, never()).getConnections(
            eq(OTHER_WORKSPACE_ID), anyString(), any(), any(), any());
        verifyNothingExecuted();
    }

    @Test
    void testTwoConnectionsAreReportedInsteadOfPickingOne() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack"), connection(12L, "Ops Slack")));

        String result = clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains("\"connectionAmbiguous\":true")
            .contains("Team Slack")
            .contains("Ops Slack")
            .contains("\"id\":11")
            .contains("\"id\":12")
            .contains("connectionId");
        verifyNothingExecuted();
    }

    @Test
    void testTheConnectionChosenByIdRunsWithoutTheReservedArgument() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack"), connection(12L, "Ops Slack")));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), anyMap(), eq(12L), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION)))
                .thenReturn(Map.of("ok", true));

        String result = clusterElementToolCallback.call(
            "{\"text\":\"hi\",\"connectionId\":12}", toolContext(WORKSPACE_ID));

        assertThat(result).isEqualTo("{\"ok\":true}");
        verify(clusterElementDefinitionFacade).executeTool(
            "slack", 1, "sendMessage", Map.of("text", "hi"), 12L, ENVIRONMENT_ID, PlatformType.AUTOMATION);
    }

    @Test
    void testAToolThatWorksOnlyInAnAgentSaysSo() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack")));
        when(clusterElementDefinitionFacade.executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any()))
                .thenThrow(new AgentToolOnlyException("slack", "sendMessage", Map.of()));

        String result = clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(result).contains("works only as a tool of an AI agent in a workflow");
    }

    @Test
    void testAChosenConnectionOutsideTheChatsWorkspaceIsRejected() {
        when(workspaceConnectionFacade.getConnections(WORKSPACE_ID, "slack", null, ENVIRONMENT_ID, null))
            .thenReturn(List.of(connection(11L, "Team Slack"), connection(12L, "Ops Slack")));
        when(workspaceConnectionFacade.getConnections(eq(OTHER_WORKSPACE_ID), anyString(), any(), any(), any()))
            .thenReturn(List.of(connection(22L, "Other Slack")));

        String result = clusterElementToolCallback.call("{\"connectionId\":22}", toolContext(WORKSPACE_ID));

        assertThat(result)
            .contains("\"connectionNotFound\":true")
            .contains("\"id\":11")
            .doesNotContain("Other Slack");
        verifyNothingExecuted();
    }

    @Test
    void testInputSchemaOffersTheConnectionIdOnlyForComponentsWithAConnection() {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getProperties()).thenReturn(List.of());
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        assertThat(clusterElementToolCallback.getToolDefinition()
            .inputSchema()).contains("\"connectionId\"");

        ConnectionDefinitionService noConnectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(noConnectionDefinitionService.getConnectionDefinition("slack", 1))
            .thenThrow(new NoSuchElementException("no connection"));

        ClusterElementToolCallback withoutConnection = new ClusterElementToolCallback(
            "slack_sendMessage", "Send a Slack message", "slack", 1, "sendMessage", clusterElementDefinitionService,
            clusterElementDefinitionFacade, noConnectionDefinitionService, mock(AgentConnectionLister.class),
            List.of());

        assertThat(withoutConnection.getToolDefinition()
            .inputSchema()).doesNotContain("\"connectionId\"");
    }

    @Test
    void testAComponentWithoutAConnectionRunsWithoutLookingOneUp() {
        when(connectionDefinitionService.getConnectionDefinition("slack", 1))
            .thenThrow(new NoSuchElementException("no connection"));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), anyMap(), isNull(), eq(ENVIRONMENT_ID), eq(PlatformType.AUTOMATION)))
                .thenReturn("done");

        assertThat(clusterElementToolCallback.call("{}", toolContext(WORKSPACE_ID))).isEqualTo("\"done\"");
        verifyNoInteractions(workspaceConnectionFacade);
    }

    @Test
    void testACallWithoutAWorkspaceRunsNothing() {
        String result = clusterElementToolCallback.call("{}", new ToolContext(Map.of()));

        assertThat(result).contains("\"error\"");
        verifyNoInteractions(workspaceConnectionFacade);
        verifyNothingExecuted();
    }

    @Test
    void testInputSchemaIsGeneratedLazilyAndCached() {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getProperties()).thenReturn(List.of());
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        verifyNoInteractions(clusterElementDefinitionService);

        assertThat(clusterElementToolCallback.getToolDefinition()
            .name()).isEqualTo("slack_sendMessage");
        assertThat(clusterElementToolCallback.getToolDefinition()
            .inputSchema()).isNotNull();

        verify(clusterElementDefinitionService, times(1)).getClusterElementDefinition("slack", 1, "sendMessage");
    }

    @Test
    void testInputSchemaDegradesToAnEmptyObjectWhenItCannotBeGenerated() {
        when(connectionDefinitionService.getConnectionDefinition("slack", 1))
            .thenThrow(new NoSuchElementException("no connection"));
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenThrow(new IllegalStateException("malformed property tree"));

        assertThat(clusterElementToolCallback.getToolDefinition()
            .inputSchema()).isEqualTo(ClusterElementToolCallback.EMPTY_INPUT_SCHEMA);
        assertThat(clusterElementToolCallback.getToolDefinition()
            .inputSchema()).isEqualTo(ClusterElementToolCallback.EMPTY_INPUT_SCHEMA);

        verify(clusterElementDefinitionService, times(1)).getClusterElementDefinition("slack", 1, "sendMessage");
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), anyLong(), anyLong(), any());
    }

    private ClusterElementToolCallback createClusterElementToolCallback(
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        return new ClusterElementToolCallback(
            "slack_sendMessage", "Send a Slack message", "slack", 1, "sendMessage", clusterElementDefinitionService,
            clusterElementDefinitionFacade, connectionDefinitionService, workspaceAgentConnectionLister,
            componentRuleEnforcers);
    }

    private static ToolContext toolContext(long workspaceId) {
        return new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(workspaceId)
                .userId(USER_ID)
                .environmentId(ENVIRONMENT_ID)
                .conversationId("thread-1")
                .build()
                .toToolContext());
    }

    private static ConnectionDTO connection(long id, String name) {
        return ConnectionDTO.builder()
            .id(id)
            .name(name)
            .active(true)
            .environmentId((int) ENVIRONMENT_ID)
            .status(ConnectionStatus.ACTIVE)
            .build();
    }

    private void verifyNothingExecuted() {
        verify(clusterElementDefinitionFacade, never()).executeTool(
            anyString(), anyInt(), anyString(), anyMap(), any(), anyLong(), any());
    }
}
