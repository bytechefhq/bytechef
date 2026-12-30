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

package com.bytechef.component.ai.llm.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ToolApprovalRequestUtilsTest {

    private static final ApprovalChannel APPROVAL_TASK_APPROVAL_CHANNEL = new ApprovalChannel(
        "approvalTask", 1, "approvalTask", Map.of(), null);
    private static final ApprovalChannel CHAT_APPROVAL_CHANNEL = new ApprovalChannel(
        "chat", 1, "chat", Map.of(), null);
    private static final ApprovalChannel SLACK_APPROVAL_CHANNEL = new ApprovalChannel(
        "slack", 1, "slack", Map.of("channel", "C012345"), null);

    private static final Instant EXPIRES_AT = Instant.parse("2026-12-24T10:15:30Z");
    private static final String RESUME_ID = "v1.signed-resume-id";
    private static final String TOOL_INPUT = "{\"text\": \"hi\"}";
    private static final String TOOL_NAME = "SLACK_SEND_MESSAGE";

    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();

    private ActionContextAware actionContext;

    @BeforeEach
    void setUp() {
        actionContext = mock(ActionContextAware.class, withSettings().extraInterfaces(ActionContext.class));

        when(actionContext.isEditorEnvironment()).thenReturn(true);
        when(actionContext.isPausableTestRun()).thenReturn(true);
        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any());

        stubTitle("chat", "Chat");
        stubTitle("slack", "Slack");
    }

    @Test
    void testPausableRunSuspendsWithTheInteraction() {
        String result = ToolApprovalRequestUtils.raise(
            createRequest(null, List.of(CHAT_APPROVAL_CHANNEL, SLACK_APPROVAL_CHANNEL)));

        ActionContext.Suspend suspend = Objects.requireNonNull(suspendReference.get());

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspend)).isTrue();
        assertThat(suspend.expiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(suspend.continueParameters()).containsOnlyKeys(
            ToolSuspendConstants.GATED_TOOL_NAME, ToolSuspendConstants.GATED_TOOL_INPUT,
            MetadataConstants.TEST_RUN_INTERACTION, ToolSuspension.SUSPENDED_TOOL_RESULT);
        assertThat(suspend.continueParameters()
            .get(ToolSuspendConstants.GATED_TOOL_NAME)).isEqualTo(TOOL_NAME);
        assertThat(suspend.continueParameters()
            .get(ToolSuspendConstants.GATED_TOOL_INPUT)).isEqualTo(TOOL_INPUT);
        assertThat(suspend.continueParameters()
            .get(MetadataConstants.TEST_RUN_INTERACTION)).isEqualTo(
                Map.of(
                    "type", "approval_request", "toolName", TOOL_NAME, "toolInput", TOOL_INPUT,
                    "formTitle", "Approve tool call", "formDescription", "The agent wants to call the tool",
                    "expiresAt", "2026-12-24T10:15:30Z", "inputs", List.of(), "channels",
                    List.of(
                        Map.of("clusterElementName", "chat", "componentName", "chat", "label", "Chat"),
                        Map.of("clusterElementName", "slack", "componentName", "slack", "label", "Slack"))));
    }

    @Test
    void testPausableRunRunsNoChannelAndNoLinks() {
        ToolApprovalRequestUtils.raise(createRequest(null, List.of(SLACK_APPROVAL_CHANNEL)));

        assertThat(suspendReference.get()).isNotNull();

        verifyNoChannelAndNoLinks();
    }

    @Test
    void testNonPausableEditorRunKeepsTheEditorResult() {
        when(actionContext.isPausableTestRun()).thenReturn(false);

        assertEditorResult(createRequest(null, List.of(SLACK_APPROVAL_CHANNEL)));
    }

    @Test
    void testRuleRaisedApprovalKeepsTheEditorResultWhenPausable() {
        assertEditorResult(createRequest(SLACK_APPROVAL_CHANNEL, List.of()));
    }

    @Test
    void testSubflowBatchStillDefers() {
        ActionContext.Suspend subflowSuspend = new ActionContext.Suspend(
            Map.of(
                MetadataConstants.SUBFLOW_RESUME, true, ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
            null);

        suspendReference.set(subflowSuspend);

        String result = ToolApprovalRequestUtils.raise(createRequest(null, List.of(SLACK_APPROVAL_CHANNEL)));

        assertThat(ToolSuspension.isDeferredToolResult(result)).isTrue();
        assertThat(suspendReference.get()).isSameAs(subflowSuspend);

        verifyNoChannelAndNoLinks();
    }

    @Test
    void testAnApprovalWhoseChannelsAreAllDisabledFailsWithTheirTexts() {
        givenDeployedRun();
        refuse("slack", createDisabledException("slack"));
        refuse("chat", createDisabledException("chat"));

        assertThatThrownBy(
            () -> ToolApprovalRequestUtils.raise(
                createRequest(null, List.of(CHAT_APPROVAL_CHANNEL, SLACK_APPROVAL_CHANNEL))))
                    .isInstanceOf(ToolSuspensionException.class)
                    .hasMessageContaining("None of the 2 configured approval channels could deliver")
                    .hasMessageContaining(getDisabledMessage("slack"))
                    .hasMessageContaining(getDisabledMessage("chat"));

        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testTheErrorNamesTheDisabledChannelButNotTheTextOfAnotherFailure() {
        givenDeployedRun();
        refuse("chat", createDisabledException("chat"));
        refuse("slack", new IllegalStateException("I/O error on POST request for https://hooks.example.com/secret"));

        assertThatThrownBy(
            () -> ToolApprovalRequestUtils.raise(
                createRequest(null, List.of(CHAT_APPROVAL_CHANNEL, SLACK_APPROVAL_CHANNEL))))
                    .isInstanceOf(ToolSuspensionException.class)
                    .hasMessageContaining(getDisabledMessage("chat"))
                    .hasMessageNotContainingAny("https://", RESUME_ID);

        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testADisabledChannelDoesNotKeepTheOthersFromAsking() {
        givenDeployedRun();
        refuse("slack", createDisabledException("slack"));

        ToolApprovalRequestUtils.raise(createRequest(null, List.of(SLACK_APPROVAL_CHANNEL, CHAT_APPROVAL_CHANNEL)));

        assertThat(suspendReference.get()).isNotNull();
    }

    @Test
    void testListedPeopleAreAskedOverTheOtherChannelsWhileApprovalTasksAreDisabled() {
        givenDeployedRun();
        refuse("approvalTask", createDisabledException("approvalTask"));

        ToolApprovalRequestUtils.raise(
            createRequest(
                null, List.of(SLACK_APPROVAL_CHANNEL, APPROVAL_TASK_APPROVAL_CHANNEL), createRespondentParameters()));

        ActionContext.Suspend suspend = Objects.requireNonNull(suspendReference.get());

        assertThat(suspend.continueParameters()
            .get(MetadataConstants.DELIVERED_CHANNELS)).isEqualTo(List.of("slack"));
    }

    @Test
    void testAnApprovalOfListedPeopleFailsWhenApprovalTasksAreDisabledAndTheRunHasNoChat() {
        givenDeployedRun();
        refuse("approvalTask", createDisabledException("approvalTask"));
        refuse("chat", new IllegalStateException("not started from a chat conversation"));

        assertThatThrownBy(
            () -> ToolApprovalRequestUtils.raise(
                createRequest(
                    null, List.of(CHAT_APPROVAL_CHANNEL, APPROVAL_TASK_APPROVAL_CHANNEL),
                    createRespondentParameters())))
                        .isInstanceOf(ToolSuspensionException.class)
                        .hasMessageContaining(getDisabledMessage("approvalTask"))
                        .hasMessageNotContaining("ana@example.com");

        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testADisabledDefaultChatChannelFailsTheRequest() {
        givenDeployedRun();
        refuse("chat", createDisabledException("chat"));

        assertThatThrownBy(() -> ToolApprovalRequestUtils.raise(createRequest(null, List.of())))
            .isInstanceOf(ToolSuspensionException.class)
            .hasMessageContaining(getDisabledMessage("chat"))
            .hasMessageNotContainingAny("https://", RESUME_ID);

        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testTheChannelsThatDeliveredAreStoredWithThePausedRun() {
        givenDeployedRun();

        assertDeliveredChannels(createRequest(null, List.of()), "chat");
        assertDeliveredChannels(createRequest(null, List.of(SLACK_APPROVAL_CHANNEL)), "slack");
        assertDeliveredChannels(createRequest(SLACK_APPROVAL_CHANNEL, List.of()), "slack");
        assertDeliveredChannels(
            createRequest(SLACK_APPROVAL_CHANNEL, List.of(CHAT_APPROVAL_CHANNEL)), "slack", "chat");

        refuse("chat", new IllegalStateException("not started from a chat conversation"));

        assertDeliveredChannels(
            createRequest(null, List.of(CHAT_APPROVAL_CHANNEL, SLACK_APPROVAL_CHANNEL)), "slack");
    }

    private void givenDeployedRun() {
        when(actionContext.isEditorEnvironment()).thenReturn(false);
        when(actionContext.isPausableTestRun()).thenReturn(false);
        when(actionContext.getApprovalLinks(any())).thenReturn(
            new ApprovalLinks(
                "https://example.com", RESUME_ID, "https://example.com/resume/" + RESUME_ID,
                "https://example.com/approval/" + RESUME_ID, null));
    }

    private void refuse(String componentName, RuntimeException exception) {
        when(
            clusterElementDefinitionService.executeApprovalChannel(
                eq(componentName), anyInt(), any(), any(), any(), any(), any()))
                    .thenThrow(exception);
    }

    private static ComponentDisabledException createDisabledException(String componentName) {
        return new ComponentDisabledException(getDisabledMessage(componentName), mock(ErrorType.class));
    }

    private static String getDisabledMessage(String componentName) {
        return "Component '" + componentName + "' is disabled by an administrator and cannot be executed.";
    }

    private void assertDeliveredChannels(ToolApprovalRequestUtils.Request request, String... componentNames) {
        suspendReference.set(null);

        ToolApprovalRequestUtils.raise(request);

        ActionContext.Suspend suspend = Objects.requireNonNull(suspendReference.get());

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters.get(MetadataConstants.DELIVERED_CHANNELS)).isEqualTo(List.of(componentNames));
    }

    private void assertEditorResult(ToolApprovalRequestUtils.Request request) {
        assertThat(ToolApprovalRequestUtils.raise(request))
            .isEqualTo(ToolApprovalRequestUtils.EDITOR_ENVIRONMENT_RESULT.formatted(TOOL_NAME));

        verify(actionContext, never()).suspend(any());

        verifyNoChannelAndNoLinks();
    }

    private ToolApprovalRequestUtils.Request createRequest(
        @Nullable ApprovalChannel requiredApprovalChannel, List<ApprovalChannel> approvalChannels) {

        return createRequest(requiredApprovalChannel, approvalChannels, Map.of());
    }

    private ToolApprovalRequestUtils.Request createRequest(
        @Nullable ApprovalChannel requiredApprovalChannel, List<ApprovalChannel> approvalChannels,
        Map<String, Object> additionalContinueParameters) {

        return new ToolApprovalRequestUtils.Request(
            TOOL_NAME, TOOL_INPUT, "Approve tool call", "The agent wants to call the tool", EXPIRES_AT,
            requiredApprovalChannel, approvalChannels, additionalContinueParameters, clusterElementDefinitionService,
            actionContext);
    }

    private static Map<String, Object> createRespondentParameters() {
        return Respondents.toContinueParameters(
            List.of(new Respondent(Place.BYTECHEF, "ana@example.com", null)), List.of());
    }

    private void stubTitle(String name, String title) {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getTitle()).thenReturn(title);
        when(clusterElementDefinitionService.getClusterElementDefinition(name, 1, name))
            .thenReturn(clusterElementDefinition);
    }

    private void verifyNoChannelAndNoLinks() {
        verify(actionContext, never()).getApprovalLinks(any());
        verify(actionContext, never()).getResumeUrl();
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
    }
}
