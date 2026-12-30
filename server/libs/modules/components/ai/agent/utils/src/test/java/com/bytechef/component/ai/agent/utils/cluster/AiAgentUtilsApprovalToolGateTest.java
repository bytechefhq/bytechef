/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.ai.agent.utils.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.AttributedToolCallback;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.McpToolMetadata;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermission;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentUtilsApprovalToolGateTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final ClusterElementToolCallbacks clusterElementToolCallbacks = mock(ClusterElementToolCallbacks.class);
    private final AiAgentUtilsApprovalToolGate approvalGate = new AiAgentUtilsApprovalToolGate(
        clusterElementToolCallbacks, clusterElementDefinitionService);

    @Test
    void testGateIsATypeOfTool() {
        ClusterElementDefinition<?> clusterElementDefinition = approvalGate.clusterElementDefinition;

        assertThat(clusterElementDefinition.getName()).isEqualTo("approvalToolGate");

        ClusterElementDefinition.ClusterElementType clusterElementType = clusterElementDefinition.getType();

        assertThat(clusterElementType.name()).isEqualTo("TOOLS");
    }

    @Test
    void testGateDeclaresNameAndExpiryProperties() {
        ClusterElementDefinition<?> clusterElementDefinition = approvalGate.clusterElementDefinition;

        List<String> propertyNames = clusterElementDefinition.getProperties()
            .stream()
            .map(Property::getName)
            .toList();

        assertThat(propertyNames).containsExactly("name", "approvalExpiresIn", "approvalExpiresInUnit", "respondents");
    }

    @Test
    void testRejectsTheSuspendingApprovalToolAsAChild() {
        assertThatThrownBy(() -> AiAgentUtilsApprovalToolGate.checkGatableChild("approval", "requestApproval"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("requestApproval");
    }

    @Test
    void testRejectsANestedGate() {
        assertThatThrownBy(() -> AiAgentUtilsApprovalToolGate.checkGatableChild("aiAgentUtils", "approvalToolGate"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("approval gate");
    }

    @Test
    void testRejectsTheAskUserQuestionTool() {
        assertThatThrownBy(() -> AiAgentUtilsApprovalToolGate.checkGatableChild("aiAgentUtils", "askUserQuestionTool"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("askUserQuestionTool");
    }

    @Test
    void testAcceptsAnOrdinaryTool() {
        AiAgentUtilsApprovalToolGate.checkGatableChild("aiAgentUtils", "grepTool");
    }

    @Test
    void testWrapsEveryCallbackOfEveryGatedElementExactlyOnce() {
        when(clusterElementToolCallbacks.buildForApprovalGate(any(), any(), any(ActionContext.class)))
            .thenReturn(List.of(mock(ToolCallback.class), mock(ToolCallback.class)));

        List<ToolCallback> toolCallbacks = approvalGate.buildGatedToolCallbacks(
            "gate", gateClusterElementMap(), Map.of(), actionContext(), null);

        assertThat(toolCallbacks).hasSize(2);
        assertThat(toolCallbacks).allMatch(ApprovalGateToolCallback.class::isInstance);
    }

    @Test
    void testTheCallbacksOfAGateAreOfferedUnwrappedAndRefusedOnceTheirToolIsDisabled() {
        ToolCallback toolCallback = mock(ToolCallback.class);
        AiAgentToolFacade aiAgentToolFacade = mock(AiAgentToolFacade.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("SLACK_SEND_MESSAGE")
                .description("Send a message")
                .inputSchema("{}")
                .build());
        when(aiAgentToolFacade.getFunctionToolCallback(any(), nullable(ComponentConnection.class), any()))
            .thenReturn(toolCallback);

        ClusterElementToolCallbacks governedToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of(mock(ComponentRuleEnforcer.class)));

        ClusterElementDefinition<MultipleConnectionsToolCallbackProviderFunction> gateDefinition =
            new AiAgentUtilsApprovalToolGate(
                governedToolCallbacks, clusterElementDefinitionService).clusterElementDefinition;

        when(clusterElementDefinitionService.<Object>getClusterElement("aiAgentUtils", 1, "approvalToolGate"))
            .thenReturn(gateDefinition.getElement());
        when(clusterElementDefinitionService.<Object>getClusterElement("slack", 1, "sendMessage"))
            .thenReturn(new Object());

        ActionContextAware actionContext = suspendableActionContext();

        List<ToolCallback> toolCallbacks = governedToolCallbacks.build(
            new ClusterElement(
                null, null,
                Map.of(
                    "clusterElements",
                    Map.of("tools", List.of(Map.of("name", "slack_1", "type", "slack/v1/sendMessage")))),
                null,
                "aiAgentUtils/v1/approvalToolGate", Map.of("name", "gate"), "approvalToolGate_1"),
            Map.of(), actionContext);

        assertThat(toolCallbacks).hasSize(1);
        assertThat(toolCallbacks.getFirst()).isInstanceOf(ApprovalGateToolCallback.class);

        doThrow(new ComponentDisabledException("disabled by an administrator", mock(ErrorType.class)))
            .when(clusterElementDefinitionService)
            .checkToolEnabled("slack", 1, "sendMessage");

        assertThatThrownBy(() -> toolCallbacks.getFirst()
            .call("{}")).hasMessage("disabled by an administrator");

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testTheListSetOnTheGateIsStoredWithThePausedRun() throws Exception {
        ActionContextAware actionContext = suspendableActionContext();

        ToolCallback gatedToolCallback = getGatedToolCallback(
            Map.of("respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"))), actionContext);

        gatedToolCallback.call("{}");

        ArgumentCaptor<Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(actionContext, atLeastOnce()).suspend(suspendArgumentCaptor.capture());

        Suspend suspend = suspendArgumentCaptor.getValue();

        assertThat(Respondents.fromContinueParameters(suspend.continueParameters()))
            .contains(List.of(new Respondent(Place.BYTECHEF, "ana@example.com", null)));
    }

    @Test
    void testAnEmptyListSetOnTheGateFailsTheCall() throws Exception {
        assertTheCallFailsBecauseNobodyIsListed(List.of());
    }

    @Test
    void testANullListSetOnTheGateFailsTheCall() throws Exception {
        assertTheCallFailsBecauseNobodyIsListed(null);
    }

    private void assertTheCallFailsBecauseNobodyIsListed(@Nullable List<Map<String, String>> respondents)
        throws Exception {

        ActionContextAware actionContext = suspendableActionContext();
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("respondents", respondents);

        ToolCallback gatedToolCallback = getGatedToolCallback(parameters, actionContext);

        assertThatThrownBy(() -> gatedToolCallback.call("{}"))
            .isInstanceOf(ToolSuspensionException.class)
            .hasMessage("Who Can Answer lists nobody, so nobody could answer.");

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testAMalformedListSetOnTheGateFails() {
        assertThatThrownBy(
            () -> getGatedToolCallback(
                Map.of("respondents", List.of(Map.of("place", "SLACK"))), suspendableActionContext()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("Who Can Answer has an entry without a known place or without an ID.");
    }

    private ToolCallback getGatedToolCallback(Map<String, ?> parameters, ActionContextAware actionContext)
        throws Exception {

        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("grepTool")
                .description("Search")
                .inputSchema("{}")
                .build());
        when(clusterElementToolCallbacks.buildForApprovalGate(any(), any(), any(ActionContext.class)))
            .thenReturn(List.of(toolCallback));
        when(clusterElementDefinitionService.getClusterElementDefinition(any(), anyInt(), any()))
            .thenReturn(mock(com.bytechef.platform.component.domain.ClusterElementDefinition.class));

        MultipleConnectionsToolCallbackProviderFunction providerFunction =
            approvalGate.clusterElementDefinition.getElement();

        ToolCallbackProvider toolCallbackProvider = providerFunction.apply(
            ParametersFactory.create(parameters), ParametersFactory.create(Map.of()),
            ParametersFactory.create(
                Map.of(
                    "clusterElements",
                    Map.of("tools", List.of(Map.of("name", "grepTool_1", "type", "aiAgentUtils/v1/grepTool"))))),
            Map.of(), actionContext);

        return toolCallbackProvider.getToolCallbacks()[0];
    }

    private static ActionContextAware suspendableActionContext() {
        ActionContextAware actionContext = actionContext();
        AtomicReference<Suspend> suspendReference = new AtomicReference<>();

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any());

        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());
        when(actionContext.getApprovalLinks(any())).thenReturn(
            new ApprovalLinks(
                "https://example.com", "abc123", "https://example.com/job/resume/abc123",
                "https://example.com/resume/abc123"));

        return actionContext;
    }

    @Test
    void testAllowedToolIsNotWrappedInAnApproval() {
        assertThat(buildMarkedToolCallbacks())
            .extracting(ToolCallback::getClass)
            .containsExactly(
                AttributedToolCallback.class, ApprovalGateToolCallback.class, ApprovalGateToolCallback.class);
    }

    @Test
    void testGateReturnsNoAskFirstMark() {
        assertThat(buildMarkedToolCallbacks())
            .extracting(toolCallback -> McpToolMetadata.getPermission(toolCallback.getToolMetadata()))
            .doesNotContain(McpToolPermission.ASK);
    }

    private List<ToolCallback> buildMarkedToolCallbacks() {
        ToolCallback allowedToolCallback = mock(ToolCallback.class);
        ToolCallback askFirstToolCallback = mock(ToolCallback.class);
        ToolCallback unmarkedToolCallback = mock(ToolCallback.class);

        when(allowedToolCallback.getToolMetadata())
            .thenReturn(new McpToolMetadata(McpToolPermission.ALLOW, false));
        when(askFirstToolCallback.getToolMetadata())
            .thenReturn(new McpToolMetadata(McpToolPermission.ASK, false));
        when(clusterElementToolCallbacks.buildForApprovalGate(any(), any(), any(ActionContext.class)))
            .thenReturn(List.of(allowedToolCallback, askFirstToolCallback, unmarkedToolCallback));

        return approvalGate.buildGatedToolCallbacks(
            "gate", gateClusterElementMap(), Map.of(), actionContext(), null);
    }

    @Test
    void testAGatedToolDoesNotGetTheConnectionsOfTheOtherGatedTools() {
        ClusterElementMap clusterElementMap = ClusterElementMap.of(
            Map.of(
                "clusterElements",
                Map.of(
                    "tools",
                    List.of(
                        Map.of("name", "aiAgentUtils_1", "type", "aiAgentUtils/v1/skillsTool"),
                        Map.of(
                            "name", "script_1", "type", "script/v1/javaScript", "connections",
                            Map.of("gmail", Map.of("componentName", "gmail", "componentVersion", 1)))))));

        ComponentConnection componentConnection = new ComponentConnection("gmail", 1, 1L, Map.of(), null);

        approvalGate.buildGatedToolCallbacks(
            "gate", clusterElementMap, Map.of("gmail", componentConnection), actionContext(), null);

        verify(clusterElementToolCallbacks).buildForApprovalGate(
            argThat(clusterElement -> "aiAgentUtils_1".equals(clusterElement.getWorkflowNodeName())), eq(Map.of()),
            any(ActionContext.class));
        verify(clusterElementToolCallbacks).buildForApprovalGate(
            argThat(clusterElement -> "script_1".equals(clusterElement.getWorkflowNodeName())),
            eq(Map.of("gmail", componentConnection)), any(ActionContext.class));
    }

    @Test
    void testAGateWithNoToolsContributesNothing() {
        List<ToolCallback> toolCallbacks = approvalGate.buildGatedToolCallbacks(
            "gate", ClusterElementMap.of(Map.of()), Map.of(), actionContext(), null);

        assertThat(toolCallbacks).isEmpty();
    }

    private static ActionContextAware actionContext() {
        return mock(ActionContextAware.class);
    }

    private static ClusterElementMap gateClusterElementMap() {
        return ClusterElementMap.of(
            Map.of(
                "clusterElements",
                Map.of(
                    "tools",
                    List.of(Map.of("name", "grepTool_1", "type", "aiAgentUtils/v1/grepTool")))));
    }
}
