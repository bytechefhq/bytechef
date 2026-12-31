/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.facade;

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.ee.embedded.ai.mcp.server.facade.EmbeddedMcpToolCallback.INTEGRATION_ID_META_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.server.config.EmbeddedMcpServerIntTestConfiguration;
import com.bytechef.ee.embedded.ai.mcp.service.McpAutomationProjectConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserMcpAutomationResolver;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.JwtTokenService;
import com.bytechef.encryption.Encryption;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ErrorType;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.external.invocation.config.ExternalInvocationConfiguration;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.repository.McpComponentRepository;
import com.bytechef.platform.mcp.repository.McpServerRepository;
import com.bytechef.platform.mcp.repository.McpToolRepository;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = {
        EmbeddedMcpServerIntTestConfiguration.class, EmbeddedMcpToolFacadeIntTest.FacadeIntTestConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true"
    })
@RecordApplicationEvents
class EmbeddedMcpToolFacadeIntTest {

    private static final List<? extends Property> CHANNEL_OPTIONS_PROPERTIES = List.of(
        Property.toProperty(
            string("channel").options(
                (com.bytechef.component.definition.ClusterElementDefinition.OptionsFunction<String>) (
                    inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
                    context) -> List.of())));
    private static final Map<String, Object> CHANNEL_TOOL_PARAMETERS = Map.of(
        "channel", new FromAiResult("channel", "STRING", null, null, List.<Object>of("stale"), true));
    private static final String CLUSTER_ELEMENT_DESCRIPTION =
        "The POST method submits an entity to the specified resource.";
    private static final String CONNECTED_EXTERNAL_USER_ID = "external-user";
    private static final List<? extends Property> DEFAULTED_PROPERTIES = List.of(
        Property.toProperty(integer("length").defaultValue(8)),
        Property.toProperty(string("text").defaultValue("default")),
        Property.toProperty(object("body").properties(string("content"), string("format").defaultValue("text"))));
    private static final String NEW_WORKFLOW_CALL_TRIGGER_NAME = "newWorkflowCall_1";
    private static final String UNCONNECTED_EXTERNAL_USER_ID = "external-user-1";
    private static final String WORKFLOW_DESCRIPTION = "Sends an email to a customer";

    @Autowired
    private ApplicationEvents applicationEvents;

    @MockitoBean
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @MockitoBean
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @MockitoBean
    private ComponentDefinitionService componentDefinitionService;

    @MockitoBean
    private ConnectedUserMcpAutomationResolver connectedUserMcpAutomationResolver;

    @Autowired
    private EmbeddedMcpToolFacade embeddedMcpToolFacade;

    @Autowired
    private Encryption encryption;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JobCompletionAwaiter jobCompletionAwaiter;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoSpyBean
    private McpComponentService mcpComponentService;

    @Autowired
    private McpComponentRepository mcpComponentRepository;

    @Autowired
    private McpIntegrationComponentService mcpIntegrationComponentService;

    @Autowired
    private McpIntegrationInstanceConfigurationService mcpIntegrationInstanceConfigurationService;

    @MockitoSpyBean
    private McpIntegrationInstanceToolService mcpIntegrationInstanceToolService;

    @Autowired
    private McpServerRepository mcpServerRepository;

    @MockitoSpyBean
    private McpServerService mcpServerService;

    @Autowired
    private McpToolRepository mcpToolRepository;

    @MockitoBean
    private PrincipalJobFacade principalJobFacade;

    @MockitoBean
    private TaskExecutionService taskExecutionService;

    @MockitoBean
    private TaskFileStorage taskFileStorage;

    private long workflowConnectedUserId;
    private long integrationInstanceId;
    private long mcpServerId;
    private String workflowId;

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM mcp_integration_component");
        jdbcTemplate.update("DELETE FROM mcp_integration_instance_workflow");
        jdbcTemplate.update("DELETE FROM mcp_integration_instance_configuration_workflow");
        jdbcTemplate.update("DELETE FROM mcp_integration_instance_configuration");
        jdbcTemplate.update("DELETE FROM mcp_integration_instance_tool");
        jdbcTemplate.update("DELETE FROM integration_instance_workflow");
        jdbcTemplate.update("DELETE FROM integration_instance");
        jdbcTemplate.update("DELETE FROM integration_instance_configuration_workflow");
        jdbcTemplate.update("DELETE FROM integration_instance_configuration");
        jdbcTemplate.update("DELETE FROM integration");
        jdbcTemplate.update("DELETE FROM connected_user");
        jdbcTemplate.update("DELETE FROM connection");
        jdbcTemplate.update("DELETE FROM workflow");

        mcpToolRepository.deleteAll();
        mcpComponentRepository.deleteAll();
        mcpServerRepository.deleteAll();
    }

    @Test
    void testClusterElementToolNameFallsBackToTheClusterElement() {
        ToolDefinition toolDefinition = getClusterElementToolDefinition(Map.of());

        assertThat(toolDefinition.name()).isEqualTo("HTTPCLIENT_POST");
    }

    @Test
    void testClusterElementToolNameUsesTheConfiguredName() {
        ToolDefinition toolDefinition = getClusterElementToolDefinition(Map.of("toolName", "postThing"));

        assertThat(toolDefinition.name()).isEqualTo("postThing");
    }

    @Test
    void testClusterElementToolDescriptionFallsBackToTheClusterElement() {
        ToolDefinition toolDefinition = getClusterElementToolDefinition(Map.of());

        assertThat(toolDefinition.description()).isEqualTo(CLUSTER_ELEMENT_DESCRIPTION);
    }

    @Test
    void testClusterElementToolDescriptionUsesTheConfiguredDescription() {
        ToolDefinition toolDefinition = getClusterElementToolDefinition(Map.of("toolDescription", "Posts a thing"));

        assertThat(toolDefinition.description()).isEqualTo("Posts a thing");
    }

    @Test
    void testClusterElementToolDescriptionFallsBackWhenTheConfiguredDescriptionIsBlank() {
        ToolDefinition toolDefinition = getClusterElementToolDefinition(Map.of("toolDescription", "   "));

        assertThat(toolDefinition.description()).isEqualTo(CLUSTER_ELEMENT_DESCRIPTION);
    }

    @Test
    void testGetFunctionToolCallbackReturnsNullWhenToolDisabled() {
        McpTool disabledMcpTool = saveMcpTool("disabled-tool", Map.of(), false);

        assertThat(
            embeddedMcpToolFacade.getFunctionToolCallback(
                disabledMcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null))
                    .isNull();

        verifyNoInteractions(mcpComponentService, clusterElementDefinitionService, mcpIntegrationInstanceToolService);
    }

    @Test
    void testGetFunctionToolCallbackReturnsNullForAToolThatReturnsASetOfTools() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(List.of()).when(clusterElementDefinition)
            .getProperties();

        when(clusterElementDefinition.getComponentName()).thenReturn("httpClient");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("post");
        when(clusterElementDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition("httpClient", 1, "post"))
            .thenReturn(clusterElementDefinition);

        assertThat(
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null))
                    .isNull();
    }

    @Test
    void testClusterElementToolCallReadsMcpServerWithoutWorkspacePermissionChecks() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), UNCONNECTED_EXTERNAL_USER_ID);

        boolean[] executedSkippingChecks = {
            true
        };

        doAnswer(invocation -> {
            if (!AutomationAuthorizationContext.isSkipChecks()) {
                throw new IllegalStateException("Access Denied");
            }

            return invocation.callRealMethod();
        }).when(mcpServerService)
            .getMcpServer(anyLong());
        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));
        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenAnswer(invocation -> {
                    executedSkippingChecks[0] = AutomationAuthorizationContext.isSkipChecks();

                    return Map.of("ok", true);
                });

        functionToolCallback.call("{}");

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED));

        assertThat(executedSkippingChecks[0]).isFalse();
        assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
    }

    @Test
    void testAnonymousCallOfConnectionRequiringClusterElementToolFailsWithClearError() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), null);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition("httpClient", 1)).thenReturn(componentDefinition);

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .hasStackTraceContaining("The httpClient tool requires a connected user");

        verify(jwtTokenService, never()).generateJwtToken(any(), anyLong(), anyInt(), anyLong(), any());
        verify(clusterElementDefinitionFacade, never()).executeTool(
            any(), anyInt(), any(), any(), any(), anyLong(), any());

        assertThat(getExternalInvocationEvents()).isEmpty();
    }

    @Test
    void testTheCallerIsToldThatAClusterElementToolIsDisabled() {
        String message = "Component 'httpClient' is disabled by an administrator and cannot be executed.";
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));

        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), null);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));
        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenThrow(componentDisabledException);

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage(message);
    }

    @Test
    void testAnonymousCallOfConnectionlessClusterElementToolExecutes() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), null);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));
        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenReturn(Map.of("ok", true));

        functionToolCallback.call("{}");

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED));
    }

    @Test
    void testClusterElementToolCallFillsMissingDefaultedParameter() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), null, DEFAULTED_PROPERTIES);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));

        functionToolCallback.call("{}");

        assertThat(captureExecutedToolParameters())
            .containsEntry("length", 8L)
            .containsEntry("text", "default")
            .containsEntry("body", Map.of("format", "text"));
    }

    @Test
    void testClusterElementToolCallLetsSavedValuesAndModelArgumentsWinOverDefaults() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of("text", "saved", "body", Map.of("content", "x")), null, DEFAULTED_PROPERTIES);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));

        functionToolCallback.call("{\"length\": 12}");

        assertThat(captureExecutedToolParameters())
            .containsEntry("length", 12)
            .containsEntry("text", "saved")
            .containsEntry("body", Map.of("content", "x", "format", "text"));
    }

    @Test
    void testClusterElementToolCallKeepsExplicitlyClearedSavedValuesOverDefaults() {
        Map<String, Object> savedBody = new HashMap<>();

        savedBody.put("format", null);

        Map<String, Object> savedParameters = new HashMap<>();

        savedParameters.put("text", null);
        savedParameters.put("body", savedBody);

        ToolCallback functionToolCallback = getClusterElementToolCallback(
            savedParameters, null, DEFAULTED_PROPERTIES);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));

        functionToolCallback.call("{}");

        assertThat(captureExecutedToolParameters())
            .containsEntry("length", 8L)
            .doesNotContainKey("text")
            .containsEntry("body", savedBody);
    }

    @Test
    void testAnonymousWorkflowToolCallFailsWithClearErrorInsteadOfIssuingConnectLink() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(Map.of(), List.of(), null, false, false);

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasStackTraceContaining("The myComponent tool requires a connected user");

        verify(jwtTokenService, never()).generateJwtToken(any(), anyLong(), anyInt(), anyLong(), any());
    }

    @Test
    void testWorkflowToolNameFallsBackToTheWorkflowLabel() {
        ToolDefinition toolDefinition = getUnconnectedWorkflowToolDefinition(Map.of());

        assertThat(toolDefinition.name()).isEqualTo("SEND_EMAIL");
    }

    @Test
    void testWorkflowToolNameUsesTheConfiguredName() {
        ToolDefinition toolDefinition = getUnconnectedWorkflowToolDefinition(Map.of("toolName", "sendEmail"));

        assertThat(toolDefinition.name()).isEqualTo("sendEmail");
    }

    @Test
    void testWorkflowToolDescriptionFallsBackToTheWorkflowDescription() {
        ToolDefinition toolDefinition = getUnconnectedWorkflowToolDefinition(Map.of());

        assertThat(toolDefinition.description()).isEqualTo(WORKFLOW_DESCRIPTION);
    }

    @Test
    void testWorkflowToolDescriptionUsesTheConfiguredDescription() {
        ToolDefinition toolDefinition = getUnconnectedWorkflowToolDefinition(
            Map.of("toolDescription", "Emails the customer"));

        assertThat(toolDefinition.description()).isEqualTo("Emails the customer");
    }

    @Test
    void testWorkflowToolDescriptionFallsBackWhenTheConfiguredDescriptionIsBlank() {
        ToolDefinition toolDefinition = getUnconnectedWorkflowToolDefinition(Map.of("toolDescription", "   "));

        assertThat(toolDefinition.description()).isEqualTo(WORKFLOW_DESCRIPTION);
    }

    @Test
    void testCallOfWorkflowToolSeedsReservedTriggerNameInput() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(List.of());

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        toolCallback.call("{}");

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), anyLong(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getInputs())
            .containsEntry(JobInputConstants.TRIGGER_NAME_INPUT, NEW_WORKFLOW_CALL_TRIGGER_NAME)
            .containsKey(NEW_WORKFLOW_CALL_TRIGGER_NAME);
    }

    @Test
    void testWorkflowToolWithoutSuspendingTasksRunsAsAJobAwaitedOnTheMainCoordinator() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "script_1", "type", "script/v1/java")));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        toolCallback.call("{}");

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(
            jobParametersDTOArgumentCaptor.capture(), eq(integrationInstanceId), eq(PlatformType.EMBEDDED));
        verify(jobCompletionAwaiter).await(5L, JobCompletionAwaiter.DEFAULT_SYNC_TIMEOUT);
        verify(principalJobFacade, never()).createSyncJob(any(), anyLong(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo(workflowId);
    }

    @Test
    void testCompletedWorkflowRunReturnsTheJobOutputsFromTaskFileStorage() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "script_1", "type", "script/v1/java")));

        Job job = job(Job.Status.COMPLETED);

        FileEntry outputsFileEntry = new FileEntry("outputs.json", "memory://outputs.json");

        job.setOutputs(outputsFileEntry);

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.fetchLastJobTaskExecution(5L)).thenReturn(Optional.empty());
        doAnswer(invocation -> Map.of("greeting", "hello")).when(taskFileStorage)
            .readJobOutputs(outputsFileEntry);

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result).containsEntry("greeting", "hello");
    }

    @Test
    void testCompletedWorkflowRunWhoseOutputLooksLikeAnApprovalIsRecordedAsASuccess() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "script_1", "type", "script/v1/java")));

        Job job = job(Job.Status.COMPLETED);

        FileEntry outputsFileEntry = new FileEntry("outputs.json", "memory://outputs.json");

        job.setOutputs(outputsFileEntry);

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.fetchLastJobTaskExecution(5L)).thenReturn(Optional.empty());
        doAnswer(invocation -> Map.of("status", "approval_required")).when(taskFileStorage)
            .readJobOutputs(outputsFileEntry);

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result).containsEntry("status", "approval_required");
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> assertThat(externalInvocationEvent.status())
                .isEqualTo(ExternalInvocationStatus.SUCCESS));
    }

    @Test
    void testWorkflowRunThatDidNotCompleteIsReportedAsAnError() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "script_1", "type", "script/v1/java")));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.STARTED)));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("Workflow run 5 ended in status STARTED without completing.");
    }

    @Test
    void testWorkflowWithAnApprovalStepRunsAsADurableJobAndReportsApprovalRequired() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "requestApproval_1", "type", "approval/v1/requestApproval")));

        Job job = job(Job.Status.WAITING);

        job.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.TASK_EXECUTION_RESUME_ID, 11L));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.getTaskExecution(11L))
            .thenReturn(
                taskExecution("requestApproval_1", "approval/v1/requestApproval", TaskExecution.Status.COMPLETED));

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result)
            .containsEntry("status", "approval_required")
            .containsEntry("jobId", 5);
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.APPROVAL_REQUIRED);
                assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
            });

        verify(principalJobFacade).createJob(any(), eq(integrationInstanceId), eq(PlatformType.EMBEDDED));
    }

    @Test
    void testManuallyStoppedJobIsReportedAsStoppedInsteadOfApprovalRequired() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "requestApproval_1", "type", "approval/v1/requestApproval")));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.STOPPED)));
        when(taskExecutionService.fetchLastJobTaskExecution(5L))
            .thenReturn(Optional.of(taskExecution("script_1", "script/v1/java", TaskExecution.Status.CANCELLED)));

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result)
            .containsEntry("status", "stopped")
            .containsEntry("jobId", 5);
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(externalInvocationEvent.errorMessage())
                    .isEqualTo("The workflow run was stopped before it finished.");
                assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
            });
    }

    @Test
    void testWorkflowRunPausedToResumeOnItsOwnIsRecordedAsSuspended() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "delay_1", "type", "delay/v1/delay")));

        Job job = job(Job.Status.WAITING);

        job.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.TASK_EXECUTION_RESUME_ID, 11L));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.getTaskExecution(11L))
            .thenReturn(taskExecution("delay_1", "delay/v1/delay", TaskExecution.Status.STARTED));

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result)
            .containsEntry("status", "suspended")
            .containsEntry("jobId", 5);
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.SUSPENDED);
                assertThat(externalInvocationEvent.errorMessage()).isNull();
                assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
            });
    }

    @Test
    void testRunWaitingOnAQuestionSaysSo() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "agent_1", "type", "aiAgent/v1/agent")));

        Job job = job(Job.Status.WAITING);

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.QUESTION_RESUME, true,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, 11L));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.getTaskExecution(11L))
            .thenReturn(taskExecution("agent_1", "aiAgent/v1/agent", TaskExecution.Status.STARTED));

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result)
            .containsEntry("status", "suspended")
            .containsEntry(
                "message",
                "The workflow run is paused until a person answers a question. It continues on its own after the " +
                    "answer, or when the question expires.");
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> assertThat(externalInvocationEvent.status())
                .isEqualTo(ExternalInvocationStatus.SUSPENDED));
    }

    @Test
    void testWorkflowToolHiddenWithoutMcpRow() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, false, null, true);

        assertThat(toolCallbacks).isEmpty();
    }

    @Test
    void testWorkflowToolHiddenWhenMcpRowDisabled() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, false, false, true);

        assertThat(toolCallbacks).isEmpty();
    }

    @Test
    void testWorkflowToolListedWhenMcpRowEnabledAndInstanceWorkflowDisabled() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, false, true, false);

        assertThat(toolCallbacks).hasSize(1);
    }

    @Test
    void testWorkflowToolIsListedWhenTheUserHasANewerInstanceOfAnotherIntegrationOnTheSameComponent() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, true);

        assertThat(toolCallbacks).hasSize(1);
    }

    @Test
    void testWorkflowToolRunsOnTheInstanceOfItsOwnConfigurationWhenTheUserHasASiblingInstance() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, true);

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        toolCallback.call("{}");

        verify(principalJobFacade).createJob(any(), eq(integrationInstanceId), eq(PlatformType.EMBEDDED));
    }

    @Test
    void testClusterElementToolCarriesTheIntegrationOfItsComponent() {
        long integrationId = insertIntegration("httpClient");

        ToolCallback toolCallback = getClusterElementToolCallback(Map.of(), UNCONNECTED_EXTERNAL_USER_ID);

        assertThat(toolCallback).isInstanceOfSatisfying(
            EmbeddedMcpToolCallback.class,
            embeddedMcpToolCallback -> assertThat(embeddedMcpToolCallback.meta())
                .containsExactly(entry(INTEGRATION_ID_META_KEY, integrationId)));
    }

    @Test
    void testClusterElementToolOfAComponentWithoutAnIntegrationCarriesNoIntegration() {
        ToolCallback toolCallback = getClusterElementToolCallback(Map.of(), UNCONNECTED_EXTERNAL_USER_ID);

        assertThat(toolCallback).isNotInstanceOf(EmbeddedMcpToolCallback.class);
    }

    @Test
    void testWorkflowToolCarriesTheIntegrationOfItsConfiguration() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of(), List.of(), CONNECTED_EXTERNAL_USER_ID, true, false);

        Long integrationId = jdbcTemplate.queryForObject(
            "SELECT id FROM integration WHERE name = 'myComponent'", Long.class);

        assertThat(toolCallbacks).singleElement()
            .isInstanceOfSatisfying(
                EmbeddedMcpToolCallback.class,
                embeddedMcpToolCallback -> assertThat(embeddedMcpToolCallback.meta())
                    .containsExactly(entry(INTEGRATION_ID_META_KEY, integrationId)));
    }

    @Test
    void testBoundClusterElementToolIsListedWhenTheUserHasANewerInstanceOfAnotherIntegrationOnTheSameComponent() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        long connectedUserId = insertConnectedUser();
        long integrationId = insertIntegration("httpClient");

        long ownIntegrationInstanceId =
            insertIntegrationInstance(integrationId, connectedUserId, insertConnection(), 0);
        long siblingIntegrationInstanceId = insertIntegrationInstance(
            insertIntegration("httpClient Code"), connectedUserId, insertConnection(), 1);

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), integrationId);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            ownIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            siblingIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), false);

        mockPostClusterElementDefinition();

        assertThat(
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null))
                    .isNotNull();
    }

    @Test
    void testBoundClusterElementToolRunsWithTheConnectionOfItsOwnIntegrationInstance() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        long connectedUserId = insertConnectedUser();
        long integrationId = insertIntegration("httpClient");
        long ownConnectionId = insertConnection();

        long ownIntegrationInstanceId = insertIntegrationInstance(integrationId, connectedUserId, ownConnectionId, 0);

        insertIntegrationInstance(insertIntegration("httpClient Code"), connectedUserId, insertConnection(), 1);

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), integrationId);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            ownIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);

        mockPostClusterElementDefinition();

        ToolCallback functionToolCallback =
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), any(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenReturn(Map.of("ok", true));

        functionToolCallback.call("{}");

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), eq(ownConnectionId), anyLong(), eq(PlatformType.EMBEDDED));
    }

    @Test
    void testBoundClusterElementToolLinksTheConnectPageToItsOwnIntegration() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertConnectedUser();
        insertIntegration("httpClient");

        long boundIntegrationId = insertIntegration("httpClient Code");

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), boundIntegrationId);

        mockPostClusterElementDefinition();

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition("httpClient", 1)).thenReturn(componentDefinition);

        ToolCallback functionToolCallback =
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        functionToolCallback.call("{}");

        verify(jwtTokenService).generateJwtToken(
            eq(CONNECTED_EXTERNAL_USER_ID), eq(boundIntegrationId), anyInt(), eq(mcpServerId), any());
        verify(clusterElementDefinitionFacade, never()).executeTool(
            any(), anyInt(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void testUnboundClusterElementToolFollowsTheNewestInstanceOfItsComponent() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        long connectedUserId = insertConnectedUser();

        long olderIntegrationInstanceId = insertIntegrationInstance(
            insertIntegration("httpClient"), connectedUserId, insertConnection(), 0);
        long newerIntegrationInstanceId = insertIntegrationInstance(
            insertIntegration("httpClient Code"), connectedUserId, insertConnection(), 1);

        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            olderIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            newerIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), false);

        mockPostClusterElementDefinition();

        assertThat(
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null))
                    .isNull();
    }

    @Test
    void testClusterElementToolListsTheAccountsOfAUserWithSeveral() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work", "Private");

        Map<String, Object> inputSchema = getInputSchema(getListedClusterElementToolCallback(mcpTool));

        assertThat(inputSchema)
            .extractingByKey("properties", MAP)
            .extractingByKey("account", MAP)
            .containsEntry("enum", List.of("Work", "Private"));
        assertThat(inputSchema).containsEntry("required", List.of("account"));
    }

    @Test
    void testClusterElementToolOfAUserWithOneAccountHasNoAccountField() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work");

        assertThat(getInputSchema(getListedClusterElementToolCallback(mcpTool)))
            .extractingByKey("properties", MAP)
            .isEmpty();
    }

    @Test
    void testClusterElementToolRunsWithTheChosenAccount() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        List<Long> connectionIds = insertAccounts(mcpTool, true, "Work", "Private");

        getListedClusterElementToolCallback(mcpTool).call("{\"account\": \"Work\", \"text\": \"hi\"}");

        ArgumentCaptor<Map<String, Object>> parametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), parametersArgumentCaptor.capture(), eq(connectionIds.getFirst()),
            anyLong(), eq(PlatformType.EMBEDDED));

        assertThat(parametersArgumentCaptor.getValue())
            .containsEntry("text", "hi")
            .doesNotContainKey("account");
    }

    @Test
    void testClusterElementToolAsksWhichAccountInsteadOfGuessing() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work", "Private");

        ToolCallback toolCallback = getListedClusterElementToolCallback(mcpTool);

        assertAccountRequired(toolCallback.call("{}"), "Work", "Private");
        assertAccountRequired(toolCallback.call("{\"account\": \"Holiday\"}"), "Work", "Private");
    }

    @Test
    void testClusterElementToolAsksWhichAccountWhenASecondOneWasConnectedAfterListing() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work");

        ToolCallback toolCallback = getListedClusterElementToolCallback(mcpTool);

        long integrationInstanceId = insertAccount("Private", 1);

        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            integrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);

        assertAccountRequired(toolCallback.call("{}"), "Work", "Private");
    }

    @Test
    void testClusterElementToolDoesNotUseTheRemainingAccountInPlaceOfADisconnectedOne() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work", "Private");

        ToolCallback toolCallback = getListedClusterElementToolCallback(mcpTool);

        jdbcTemplate.update(
            "UPDATE integration_instance SET enabled = false WHERE connection_id IN " +
                "(SELECT id FROM connection WHERE name = 'Work')");

        assertAccountRequired(toolCallback.call("{\"account\": \"Work\"}"), "Private");
    }

    @Test
    void testClusterElementToolLeavesOutAccountsItIsSwitchedOffFor() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work");
        insertAccount("Private", 1);

        ToolCallback toolCallback = getListedClusterElementToolCallback(mcpTool);

        assertThat(getInputSchema(toolCallback))
            .extractingByKey("properties", MAP)
            .extractingByKey("account", MAP)
            .containsEntry("enum", List.of("Work"));
        assertAccountRequired(toolCallback.call("{\"account\": \"Private\"}"), "Work");
    }

    @Test
    void testClusterElementToolTellsAccountsWithTheSameNameApart() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work", "Work");

        List<Long> integrationInstanceIds = jdbcTemplate.queryForList(
            "SELECT id FROM integration_instance ORDER BY id", Long.class);

        assertThat(getInputSchema(getListedClusterElementToolCallback(mcpTool)))
            .extractingByKey("properties", MAP)
            .extractingByKey("account", MAP)
            .containsEntry(
                "enum",
                integrationInstanceIds.stream()
                    .map(id -> "Work (id " + id + ")")
                    .toList());
    }

    @Test
    void testClusterElementToolKeepsItsOwnAccountParameter() {
        McpTool mcpTool = saveMcpTool(
            "post", Map.of("account", new FromAiResult("account", "STRING", null, null, null, false)), true);

        List<Long> connectionIds = insertAccounts(mcpTool, true, "Work", "Private");

        ToolCallback toolCallback = getListedClusterElementToolCallback(mcpTool);

        assertThat(getInputSchema(toolCallback))
            .extractingByKey("properties", MAP)
            .containsKeys("account", "connectedAccount");

        toolCallback.call("{\"account\": \"4711\", \"connectedAccount\": \"Private\"}");

        ArgumentCaptor<Map<String, Object>> parametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), parametersArgumentCaptor.capture(), eq(connectionIds.getLast()),
            anyLong(), eq(PlatformType.EMBEDDED));

        assertThat(parametersArgumentCaptor.getValue())
            .containsEntry("account", "4711")
            .doesNotContainKey("connectedAccount");
    }

    @Test
    void testWorkflowToolRunsWithTheChosenAccount() {
        ToolCallback firstToolCallback = getConnectedWorkflowToolCallback(List.of());

        assertThat(firstToolCallback).isNotNull();

        long secondIntegrationInstanceId = insertSecondWorkflowAccount("Private");

        assertAccountRequired(firstToolCallback.call("{}"), "myComponent", "Private");

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(1L);
        when(jobCompletionAwaiter.await(anyLong(), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        firstToolCallback.call("{\"account\": \"Private\"}");

        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(principalJobFacade).createJob(
            jobParametersArgumentCaptor.capture(), eq(secondIntegrationInstanceId), eq(PlatformType.EMBEDDED));

        JobParametersDTO jobParametersDTO = jobParametersArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getInputs())
            .extractingByKey(NEW_WORKFLOW_CALL_TRIGGER_NAME, MAP)
            .doesNotContainKey("account");
    }

    @Test
    void testConnectAnotherAccountToolGivesALinkThatOpensOnANewConnection() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertAccounts(mcpTool, true, "Work");

        long integrationId = selectId("SELECT id FROM integration");

        jdbcTemplate.update("UPDATE integration SET allow_multiple_instances = true");

        Authentication authentication = new TestingAuthenticationToken(CONNECTED_EXTERNAL_USER_ID, null);
        List<Authentication> callAuthentications = new ArrayList<>();

        when(jwtTokenService.generateJwtToken(
            eq(CONNECTED_EXTERNAL_USER_ID), eq(integrationId), eq(Environment.PRODUCTION.ordinal()), eq(mcpServerId),
            eq("tenant"))).thenAnswer(invocation -> {
                SecurityContext securityContext = SecurityContextHolder.getContext();

                callAuthentications.add(securityContext.getAuthentication());

                return "token";
            });

        ToolCallback toolCallback = embeddedMcpToolFacade.getConnectAnotherAccountToolCallback(
            mcpServerId, Set.of(integrationId), CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant",
            authentication);

        assertThat(toolCallback).isNotNull();
        assertThat(getInputSchema(toolCallback))
            .extractingByKey("properties", MAP)
            .extractingByKey("app", MAP)
            .containsEntry("enum", List.of("httpClient"));

        assertThat(readResult(toolCallback.call("{\"app\": \"httpClient\"}")))
            .doesNotContainKey("error")
            .containsEntry("setupUrl", "http://localhost:8080/connect.html?token=token&newConnection=true");
        assertThat(callAuthentications).containsExactly(authentication);
        assertThatThrownBy(() -> toolCallback.call("{\"app\": \"other\"}"))
            .hasMessageContaining("httpClient");
    }

    @Test
    void testConnectAnotherAccountToolIsOfferedOnlyWhereItHelps() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        insertConnectedUser();

        long integrationId = insertIntegration("httpClient");

        jdbcTemplate.update("UPDATE integration SET allow_multiple_instances = true");

        assertThat(getConnectAnotherAccountToolCallback(integrationId, CONNECTED_EXTERNAL_USER_ID))
            .as("nothing connected yet: the app's own tools give the link")
            .isNull();

        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            insertAccount("Work", 0), Objects.requireNonNull(mcpTool.getId()), true);

        assertThat(getConnectAnotherAccountToolCallback(integrationId, CONNECTED_EXTERNAL_USER_ID)).isNotNull();
        assertThat(getConnectAnotherAccountToolCallback(integrationId, null)).isNull();

        jdbcTemplate.update("UPDATE integration SET allow_multiple_instances = false");

        assertThat(getConnectAnotherAccountToolCallback(integrationId, CONNECTED_EXTERNAL_USER_ID))
            .as("the integration allows one connection")
            .isNull();
    }

    @Test
    void testListedClusterElementToolOffersTheOptionsOfTheConnectionOfItsIntegrationInstance() {
        McpTool mcpTool = saveMcpTool("post", CHANNEL_TOOL_PARAMETERS, true);

        long connectedUserId = insertConnectedUser();
        long integrationId = insertIntegration("httpClient");
        long connectionId = insertConnection();

        long listedIntegrationInstanceId = insertIntegrationInstance(integrationId, connectedUserId, connectionId, 0);

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), integrationId);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            listedIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);

        mockPostClusterElementDefinition(CHANNEL_OPTIONS_PROPERTIES);

        when(
            clusterElementDefinitionFacade.executeOptions(
                eq("httpClient"), eq(1), eq("post"), eq("channel"), any(), any(), any(), isNull(), eq(connectionId),
                any(), any()))
                    .thenReturn(List.of(new Option(option("General", "general"))));

        ToolCallback functionToolCallback = embeddedMcpToolFacade.getFunctionToolCallback(
            mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        ToolDefinition toolDefinition = functionToolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema())
            .contains("\"general\"")
            .doesNotContain("stale");
    }

    @Test
    void testListedClusterElementToolWithoutConnectionDoesNotLoadOptions() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            CHANNEL_TOOL_PARAMETERS, null, CHANNEL_OPTIONS_PROPERTIES);

        ToolDefinition toolDefinition = functionToolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).contains("\"stale\"");

        verify(clusterElementDefinitionFacade, never()).executeOptions(
            any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void testTimedOutJobReturnsAnErrorThatNamesTheJob() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(
            List.of(Map.of("name", "requestApproval_1", "type", "approval/v1/requestApproval")));

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Job 5 did not finish within PT5M")));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessage("Job 5 did not finish within 300 seconds");
    }

    @Test
    void testClusterElementToolCallIsRecordedAsAnEmbeddedMcpInvocationOfTheConnectedUser() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        long connectedUserId = insertConnectedUser();
        long integrationId = insertIntegration("httpClient");
        long connectionId = insertConnection();

        long ownIntegrationInstanceId = insertIntegrationInstance(integrationId, connectedUserId, connectionId, 0);

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), integrationId);
        mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
            ownIntegrationInstanceId, Objects.requireNonNull(mcpTool.getId()), true);

        mockPostClusterElementDefinition();

        ToolCallback functionToolCallback =
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        AiUsageContext[] aiUsageContexts = new AiUsageContext[1];

        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), any(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenAnswer(invocation -> {
                    aiUsageContexts[0] = AiUsageContextHolder.fetchCurrent();

                    return Map.of("ok", true);
                });

        functionToolCallback.call("{}");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.type()).isEqualTo(PlatformType.EMBEDDED);
                assertThat(externalInvocationEvent.source()).isEqualTo(ExternalInvocationSource.MCP_SERVER);
                assertThat(externalInvocationEvent.kind()).isEqualTo(ExternalInvocationKind.COMPONENT);
                assertThat(externalInvocationEvent.invocationName()).isEqualTo("HTTPCLIENT_POST");
                assertThat(externalInvocationEvent.componentName()).isEqualTo("httpClient");
                assertThat(externalInvocationEvent.componentVersion()).isEqualTo(1);
                assertThat(externalInvocationEvent.operationName()).isEqualTo("post");
                assertThat(externalInvocationEvent.connectionId()).isEqualTo(connectionId);
                assertThat(externalInvocationEvent.environment()).isEqualTo(Environment.PRODUCTION.ordinal());
                assertThat(externalInvocationEvent.externalUserId()).isEqualTo(CONNECTED_EXTERNAL_USER_ID);
                assertThat(externalInvocationEvent.connectedUserId()).isEqualTo(connectedUserId);
                assertThat(externalInvocationEvent.integrationInstanceId()).isEqualTo(ownIntegrationInstanceId);
                assertThat(externalInvocationEvent.mcpServerId()).isEqualTo(mcpServerId);
                assertThat(externalInvocationEvent.jobId()).isNull();
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
            });

        AiUsageContext aiUsageContext = aiUsageContexts[0];

        assertThat(aiUsageContext.connectedUserId()).isEqualTo(connectedUserId);
        assertThat(aiUsageContext.jobPrincipalId()).isEqualTo(ownIntegrationInstanceId);
        assertThat(aiUsageContext.platformType()).isEqualTo(PlatformType.EMBEDDED);
        assertThat(aiUsageContext.source()).isEqualTo(AiUsageSource.OTHER);
    }

    @Test
    void testFailedClusterElementToolCallIsRecordedAsAnError() {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            Map.of(), UNCONNECTED_EXTERNAL_USER_ID);

        when(componentDefinitionService.getComponentDefinition("httpClient", 1))
            .thenReturn(mock(ComponentDefinition.class));
        when(clusterElementDefinitionFacade.executeTool(
            eq("httpClient"), eq(1), eq("post"), any(), isNull(), anyLong(), eq(PlatformType.EMBEDDED)))
                .thenThrow(new IllegalArgumentException("Bad request"));

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .hasStackTraceContaining("Bad request");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(externalInvocationEvent.errorType()).isEqualTo("IllegalArgumentException");
                assertThat(externalInvocationEvent.errorMessage()).isEqualTo("Bad request");
                assertThat(externalInvocationEvent.externalUserId()).isEqualTo(UNCONNECTED_EXTERNAL_USER_ID);
                assertThat(externalInvocationEvent.connectedUserId()).isNull();
            });
    }

    @Test
    void testClusterElementToolCallWithoutAConnectionIsRecordedAsConnectionRequired() {
        McpTool mcpTool = saveMcpTool("post", Map.of(), true);

        long connectedUserId = insertConnectedUser();

        insertIntegration("httpClient");

        long boundIntegrationId = insertIntegration("httpClient Code");

        mcpIntegrationComponentService.create(mcpTool.getMcpComponentId(), boundIntegrationId);

        mockPostClusterElementDefinition();

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition("httpClient", 1)).thenReturn(componentDefinition);

        ToolCallback functionToolCallback =
            embeddedMcpToolFacade.getFunctionToolCallback(
                mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        functionToolCallback.call("{}");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.CONNECTION_REQUIRED);
                assertThat(externalInvocationEvent.connectedUserId()).isEqualTo(connectedUserId);
                assertThat(externalInvocationEvent.connectionId()).isNull();
                assertThat(externalInvocationEvent.integrationInstanceId()).isNull();
            });
    }

    @Test
    void testWorkflowToolRunIsRecordedAgainstItsJob() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(List.of());

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.completedFuture(job(Job.Status.COMPLETED)));

        toolCallback.call("{}");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.type()).isEqualTo(PlatformType.EMBEDDED);
                assertThat(externalInvocationEvent.source()).isEqualTo(ExternalInvocationSource.MCP_SERVER);
                assertThat(externalInvocationEvent.kind()).isEqualTo(ExternalInvocationKind.WORKFLOW);
                assertThat(externalInvocationEvent.invocationName()).isEqualTo("mappedTool");
                assertThat(externalInvocationEvent.componentName()).isEqualTo("myComponent");
                assertThat(externalInvocationEvent.environment()).isEqualTo(Environment.PRODUCTION.ordinal());
                assertThat(externalInvocationEvent.externalUserId()).isEqualTo(CONNECTED_EXTERNAL_USER_ID);
                assertThat(externalInvocationEvent.connectedUserId()).isEqualTo(workflowConnectedUserId);
                assertThat(externalInvocationEvent.integrationInstanceId()).isEqualTo(integrationInstanceId);
                assertThat(externalInvocationEvent.mcpServerId()).isEqualTo(mcpServerId);
                assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
            });
    }

    @Test
    void testTimedOutWorkflowToolRunIsRecordedAsATimeoutAgainstItsJob() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(List.of());

        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(eq(5L), any()))
            .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Job 5 did not finish within PT5M")));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessage("Job 5 did not finish within 300 seconds");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.TIMEOUT);
                assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
                assertThat(externalInvocationEvent.integrationInstanceId()).isEqualTo(integrationInstanceId);
            });
    }

    @Test
    void testWorkflowToolRunThatFailsToStartIsRecordedAsAnError() {
        ToolCallback toolCallback = getConnectedWorkflowToolCallback(List.of());

        when(principalJobFacade.createJob(any(), anyLong(), any()))
            .thenThrow(new IllegalArgumentException("Missing required input: email"));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("Missing required input: email");

        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
                assertThat(externalInvocationEvent.errorType()).isEqualTo("IllegalArgumentException");
                assertThat(externalInvocationEvent.errorMessage()).isEqualTo("Missing required input: email");
                assertThat(externalInvocationEvent.integrationInstanceId()).isEqualTo(integrationInstanceId);
                assertThat(externalInvocationEvent.jobId()).isNull();
            });

        verifyNoInteractions(jobCompletionAwaiter);
    }

    @Test
    void testWorkflowToolCallWithoutAnIntegrationInstanceIsRecordedAsConnectionRequired() {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of("toolName", "mappedTool"), List.of(), UNCONNECTED_EXTERNAL_USER_ID, false, false);

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        Map<String, Object> result = readResult(toolCallback.call("{}"));

        assertThat(result).containsEntry("error", "connection_required");
        assertThat(getExternalInvocationEvents()).singleElement()
            .satisfies(externalInvocationEvent -> {
                assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.CONNECTION_REQUIRED);
                assertThat(externalInvocationEvent.invocationName()).isEqualTo("mappedTool");
                assertThat(externalInvocationEvent.externalUserId()).isEqualTo(UNCONNECTED_EXTERNAL_USER_ID);
                assertThat(externalInvocationEvent.integrationInstanceId()).isNull();
                assertThat(externalInvocationEvent.jobId()).isNull();
            });

        verifyNoInteractions(principalJobFacade, jobCompletionAwaiter);
    }

    private List<ExternalInvocationEvent> getExternalInvocationEvents() {
        return applicationEvents.stream(ExternalInvocationEvent.class)
            .toList();
    }

    private ToolDefinition getClusterElementToolDefinition(Map<String, Object> parameters) {
        ToolCallback functionToolCallback = getClusterElementToolCallback(
            parameters, UNCONNECTED_EXTERNAL_USER_ID);

        return functionToolCallback.getToolDefinition();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> captureExecutedToolParameters() {
        ArgumentCaptor<Map<String, Object>> parametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionFacade).executeTool(
            eq("httpClient"), eq(1), eq("post"), parametersArgumentCaptor.capture(), isNull(), anyLong(),
            eq(PlatformType.EMBEDDED));

        return parametersArgumentCaptor.getValue();
    }

    private ToolCallback getClusterElementToolCallback(
        Map<String, Object> parameters, @Nullable String externalUserId) {

        return getClusterElementToolCallback(parameters, externalUserId, List.of());
    }

    private ToolCallback getClusterElementToolCallback(
        Map<String, Object> parameters, @Nullable String externalUserId, List<? extends Property> properties) {

        McpTool mcpTool = saveMcpTool("post", parameters, true);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("httpClient");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("post");
        when(clusterElementDefinition.getDescription()).thenReturn(CLUSTER_ELEMENT_DESCRIPTION);
        doReturn(properties).when(clusterElementDefinition)
            .getProperties();
        when(clusterElementDefinitionService.getClusterElementDefinition("httpClient", 1, "post"))
            .thenReturn(clusterElementDefinition);

        ToolCallback functionToolCallback = embeddedMcpToolFacade.getFunctionToolCallback(
            mcpTool, externalUserId, Environment.PRODUCTION, "tenant", null);

        assertThat(functionToolCallback).isNotNull();

        return functionToolCallback;
    }

    private ToolCallback getConnectedWorkflowToolCallback(List<Map<String, String>> tasks) {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"), tasks, CONNECTED_EXTERNAL_USER_ID,
            true, false);

        assertThat(toolCallbacks).hasSize(1);

        return toolCallbacks.getFirst();
    }

    private ToolDefinition getUnconnectedWorkflowToolDefinition(Map<String, Object> toolParameters) {
        List<ToolCallback> toolCallbacks = getWorkflowToolCallbacks(
            toolParameters, List.of(), UNCONNECTED_EXTERNAL_USER_ID, false, false);

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        return toolCallback.getToolDefinition();
    }

    private List<ToolCallback> getWorkflowToolCallbacks(
        Map<String, Object> toolParameters, List<Map<String, String>> tasks, @Nullable String externalUserId,
        boolean connected, boolean newerSiblingIntegrationInstance) {

        return getWorkflowToolCallbacks(
            toolParameters, tasks, externalUserId, connected, newerSiblingIntegrationInstance, true, true);
    }

    private List<ToolCallback> getWorkflowToolCallbacks(
        Map<String, Object> toolParameters, List<Map<String, String>> tasks, @Nullable String externalUserId,
        boolean connected, boolean newerSiblingIntegrationInstance, @Nullable Boolean mcpWorkflowEnabled,
        boolean integrationInstanceWorkflowEnabled) {

        McpServer mcpServer = mcpServerRepository.save(
            new McpServer("test-server", PlatformType.EMBEDDED, Environment.PRODUCTION, true));

        mcpServerId = Objects.requireNonNull(mcpServer.getId());

        long environment = Environment.PRODUCTION.ordinal();

        long connectionId = insert(
            """
                INSERT INTO connection (name, component_name, environment, connection_version, parameters,
                    credential_status, type, created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES ('myComponent', 'myComponent', ?, 1, ?, 0, 0, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            environment, encryption.encrypt("{}"));

        long integrationId = insert(
            """
                INSERT INTO integration (name, component_name, allow_multiple_instances, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES ('myComponent', 'myComponent', false, now(), 'system', now(), 'system', 0)
                RETURNING id
                """);

        long integrationInstanceConfigurationId = insert(
            """
                INSERT INTO integration_instance_configuration (uuid, integration_id, integration_version, name, enabled,
                    environment, connection_parameters, authorization_type, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (gen_random_uuid(), ?, 1, 'myComponent', true, ?, ?, 0, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            integrationId, environment, encryption.encrypt("{}"));

        workflowId = String.valueOf(UUID.randomUUID());

        Map<String, Object> workflowDefinition = Map.of(
            "label", "Send Email",
            "description", WORKFLOW_DESCRIPTION,
            "triggers", List.of(
                Map.of(
                    "name", NEW_WORKFLOW_CALL_TRIGGER_NAME, "type", "workflow/v1/newWorkflowCall", "parameters",
                    Map.of())),
            "tasks", tasks);

        jdbcTemplate.update(
            """
                INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES (?, ?, 0, now(), 'system', now(), 'system', 0)
                """,
            workflowId, JsonUtils.write(workflowDefinition));

        long integrationInstanceConfigurationWorkflowId = insert(
            """
                INSERT INTO integration_instance_configuration_workflow (integration_instance_configuration_id,
                    workflow_id, inputs, enabled, created_date, created_by, last_modified_date, last_modified_by,
                    version)
                VALUES (?, ?, '{}', true, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            integrationInstanceConfigurationId, workflowId);

        long mcpIntegrationInstanceConfigurationId = insert(
            """
                INSERT INTO mcp_integration_instance_configuration (mcp_server_id,
                    integration_instance_configuration_id, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES (?, ?, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            mcpServer.getId(), integrationInstanceConfigurationId);

        long mcpIntegrationInstanceConfigurationWorkflowId = insert(
            """
                INSERT INTO mcp_integration_instance_configuration_workflow (mcp_integration_instance_configuration_id,
                    integration_instance_configuration_workflow_id, parameters, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (?, ?, ?, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            mcpIntegrationInstanceConfigurationId, integrationInstanceConfigurationWorkflowId,
            JsonUtils.write(toolParameters));

        if (connected) {
            workflowConnectedUserId = insert(
                """
                    INSERT INTO connected_user (external_id, enabled, environment, created_date, created_by,
                        last_modified_date, last_modified_by, version)
                    VALUES (?, true, ?, now(), 'system', now(), 'system', 0)
                    RETURNING id
                    """,
                externalUserId, environment);

            integrationInstanceId = insert(
                """
                    INSERT INTO integration_instance (integration_instance_configuration_id, connected_user_id,
                        connection_id, enabled, created_date, created_by, last_modified_date, last_modified_by,
                        version)
                    VALUES (?, ?, ?, true, now(), 'system', now(), 'system', 0)
                    RETURNING id
                    """,
                integrationInstanceConfigurationId, workflowConnectedUserId, connectionId);

            jdbcTemplate.update(
                """
                    INSERT INTO integration_instance_workflow (integration_instance_id,
                        integration_instance_configuration_workflow_id, inputs, enabled, created_date, created_by,
                        last_modified_date, last_modified_by, version)
                    VALUES (?, ?, '{}', ?, now(), 'system', now(), 'system', 0)
                    """,
                integrationInstanceId, integrationInstanceConfigurationWorkflowId, integrationInstanceWorkflowEnabled);

            if (mcpWorkflowEnabled != null) {
                jdbcTemplate.update(
                    """
                        INSERT INTO mcp_integration_instance_workflow (integration_instance_id,
                            mcp_integration_instance_configuration_workflow_id, enabled, created_date, created_by,
                            last_modified_date, last_modified_by, version)
                        VALUES (?, ?, ?, now(), 'system', now(), 'system', 0)
                        """,
                    integrationInstanceId, mcpIntegrationInstanceConfigurationWorkflowId, mcpWorkflowEnabled);
            }

            if (newerSiblingIntegrationInstance) {
                insertNewerSiblingIntegrationInstance(workflowConnectedUserId, connectionId, environment);
            }
        }

        List<McpIntegrationInstanceConfiguration> mcpIntegrationInstanceConfigurations =
            mcpIntegrationInstanceConfigurationService.getMcpServerMcpIntegrationInstanceConfigurations(
                Objects.requireNonNull(mcpServer.getId()));

        assertThat(mcpIntegrationInstanceConfigurations).hasSize(1);

        return embeddedMcpToolFacade.getFunctionToolCallbacks(
            mcpIntegrationInstanceConfigurations.getFirst(), externalUserId, Environment.PRODUCTION, "tenant-1", null);
    }

    private void insertNewerSiblingIntegrationInstance(long connectedUserId, long connectionId, long environment) {
        long siblingIntegrationId = insert(
            """
                INSERT INTO integration (name, component_name, allow_multiple_instances, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES ('myComponent Code', 'myComponent', false, now(), 'system', now(), 'system', 0)
                RETURNING id
                """);

        long siblingIntegrationInstanceConfigurationId = insert(
            """
                INSERT INTO integration_instance_configuration (uuid, integration_id, integration_version, name, enabled,
                    environment, connection_parameters, authorization_type, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (gen_random_uuid(), ?, 1, 'myComponent Code', true, ?, ?, 0, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            siblingIntegrationId, environment, encryption.encrypt("{}"));

        insert(
            """
                INSERT INTO integration_instance (integration_instance_configuration_id, connected_user_id,
                    connection_id, enabled, created_date, created_by, last_modified_date, last_modified_by,
                    version)
                VALUES (?, ?, ?, true, now() + interval '1 minute', 'system', now(), 'system', 0)
                RETURNING id
                """,
            siblingIntegrationInstanceConfigurationId, connectedUserId, connectionId);
    }

    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class, arguments));
    }

    private long insertConnectedUser() {
        return insert(
            """
                INSERT INTO connected_user (external_id, enabled, environment, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (?, true, ?, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION.ordinal());
    }

    private void assertAccountRequired(String result, String... accountNames) {
        assertThat(readResult(result))
            .containsEntry("error", "account_required")
            .containsEntry("accounts", List.of(accountNames));

        verify(clusterElementDefinitionFacade, never()).executeTool(
            any(), anyInt(), any(), any(), any(), anyLong(), any());
        verify(principalJobFacade, never()).createJob(any(), anyLong(), any());
    }

    private Map<String, Object> getInputSchema(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return readResult(toolDefinition.inputSchema());
    }

    private ToolCallback getListedClusterElementToolCallback(McpTool mcpTool) {
        mockPostClusterElementDefinition();

        ToolCallback toolCallback = embeddedMcpToolFacade.getFunctionToolCallback(
            mcpTool, CONNECTED_EXTERNAL_USER_ID, Environment.PRODUCTION, "tenant", null);

        assertThat(toolCallback).isNotNull();

        return toolCallback;
    }

    private @Nullable ToolCallback getConnectAnotherAccountToolCallback(
        long integrationId, @Nullable String externalUserId) {

        return embeddedMcpToolFacade.getConnectAnotherAccountToolCallback(
            mcpServerId, Set.of(integrationId), externalUserId, Environment.PRODUCTION, "tenant", null);
    }

    private long insertAccount(String name, int createdMinutesFromNow) {
        long connectionId = insertConnection();

        jdbcTemplate.update("UPDATE connection SET name = ? WHERE id = ?", name, connectionId);

        return insertIntegrationInstance(
            selectId("SELECT MIN(id) FROM integration"), selectId("SELECT MIN(id) FROM connected_user"),
            connectionId, createdMinutesFromNow);
    }

    private List<Long> insertAccounts(McpTool mcpTool, boolean toolEnabled, String... names) {
        insertConnectedUser();
        insertIntegration("httpClient");

        for (int i = 0; i < names.length; i++) {
            mcpIntegrationInstanceToolService.createMcpIntegrationInstanceTool(
                insertAccount(names[i], i), Objects.requireNonNull(mcpTool.getId()), toolEnabled);
        }

        return jdbcTemplate.queryForList("SELECT connection_id FROM integration_instance ORDER BY id", Long.class);
    }

    private long insertSecondWorkflowAccount(String name) {
        long connectionId = insertConnection();

        jdbcTemplate.update("UPDATE connection SET name = ? WHERE id = ?", name, connectionId);

        long secondIntegrationInstanceId = insert(
            """
                INSERT INTO integration_instance (integration_instance_configuration_id, connected_user_id,
                    connection_id, enabled, created_date, created_by, last_modified_date, last_modified_by, version)
                SELECT integration_instance_configuration_id, connected_user_id, ?, true, now() + interval '1 minute',
                    'system', now(), 'system', 0
                FROM integration_instance WHERE id = ?
                RETURNING id
                """,
            connectionId, integrationInstanceId);

        jdbcTemplate.update(
            """
                INSERT INTO integration_instance_workflow (integration_instance_id,
                    integration_instance_configuration_workflow_id, inputs, enabled, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                SELECT ?, integration_instance_configuration_workflow_id, inputs, enabled, now(), 'system', now(),
                    'system', 0
                FROM integration_instance_workflow WHERE integration_instance_id = ?
                """,
            secondIntegrationInstanceId, integrationInstanceId);
        jdbcTemplate.update(
            """
                INSERT INTO mcp_integration_instance_workflow (integration_instance_id,
                    mcp_integration_instance_configuration_workflow_id, enabled, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                SELECT ?, mcp_integration_instance_configuration_workflow_id, enabled, now(), 'system', now(),
                    'system', 0
                FROM mcp_integration_instance_workflow WHERE integration_instance_id = ?
                """,
            secondIntegrationInstanceId, integrationInstanceId);

        return secondIntegrationInstanceId;
    }

    private long selectId(String sql) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class));
    }

    private long insertConnection() {
        return insert(
            """
                INSERT INTO connection (name, component_name, environment, connection_version, parameters,
                    credential_status, type, created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES ('httpClient', 'httpClient', ?, 1, ?, 0, 0, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            Environment.PRODUCTION.ordinal(), encryption.encrypt("{}"));
    }

    private long insertIntegration(String name) {
        return insert(
            """
                INSERT INTO integration (name, component_name, allow_multiple_instances, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (?, 'httpClient', false, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            name);
    }

    private long insertIntegrationInstance(
        long integrationId, long connectedUserId, long connectionId, int createdMinutesFromNow) {

        long integrationInstanceConfigurationId = insert(
            """
                INSERT INTO integration_instance_configuration (uuid, integration_id, integration_version, name, enabled,
                    environment, connection_parameters, authorization_type, created_date, created_by,
                    last_modified_date, last_modified_by, version)
                VALUES (gen_random_uuid(), ?, 1, 'httpClient', true, ?, ?, 0, now(), 'system', now(), 'system', 0)
                RETURNING id
                """,
            integrationId, Environment.PRODUCTION.ordinal(), encryption.encrypt("{}"));

        return insert(
            """
                INSERT INTO integration_instance (integration_instance_configuration_id, connected_user_id,
                    connection_id, enabled, created_date, created_by, last_modified_date, last_modified_by,
                    version)
                VALUES (?, ?, ?, true, now() + make_interval(mins => ?), 'system', now(), 'system', 0)
                RETURNING id
                """,
            integrationInstanceConfigurationId, connectedUserId, connectionId, createdMinutesFromNow);
    }

    private void mockPostClusterElementDefinition() {
        mockPostClusterElementDefinition(List.of());
    }

    private void mockPostClusterElementDefinition(List<? extends Property> properties) {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(properties).when(clusterElementDefinition)
            .getProperties();

        when(clusterElementDefinition.getComponentName()).thenReturn("httpClient");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("post");
        when(clusterElementDefinition.getDescription()).thenReturn(CLUSTER_ELEMENT_DESCRIPTION);
        when(clusterElementDefinitionService.getClusterElementDefinition("httpClient", 1, "post"))
            .thenReturn(clusterElementDefinition);
    }

    private McpTool saveMcpTool(String name, Map<String, Object> parameters, boolean enabled) {
        McpServer mcpServer = mcpServerRepository.save(
            new McpServer("test-server", PlatformType.EMBEDDED, Environment.PRODUCTION, true));

        mcpServerId = Objects.requireNonNull(mcpServer.getId());

        McpComponent mcpComponent = mcpComponentRepository.save(new McpComponent("httpClient", 1, mcpServerId, null));

        McpTool mcpTool = new McpTool(name, parameters, Objects.requireNonNull(mcpComponent.getId()));

        mcpTool.setEnabled(enabled);

        return mcpToolRepository.save(mcpTool);
    }

    private static Job job(Job.Status status) {
        Job job = new Job();

        job.setId(5L);
        job.setStatus(status);

        return job;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readResult(String result) {
        return JsonUtils.read(result, Map.class);
    }

    private static TaskExecution taskExecution(String name, String type, TaskExecution.Status status) {
        return TaskExecution.builder()
            .workflowTask(new WorkflowTask(Map.of("name", name, "type", type)))
            .status(status)
            .build();
    }

    @Configuration
    @Import(ExternalInvocationConfiguration.class)
    static class FacadeIntTestConfiguration {

        @Bean
        EmbeddedMcpToolFacade embeddedMcpToolFacade(
            ClusterElementDefinitionFacade clusterElementDefinitionFacade,
            ClusterElementDefinitionService clusterElementDefinitionService,
            ComponentDefinitionService componentDefinitionService,
            ConnectedUserMcpAutomationResolver connectedUserMcpAutomationResolver,
            ConnectedUserService connectedUserService, ConnectionService connectionService, Evaluator evaluator,
            IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
            IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
            IntegrationInstanceService integrationInstanceService,
            IntegrationInstanceWorkflowService integrationInstanceWorkflowService,
            IntegrationService integrationService, JobCompletionAwaiter jobCompletionAwaiter,
            JwtTokenService jwtTokenService,
            McpAutomationProjectConfigurationWorkflowService mcpAutomationProjectConfigurationWorkflowService,
            McpComponentService mcpComponentService,
            McpConnectedUserProjectWorkflowService mcpConnectedUserProjectWorkflowService,
            McpIntegrationComponentService mcpIntegrationComponentService,
            McpIntegrationInstanceConfigurationWorkflowService mcpIntegrationInstanceConfigurationWorkflowService,
            McpIntegrationInstanceToolService mcpIntegrationInstanceToolService,
            McpIntegrationInstanceWorkflowService mcpIntegrationInstanceWorkflowService,
            McpServerService mcpServerService, PrincipalJobFacade principalJobFacade,
            TaskExecutionService taskExecutionService,
            TaskFileStorage taskFileStorage, ExternalInvocationRecorder externalInvocationRecorder,
            WorkflowService workflowService) {

            return new EmbeddedMcpToolFacade(
                clusterElementDefinitionFacade, clusterElementDefinitionService, componentDefinitionService,
                connectedUserMcpAutomationResolver, connectedUserService, connectionService, evaluator,
                integrationInstanceConfigurationService, integrationInstanceConfigurationWorkflowService,
                integrationInstanceService, integrationInstanceWorkflowService, integrationService,
                jobCompletionAwaiter, jwtTokenService, mcpAutomationProjectConfigurationWorkflowService,
                mcpComponentService, mcpConnectedUserProjectWorkflowService, mcpIntegrationComponentService,
                mcpIntegrationInstanceConfigurationWorkflowService,
                mcpIntegrationInstanceToolService, mcpIntegrationInstanceWorkflowService, mcpServerService,
                principalJobFacade, "http://localhost:8080",
                taskExecutionService, taskFileStorage, externalInvocationRecorder, workflowService);
        }
    }
}
