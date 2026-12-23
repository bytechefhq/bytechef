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

package com.bytechef.component.ai.llm.tool;

import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.ai.llm.util.ToolApprovalRequestUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.AiAgentToolContext;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RuleEnforcingToolCallbackTest {

    private static final String DISABLED_MESSAGE =
        "Component 'slack' is disabled by an administrator and cannot be executed.";

    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com", "abc123", "https://example.com/job/resume/abc123", "https://example.com/resume/abc123",
        null);

    private static final ClusterElement CLUSTER_ELEMENT = new ClusterElement(
        null, null, Map.of(), null, "slack/v1/sendMessage", Map.of(), "slack_1");

    private static final ComponentConnection SLACK_COMPONENT_CONNECTION = new ComponentConnection(
        "slack", 1, 3L, Map.of(), null);

    private static final ApprovalChannel SLACK_APPROVAL_CHANNEL = new ApprovalChannel(
        "slack", 1, "approvalRequest", Map.of("channel", "C-ADMINS"), SLACK_COMPONENT_CONNECTION);

    private final ToolCallback delegate = mock(ToolCallback.class);
    private final ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);

    private ActionContextAware actionContext;

    @BeforeEach
    void setUp() {
        actionContext = mock(ActionContextAware.class, withSettings().extraInterfaces(ActionContext.class));

        AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any());

        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        when(delegate.getToolDefinition()).thenReturn(
            DefaultToolDefinition.builder()
                .name("SLACK_SEND_MESSAGE")
                .description("Send a Slack message")
                .inputSchema("{}")
                .build());

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
    }

    @Test
    void testAJsonObjectResultReachesTheEnforcerAsAMap() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn("{\"ok\": false, \"error\": \"channel_not_found\"}");

        assertThat(createToolCallback().call("{}", null))
            .isEqualTo("{\"ok\": false, \"error\": \"channel_not_found\"}");

        verify(componentRuleEnforcer).recordAfterCall(
            any(), eq(Map.of("ok", false, "error", "channel_not_found")));
    }

    @Test
    void testAJsonArrayResultReachesTheEnforcerAsAList() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn("[1, 2]");

        createToolCallback().call("{}", null);

        verify(componentRuleEnforcer).recordAfterCall(any(), eq(List.of(1, 2)));
    }

    @Test
    void testAJsonScalarResultReachesTheEnforcerAsTheRawString() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn("42");

        createToolCallback().call("{}", null);

        verify(componentRuleEnforcer).recordAfterCall(any(), eq("42"));
    }

    @Test
    void testAToolThatWaitsForAnotherOneIsNotRecordedAsCalled() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn(ToolSuspension.deferredToolResult());

        createToolCallback().call("{}", null);

        verify(componentRuleEnforcer, never()).recordAfterCall(any(), any());
    }

    @Test
    void testRequireApprovalInANonSuspendableCallbackBlocksWithoutSuspending() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, (ActionContext) actionContext,
            clusterElementDefinitionService, false, inputParameters -> inputParameters);

        String result = toolCallback.call("{}", null);

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("Approve tool call")
            .contains("an agent that another agent calls cannot pause for an approval");

        verify(actionContext, never()).suspend(any());
        verify(actionContext, never()).getApprovalLinks(any());
        verify(delegate, never()).call(anyString(), any());
        verify(componentRuleEnforcer, never()).recordAfterCall(any(), any());
    }

    @Test
    void testADisabledToolIsRefusedBeforeAnyRuleIsEvaluated() {
        doThrow(new ComponentDisabledException(
            DISABLED_MESSAGE, mock(ErrorType.class)))
                .when(clusterElementDefinitionService)
                .checkToolEnabled("slack", 1, "sendMessage");

        RuleEnforcingToolCallback toolCallback = createToolCallback();

        assertThatThrownBy(() -> toolCallback.call("{}", null))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage(DISABLED_MESSAGE);

        verifyNoInteractions(componentRuleEnforcer);
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testRequireApprovalInANestedContextBlocksWithoutSuspendingTheRun() {
        when(actionContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), null));
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        String result = createToolCallback(createNestedContext(actionContext)).call("{}", null);

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("an agent that another agent calls cannot pause for an approval");

        verify(actionContext, never()).suspend(any());
        verify(actionContext, never()).getApprovalLinks(any());
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testTheToolCallOfANestedContextCarriesTheFactsOfTheRun() {
        when(actionContext.getJobId()).thenReturn(11L);
        when(actionContext.getJobPrincipalId()).thenReturn(5L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getTaskExecutionId()).thenReturn(7L);
        when(actionContext.getWorkflowId()).thenReturn("workflow-1");
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        createToolCallback(createNestedContext(actionContext)).call("{}", null);

        ToolCall toolCall = captureToolCall();

        assertThat(toolCall.jobId()).isEqualTo(11L);
        assertThat(toolCall.taskExecutionId()).isEqualTo(7L);
        assertThat(toolCall.jobPrincipalId()).isEqualTo(5L);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(toolCall.workflowId()).isEqualTo("workflow-1");
    }

    @Test
    void testAContextThatDoesNotLeadToTheRunIsRefused() {
        assertThatThrownBy(() -> createToolCallback(mock(ActionContext.class)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("sendMessage");
        assertThatThrownBy(() -> createToolCallback(createNestedContext(mock(ActionContext.class))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("sendMessage");
    }

    @Test
    void testNoEnforcersExecutesTheDelegateWithoutEvaluation() {
        when(delegate.call(anyString(), any())).thenReturn("sent");

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(), 3L, (ActionContext) actionContext, clusterElementDefinitionService,
            true, inputParameters -> inputParameters);

        assertThat(toolCallback.call("{}", null)).isEqualTo("sent");
    }

    @Test
    void testTheToolCallCarriesTheElementNameAndTheModelChosenArguments() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        createToolCallback().call("{\"channel\": \"#general\"}", null);

        ToolCall toolCall = captureToolCall();

        assertThat(toolCall.componentName()).isEqualTo("slack");
        assertThat(toolCall.toolName()).isEqualTo("sendMessage");
        assertThat(toolCall.toolCallName()).isEqualTo("SLACK_SEND_MESSAGE");
        assertThat(toolCall.connectionId()).isEqualTo(3L);
        assertThat(toolCall.inputParameters()
            .get("channel")).isEqualTo("#general");
    }

    @Test
    void testMalformedToolInputYieldsEmptyInputParameters() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        createToolCallback().call("not json", null);

        assertThat(captureToolCall().inputParameters()).isEmpty();
    }

    @Test
    void testTheToolCallCarriesTheStepTheJobPrincipalAndThePlatformType() {
        when(actionContext.getJobId()).thenReturn(11L);
        when(actionContext.getJobPrincipalId()).thenReturn(5L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getTaskExecutionId()).thenReturn(7L);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        createToolCallback().call("{}", null);

        ToolCall toolCall = captureToolCall();

        assertThat(toolCall.jobId()).isEqualTo(11L);
        assertThat(toolCall.taskExecutionId()).isEqualTo(7L);
        assertThat(toolCall.jobPrincipalId()).isEqualTo(5L);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
    }

    @Test
    void testTheToolCallCarriesTheWorkflowIdOfAnEditorRunWithoutAJobPrincipal() {
        when(actionContext.getJobPrincipalId()).thenReturn(null);
        when(actionContext.getWorkflowId()).thenReturn("workflow-1");
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        createToolCallback().call("{}", null);

        ToolCall toolCall = captureToolCall();

        assertThat(toolCall.jobPrincipalId()).isNull();
        assertThat(toolCall.workflowId()).isEqualTo("workflow-1");
    }

    @Test
    void testAnEnforcerFailureDeniesTheToolCall() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenThrow(new IllegalStateException("database is down"));

        String result = createToolCallback().call("{}", null);

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("could not be checked");

        verify(delegate, never()).call(anyString(), any());
        verify(componentRuleEnforcer, never()).recordAfterCall(any(), any());
    }

    @Test
    void testAnAfterCallRecordingFailureNeverFailsTheToolCall() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn("sent");

        doAnswer(invocation -> {
            throw new IllegalStateException("database is down");
        }).when(componentRuleEnforcer)
            .recordAfterCall(any(), any());

        assertThat(createToolCallback().call("{}", null)).isEqualTo("sent");
    }

    @Test
    void testUnwrapDoesNotStripTheRuleLayer() {
        RuleEnforcingToolCallback toolCallback = createToolCallback();

        assertThat(DelegatingToolCallback.unwrap(toolCallback)).isSameAs(toolCallback);
    }

    @Test
    void testRequireApprovalSuspendsWithTheGateContinueParametersPlusTheRuleIds() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L, 9L)));

        String result = createToolCallback().call("{\"channel\": \"#general\"}", null);

        assertThat(ToolSuspension.isSuspendedToolResult(result, actionContext.getSuspend())).isTrue();

        ArgumentCaptor<ActionContext.Suspend> suspendCaptor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(actionContext, atLeastOnce()).suspend(suspendCaptor.capture());

        List<ActionContext.Suspend> suspends = suspendCaptor.getAllValues();

        ActionContext.Suspend suspend = suspends.getFirst();

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        assertThat(continueParameters)
            .containsEntry(ToolSuspendConstants.GATED_TOOL_NAME, "SLACK_SEND_MESSAGE")
            .containsEntry(ToolSuspendConstants.GATED_TOOL_INPUT, "{\"channel\": \"#general\"}")
            .containsEntry(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true)
            .containsEntry(ToolSuspendConstants.RULE_IDS, List.of(7L, 9L))
            .containsEntry(ToolSuspendConstants.RULE_COMPONENT_NAME, "slack")
            .containsEntry(ToolSuspendConstants.RULE_TOOL_NAME, "sendMessage")
            .containsEntry(ToolSuspendConstants.RULE_TRIGGERED_BY, "jane")
            .containsEntry(ToolSuspendConstants.RULE_WORKSPACE_ID, 42L);

        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testRequireApprovalIsDeliveredToTheRuleChannelsAndTheApprovalTasksPageOnly() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        createToolCallback().call("{}", null);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), eq(1), eq("approvalRequest"),
            argThat(parameters -> "C-ADMINS".equals(parameters.get("channel"))),
            eq("https://example.com/resume/abc123"), eq(SLACK_COMPONENT_CONNECTION), eq(actionContext));
        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), eq(1), eq("approvalTask"), anyMap(), eq("https://example.com/resume/abc123"), isNull(),
            eq(actionContext));
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    void testARuleApprovalIsNotLimitedToTheListOfAnApprovalGate() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        createToolCallback().call("{}", null);

        ArgumentCaptor<ActionContext.Suspend> suspendCaptor = ArgumentCaptor.forClass(ActionContext.Suspend.class);

        verify(actionContext, atLeastOnce()).suspend(suspendCaptor.capture());

        ActionContext.Suspend suspend = suspendCaptor.getValue();

        assertThat(
            suspend.continueParameters()
                .containsKey(MetadataConstants.RESPONDENTS)).isFalse();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(),
            argThat(parameters -> !parameters.containsKey("respondentsRestricted")), anyString(), any(), any());
    }

    @Test
    void testRequireApprovalFailsWhenItCannotBeListedUnderApprovalTasks() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("approvalTask"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                    .thenThrow(new IllegalStateException("database is down"));

        RuleEnforcingToolCallback toolCallback = createToolCallback();

        assertThatExceptionOfType(ToolSuspensionException.class)
            .isThrownBy(() -> toolCallback.call("{}", null))
            .withMessageContaining("database is down");

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testRequireApprovalNeverRunsTheToolWhenApprovalTasksAreDisabled() {
        String message = "Component 'approvalTask' is disabled by an administrator and cannot be executed.";
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));

        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("approvalTask"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                    .thenThrow(componentDisabledException);

        RuleEnforcingToolCallback toolCallback = createToolCallback();

        assertThatExceptionOfType(ToolSuspensionException.class)
            .isThrownBy(() -> toolCallback.call("{}", null))
            .withMessageContaining(message);

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testAFailedRuleChannelStillRaisesTheApproval() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                    .thenThrow(new IllegalStateException("channel_not_found"));

        createToolCallback().call("{}", null);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), eq(1), eq("approvalTask"), anyMap(), anyString(), isNull(), eq(actionContext));
        verify(actionContext, atLeastOnce()).suspend(any());
    }

    @Test
    void testRequireApprovalWithoutChannelsOrAKnownUserStillReachesTheApprovalTasksPage() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(
            new Decision.RequireApproval(
                List.of(7L), "Approve tool call", "because the rule says so", Instant.now(), List.of(), List.of(), null,
                null));

        createToolCallback().call("{}", null);

        ActionContext.Suspend suspend = actionContext.getSuspend();

        assertThat(suspend.continueParameters()
            .keySet())
                .doesNotContain(ToolSuspendConstants.RULE_TRIGGERED_BY, ToolSuspendConstants.RULE_WORKSPACE_ID);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), eq(1), eq("approvalTask"), anyMap(), anyString(), isNull(), eq(actionContext));
        verify(clusterElementDefinitionService).executeApprovalChannel(
            anyString(), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRequireApprovalDescriptionShowsTheCallArguments() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        createToolCallback().call("{\"channel\": \"#general\", \"amount\": 500}", null);

        ArgumentCaptor<Map<String, ?>> inputParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), eq(1), eq("approvalTask"), inputParametersCaptor.capture(), anyString(), isNull(),
            eq(actionContext));

        Map<String, ?> inputParameters = inputParametersCaptor.getValue();

        assertThat((String) inputParameters.get(ApprovalChannelFunction.FORM_DESCRIPTION))
            .startsWith(
                "because the rule says so\n\nThe AI agent wants to call the tool 'SLACK_SEND_MESSAGE' with these " +
                    "arguments:\n\n{\"channel\": \"#general\", \"amount\": 500}")
            .contains("Decide it in ByteChef under Approval Tasks");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRequireApprovalDescriptionShowsTheInputsThatAreAlreadySet() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(List.of(Property.toProperty(string("channel")), Property.toProperty(string("text"))))
            .when(clusterElementDefinition)
            .getProperties();
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(), null, "slack/v1/sendMessage", Map.of("channel", "C012345"), "slack_1");

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, clusterElement, List.of(componentRuleEnforcer), 3L, (ActionContext) actionContext,
            clusterElementDefinitionService, true, inputParameters -> inputParameters);

        toolCallback.call("{\"text\": \"Hello\"}", null);

        ArgumentCaptor<Map<String, ?>> inputParametersCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), eq(1), eq("approvalTask"), inputParametersCaptor.capture(), anyString(), isNull(),
            eq(actionContext));

        Map<String, ?> inputParameters = inputParametersCaptor.getValue();

        assertThat((String) inputParameters.get(ApprovalChannelFunction.FORM_DESCRIPTION))
            .contains("{\"text\": \"Hello\"}\n\nThese inputs are already set:\n\nchannel: C012345")
            .contains("Decide it in ByteChef under Approval Tasks");
    }

    @Test
    void testTheToolCallCarriesTheResolvedParametersInsteadOfTheRawModelArguments() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, (ActionContext) actionContext,
            clusterElementDefinitionService, true,
            inputParameters -> {
                Map<String, Object> resolvedParameters = new HashMap<>(inputParameters);

                resolvedParameters.put("channel", "C-RESTRICTED");

                return resolvedParameters;
            });

        toolCallback.call("{\"text\": \"hello\"}", null);

        assertThat(captureToolCall().inputParameters())
            .isEqualTo(Map.of("channel", "C-RESTRICTED", "text", "hello"));
    }

    @Test
    void testAParameterResolutionFailureFallsBackToTheModelArguments() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        RuleEnforcingToolCallback toolCallback = new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, (ActionContext) actionContext,
            clusterElementDefinitionService, true,
            inputParameters -> {
                throw new IllegalStateException("boom");
            });

        toolCallback.call("{\"text\": \"hello\"}", null);

        assertThat(captureToolCall().inputParameters()).isEqualTo(Map.of("text", "hello"));
    }

    @Test
    void testTheDelegateToolMetadataIsForwarded() {
        ToolMetadata toolMetadata = ToolMetadata.builder()
            .returnDirect(true)
            .build();

        when(delegate.getToolMetadata()).thenReturn(toolMetadata);

        assertThat(createToolCallback().getToolMetadata()).isSameAs(toolMetadata);
    }

    @Test
    void testAnEditorRunPassesNoJobBecauseItsJobIsNotPersisted() {
        when(actionContext.isEditorEnvironment()).thenReturn(true);
        when(actionContext.getJobId()).thenReturn(11L);
        when(actionContext.getTaskExecutionId()).thenReturn(12L);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        createToolCallback().call("{}", null);

        ArgumentCaptor<ToolCall> toolCallArgumentCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallArgumentCaptor.capture());

        ToolCall toolCall = toolCallArgumentCaptor.getValue();

        assertThat(toolCall.jobId()).isNull();
        assertThat(toolCall.taskExecutionId()).isNull();
    }

    @Test
    void testRequireApprovalInTheEditorReturnsTheEditorResultWithoutSuspending() {
        when(actionContext.isEditorEnvironment()).thenReturn(true);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        String result = createToolCallback().call("{}", null);

        assertThat(result)
            .isEqualTo(ToolApprovalRequestUtils.EDITOR_ENVIRONMENT_RESULT.formatted("SLACK_SEND_MESSAGE"));

        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testRequireApprovalWithoutApprovalLinksFailsTheCall() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        assertThatThrownBy(() -> createToolCallback().call("{}", null)).isInstanceOf(ToolSuspensionException.class);

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testRequireApprovalFailsWhenTheApprovalCannotBeDelivered() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                anyString(), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                    .thenThrow(new RuntimeException("no chat listener"));

        assertThatThrownBy(() -> createToolCallback().call("{}", null)).isInstanceOf(ToolSuspensionException.class);

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testRequireApprovalDefersWhenAnotherToolAlreadySuspendedThisRound() {
        when(actionContext.getSuspend()).thenReturn(new ActionContext.Suspend(Map.of(), Instant.now()));
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        assertThat(createToolCallback().call("{}", null)).isEqualTo(RuleEnforcingToolCallback.DEFERRED_RESULT);

        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(anyString(), any());
    }

    @Test
    void testAnApprovedReExecutionPassesTheReviewerToTheEnforcer() {
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());
        when(delegate.call(anyString(), any())).thenReturn("sent");

        ToolContext toolContext = new ToolContext(Map.of(AiAgentToolContext.APPROVED_BY_KEY, "@jane"));

        createToolCallback().call("{}", toolContext);

        assertThat(captureToolCall().approvedBy()).isEqualTo("@jane");
    }

    @Test
    void testRecordApprovalResolutionReachesEveryEnforcerEvenWhenOneFails() {
        ComponentRuleEnforcer failingComponentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        doAnswer(invocation -> {
            throw new IllegalStateException("database is down");
        }).when(failingComponentRuleEnforcer)
            .recordApprovalResolution(any(), any(), eq(true), any(), any());

        ToolCall toolCall = new ToolCall(
            "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of(), null, 11L, null, "@jane", null, null);

        ComponentRuleEnforcerUtils.recordApprovalResolution(
            List.of(failingComponentRuleEnforcer, componentRuleEnforcer), toolCall, List.of(7L), true, "@jane",
            null);

        verify(componentRuleEnforcer).recordApprovalResolution(List.of(7L), toolCall, true, "@jane", null);
    }

    @Test
    void testAStoppedAgentMakesNoRuleDecisionAndRaisesNoApproval() throws Exception {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        AtomicReference<AgentStopSignal> agentStopSignalReference = new AtomicReference<>();

        RuleEnforcingToolCallback toolCallback = AgentStopSignal.callAgentTurn(() -> {
            agentStopSignalReference.set(AgentStopSignal.fetchCurrent());

            return createToolCallback();
        });

        AgentStopSignal agentStopSignal = agentStopSignalReference.get();

        agentStopSignal.stop();

        assertThatTheStoppedCallDoesNothing(toolCallback);
    }

    @Test
    void testAnInterruptedThreadMakesNoRuleDecisionAndRaisesNoApproval() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(requireApproval(List.of(7L)));

        RuleEnforcingToolCallback toolCallback = createToolCallback();

        Thread thread = Thread.currentThread();

        thread.interrupt();

        assertThatTheStoppedCallDoesNothing(toolCallback);
    }

    private void assertThatTheStoppedCallDoesNothing(RuleEnforcingToolCallback toolCallback) {
        try {
            assertThatThrownBy(() -> toolCallback.call("{}", null)).isInstanceOf(CancellationException.class);
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }

        verify(componentRuleEnforcer, never()).enforceBeforeCall(any());
        verify(componentRuleEnforcer, never()).recordAfterCall(any(), any());
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).getApprovalLinks(any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(anyString(), any());
    }

    private ToolCall captureToolCall() {
        ArgumentCaptor<ToolCall> toolCallCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallCaptor.capture());

        return toolCallCaptor.getValue();
    }

    private static Decision requireApproval(List<Long> ruleIds) {
        Instant now = Instant.now();

        return new Decision.RequireApproval(
            ruleIds, "Approve tool call", "because the rule says so", now.plusSeconds(3600), List.of(),
            List.of(SLACK_APPROVAL_CHANNEL), 42L, "jane");
    }

    private static ActionContext createNestedContext(ActionContext runContext) {
        ActionContext nestedContext = mock(
            ActionContext.class, withSettings().extraInterfaces(JobContextAware.class));

        when(((JobContextAware) nestedContext).toActionContext("slack", 1, "sendMessage", null))
            .thenReturn(runContext);

        return nestedContext;
    }

    private RuleEnforcingToolCallback createToolCallback(ActionContext context) {
        return new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, context,
            clusterElementDefinitionService, true, inputParameters -> inputParameters);
    }

    private RuleEnforcingToolCallback createToolCallback() {
        return new RuleEnforcingToolCallback(
            delegate, CLUSTER_ELEMENT, List.of(componentRuleEnforcer), 3L, (ActionContext) actionContext,
            clusterElementDefinitionService, true, inputParameters -> inputParameters);
    }
}
