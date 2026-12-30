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

import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.ai.llm.tool.AgentStopSignal;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApprovalGateToolCallbackTest {

    private static final String DISABLED_MESSAGE =
        "Component 'slack' is disabled by an administrator and cannot be executed.";

    private static final ClusterElement GATED_TOOL_CLUSTER_ELEMENT = new ClusterElement(
        null, null, Map.of(), null, "slack/v1/sendMessage", Map.of(), "slack_2");

    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com", "abc123", "https://example.com/job/resume/abc123", "https://example.com/resume/abc123");

    private static final String LINK_ONLY_MESSAGE =
        "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a ByteChef account, "
            +
            "which can answer on the page.";
    private static final List<Respondent> RESPONDENTS = List.of(
        new Respondent(Place.SLACK, "U1ABC", "Ana"), new Respondent(Place.BYTECHEF, "ana@example.com", null));

    private final ToolCallback delegate = mock(ToolCallback.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final AtomicReference<ActionContext.Suspend> suspendReference = new AtomicReference<>();
    private ActionContextAware actionContext;

    @BeforeEach
    void setUp() {
        actionContext = mock(ActionContextAware.class, withSettings().extraInterfaces(ActionContext.class));

        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any(ActionContext.Suspend.class));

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
    void testFirstCallDeliversDefaultChatChannelAndSuspends() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        String result = gate.call("{\"channel\": \"#general\"}", null);

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), eq(1), eq("chat"), channelInputParametersArgumentCaptor.capture(),
            eq("https://example.com/resume/abc123"), isNull(), eq(actionContext));

        assertThat(channelInputParametersArgumentCaptor.getValue())
            .containsEntry("resumeId", "abc123")
            .containsEntry("resumeUrl", "https://example.com/job/resume/abc123");

        Map<String, ?> continueParameters = suspendReference.get()
            .continueParameters();

        assertThat(continueParameters.get(ToolSuspendConstants.GATED_TOOL_NAME)).isEqualTo("SLACK_SEND_MESSAGE");
        assertThat(continueParameters.get(ToolSuspendConstants.GATED_TOOL_INPUT))
            .isEqualTo("{\"channel\": \"#general\"}");
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RESUME)).isEqualTo(true);
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS)).isInstanceOf(Map.class);
        assertThat(continueParameters.containsKey(MetadataConstants.APPROVAL_REVIEWER_REQUIRED)).isFalse();
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RAISED_AT)).isNotNull();

        verify(delegate, never()).call(any());
        verify(delegate, never()).call(any(), any());
    }

    @Test
    void testNobodyIsAskedToApproveADisabledTool() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        doThrow(new ComponentDisabledException(
            DISABLED_MESSAGE, mock(ErrorType.class)))
                .when(clusterElementDefinitionService)
                .checkToolEnabled("slack", 1, "sendMessage");

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        assertThatThrownBy(() -> gate.call("{}", null))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage(DISABLED_MESSAGE);

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());
    }

    @Test
    void testTheRequestShowsTheInputsThatAreAlreadySet() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        doReturn(List.of(Property.toProperty(string("channel")), Property.toProperty(string("text"))))
            .when(clusterElementDefinition)
            .getProperties();
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);

        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(), null, "slack/v1/sendMessage", Map.of("channel", "C012345"), "slack_1");

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, clusterElement, null, List.of(), Map.of(), clusterElementDefinitionService, actionContext, null);

        gate.call("{\"text\": \"Hello\"}", null);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), eq(1), eq("chat"), channelInputParametersArgumentCaptor.capture(), anyString(), isNull(),
            eq(actionContext));

        assertThat(channelInputParametersArgumentCaptor.getValue())
            .containsEntry(
                ApprovalChannelFunction.FORM_DESCRIPTION,
                "The AI agent wants to call the tool 'SLACK_SEND_MESSAGE' with these arguments:\n\n" +
                    "{\"text\": \"Hello\"}\n\nThese inputs are already set:\n\nchannel: C012345");
    }

    @Test
    void testEditorEnvironmentNeitherSendsTheRequestNorSuspends() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(true);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        String result = gate.call("{}", null);

        assertThat(result)
            .isEqualTo(
                "The tool 'SLACK_SEND_MESSAGE' needs human approval, and approval requests cannot be sent in this test "
                    +
                    "run, so the tool was not run. Do not perform the action; tell the user that it needs approval, " +
                    "which is possible after the workflow or agent is deployed.");

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());
    }

    @Test
    void testDefersWithoutSendingTheRequestWhileASubflowBatchIsOpen() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        suspendReference.set(
            new ActionContext.Suspend(
                Map.of(
                    MetadataConstants.SUBFLOW_RESUME, true,
                    ToolSuspension.SUSPENDED_TOOL_RESULTS, List.of("marker-1")),
                null));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        String result = gate.call("{}", null);

        assertThat(ToolSuspension.isDeferredToolResult(result)).isTrue();

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());
    }

    @Test
    void testMissingResumeUrlFailsTheAgent() {
        when(actionContext.getApprovalLinks(any())).thenReturn(null);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        assertThatThrownBy(() -> gate.call("{}", null)).isInstanceOf(ToolSuspensionException.class);

        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testFanOutDeliversRemainingChannelsWhenOneFails() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("channel_not_found"));

        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(null, null, Map.of(), null, "slack/v1/approvalChannel", Map.of(), "slack_1"),
            new ClusterElement(
                null, null, Map.of(), null, "approvalTask/v1/approvalTask", Map.of(), "approvalTask_1"));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null);

        String result = gate.call("{}", null);

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    void testFanOutFailsTheAgentWhenEveryChannelFails() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        when(clusterElementDefinitionService.executeApprovalChannel(
            anyString(), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("channel_not_found"));

        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(null, null, Map.of(), null, "slack/v1/approvalChannel", Map.of(), "slack_1"),
            new ClusterElement(null, null, Map.of(), null, "discord/v1/approvalChannel", Map.of(), "discord_1"));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null);

        assertThatThrownBy(() -> gate.call("{}", null))
            .isInstanceOf(ToolSuspensionException.class)
            .hasCauseInstanceOf(IllegalStateException.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("discord"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        verify(actionContext, never()).suspend(any());
    }

    @Test
    void testFallbackChannelIsLeftOutWhenAnotherChannelDelivers() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        createGateWithFallback().call("{}", null);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
    }

    @Test
    void testFallbackChannelDeliversWhenNoOtherChannelCan() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                .thenThrow(new IllegalStateException("not started from a chat conversation"));

        createGateWithFallback().call("{}", null);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), anyMap(), anyString(), any(), any());
        assertThat(suspendReference.get()).isNotNull();
    }

    @Test
    void testListIsStoredWithThePausedRun() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        createSlackGate(RESPONDENTS, Map.of()).call("{}", null);

        Map<String, ?> continueParameters = suspendReference.get()
            .continueParameters();

        assertThat(Respondents.fromContinueParameters(continueParameters)).contains(RESPONDENTS);
        assertThat(continueParameters.get(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isEqualTo(List.of(10L));
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RESUME)).isEqualTo(true);
        assertThat(String.valueOf(continueParameters.get(MetadataConstants.APPROVAL_FORM_PARAMETERS)))
            .doesNotContain("U1ABC")
            .doesNotContain("respondents", "respondentConnectionIds");
    }

    @Test
    void testRestrictedFlagReachesTheChannel() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        createSlackGate(
            RESPONDENTS, Map.of("respondentPlaces", List.of("TELEGRAM"), "respondentsRestricted", false))
                .call("{}", null);

        assertThat(captureChannelInputParameters("slack"))
            .containsEntry(ApprovalChannelFunction.RESPONDENT_PLACES, List.of("SLACK", "BYTECHEF"))
            .containsEntry(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true)
            .doesNotContainKeys(MetadataConstants.RESPONDENTS, MetadataConstants.RESPONDENT_CONNECTION_IDS);
    }

    @Test
    void testRestrictedFlagReachesTheDefaultChatChannel() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        List<Respondent> respondents = List.of(new Respondent(Place.BYTECHEF, "ana@example.com", null));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null, respondents);

        gate.call("{}", null);

        assertThat(captureChannelInputParameters("chat"))
            .containsEntry(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, true)
            .doesNotContainKeys(MetadataConstants.RESPONDENTS, MetadataConstants.RESPONDENT_CONNECTION_IDS);
    }

    @Test
    void testNoListBehavesAsBefore() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        createSlackGate(null, Map.of()).call("{}", null);

        assertThat(captureChannelInputParameters("slack"))
            .doesNotContainKeys(
                MetadataConstants.RESPONDENTS, ApprovalChannelFunction.RESPONDENT_PLACES,
                ApprovalChannelFunction.RESPONDENTS_RESTRICTED);
        assertThat(
            suspendReference.get()
                .continueParameters()
                .containsKey(MetadataConstants.RESPONDENTS)).isFalse();
        assertThat(
            suspendReference.get()
                .continueParameters()
                .containsKey(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isFalse();
    }

    @Test
    void testEmptyListFailsBeforeAsking() {
        assertFailsBeforeAsking(List.of(), "Who Can Answer lists nobody, so nobody could answer.");
    }

    @Test
    void testUnreachableListFailsBeforeAsking() {
        assertFailsBeforeAsking(
            List.of(new Respondent(Place.TELEGRAM, "42", null)),
            "Nobody on the Who Can Answer list can answer through the chosen channels. Add a channel for one of " +
                "them, or a ByteChef account, which can answer on the page.");
    }

    @Test
    void testALinkThatNobodyOnTheListCanAnswerFailsTheAgent() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        refuseALinkWithoutAByteChefAccount();

        List<Respondent> slackRespondents = List.of(new Respondent(Place.SLACK, "U1", null));

        ApprovalGateToolCallback gate = createSlackGate(slackRespondents, Map.of());

        assertThatThrownBy(() -> gate.call("{}", null))
            .isInstanceOf(ToolSuspensionException.class)
            .hasRootCauseMessage(LINK_ONLY_MESSAGE);

        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());

        ApprovalGateToolCallback reachableGate = createSlackGate(RESPONDENTS, Map.of());

        String result = reachableGate.call("{}", null);

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
    }

    @Test
    void testOnlyAChannelNobodyOnTheListAnswersThroughDeliveringFailsTheAgent() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        RuntimeException slackException = new RuntimeException("channel_not_found");

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), anyMap(), anyString(), any(), any()))
                .thenThrow(slackException);

        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(null, null, Map.of(), null, "slack/v1/slack", Map.of(), "slack_1"),
            new ClusterElement(null, null, Map.of(), null, "email/v1/email", Map.of(), "email_1"));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null, List.of(new Respondent(Place.SLACK, "U1", null)));

        assertThatThrownBy(() -> gate.call("{}", null))
            .isInstanceOf(ToolSuspensionException.class)
            .hasMessageContaining("nobody on the Who Can Answer list can answer")
            .hasCauseInstanceOf(IllegalStateException.class)
            .hasRootCause(slackException);

        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());

        ApprovalGateToolCallback reachableGate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null, RESPONDENTS);

        String result = reachableGate.call("{}", null);

        assertThat(ToolSuspension.isSuspendedToolResult(result, suspendReference.get())).isTrue();
    }

    private void assertFailsBeforeAsking(List<Respondent> respondents, String message) {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        ApprovalGateToolCallback gate = createSlackGate(respondents, Map.of());

        assertThatThrownBy(() -> gate.call("{}", null))
            .isInstanceOf(ToolSuspensionException.class)
            .hasMessage(message)
            .hasCauseInstanceOf(IllegalArgumentException.class);

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).getApprovalLinks(any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any(), any());
    }

    private Map<String, Object> captureChannelInputParameters(String componentName) {
        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq(componentName), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(),
            any(), any());

        return channelInputParametersArgumentCaptor.getValue();
    }

    private void refuseALinkWithoutAByteChefAccount() {
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    Map<String, ?> channelInputParameters = invocation.getArgument(3);

                    List<?> places = (List<?>) channelInputParameters.get(ApprovalChannelFunction.RESPONDENT_PLACES);

                    if (places != null && !places.contains("BYTECHEF")) {
                        throw new IllegalStateException(LINK_ONLY_MESSAGE);
                    }

                    return null;
                });
    }

    private ApprovalGateToolCallback createSlackGate(
        @Nullable List<Respondent> respondents, Map<String, ?> channelParameters) {

        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(null, null, Map.of(), null, "slack/v1/slack", channelParameters, "slack_1"));

        return new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels,
            Map.of(
                "slack_1", new ComponentConnection("slack", 1, 10L, Map.of(), null), "slack_2",
                new ComponentConnection("slack", 1, 20L, Map.of(), null)),
            clusterElementDefinitionService, actionContext, null, respondents);
    }

    private ApprovalGateToolCallback createGateWithFallback() {
        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(
                null, null, Map.of(), null, "approvalTask/v1/approvalTask", Map.of("fallback", true),
                "approvalTask_1"),
            new ClusterElement(null, null, Map.of(), null, "chat/v1/chat", Map.of(), "chat_1"));

        return new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null);
    }

    @Test
    void testConfiguredApprovalExpiryDrivesSuspendExpiry() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext,
            Duration.ofHours(4));

        gate.call("{}", null);

        Instant expiresAt = suspendReference.get()
            .expiresAt();

        assertThat(expiresAt).isBetween(
            Instant.now()
                .plus(Duration.ofHours(3)),
            Instant.now()
                .plus(Duration.ofHours(5)));
    }

    @Test
    void testApprovalLinksAreMintedForTheDefaultApprovalExpiry() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);

        gate.call("{}", null);

        Instant expiresAt = suspendReference.get()
            .expiresAt();

        verify(actionContext).getApprovalLinks(expiresAt);

        assertThat(expiresAt).isBetween(
            Instant.now()
                .plus(ActionContextAware.DEFAULT_APPROVAL_EXPIRY)
                .minus(Duration.ofMinutes(1)),
            Instant.now()
                .plus(ActionContextAware.DEFAULT_APPROVAL_EXPIRY));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGateNameTitlesTheApprovalRequest() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, "Outbound messages", List.of(), Map.of(),
            clusterElementDefinitionService, actionContext,
            null);

        gate.call("{}", null);

        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), eq(1), eq("chat"), channelInputParametersArgumentCaptor.capture(), anyString(), isNull(),
            eq(actionContext));

        assertThat(channelInputParametersArgumentCaptor.getValue())
            .containsEntry("formTitle", "Outbound messages: approve tool call SLACK_SEND_MESSAGE");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testChannelParametersCannotOverrideServerOwnedKeys() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        Map<String, Object> channelParameters = Map.of(
            "expiresAt", "2000-01-01T00:00:00Z", "formTitle", "Spoofed title", "formDescription", "Spoofed",
            "resumeId", "spoofed", "channel", "#approvals");

        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(null, null, Map.of(), null, "slack/v1/approvalChannel", channelParameters, "slack_1"));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null);

        gate.call("{}", null);

        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(), any(),
            any());

        Instant expiresAt = suspendReference.get()
            .expiresAt();

        assertThat(channelInputParametersArgumentCaptor.getValue())
            .containsEntry("expiresAt", expiresAt.toString())
            .containsEntry("formTitle", "Approve tool call: SLACK_SEND_MESSAGE")
            .containsEntry("resumeId", "abc123")
            .containsEntry("channel", "#approvals");
        assertThat((String) channelInputParametersArgumentCaptor.getValue()
            .get("formDescription")).startsWith("The AI agent wants to call the tool 'SLACK_SEND_MESSAGE'");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testMintedShortResumeIdIsPassedToChannels() {
        when(actionContext.getApprovalLinks(any())).thenReturn(
            new ApprovalLinks(
                "https://example.com", "abc123", "https://example.com/job/resume/abc123",
                "https://example.com/resume/abc123", "short-1"));
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        assertThat(deliverToTelegram(Map.of("chat_id", "7", "shortResumeId", "spoofed")))
            .containsEntry("shortResumeId", "short-1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testChannelParametersCannotSupplyAShortResumeIdTheServerDidNotMint() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(actionContext.isEditorEnvironment()).thenReturn(false);

        assertThat(deliverToTelegram(Map.of("chat_id", "7", "shortResumeId", "spoofed")))
            .doesNotContainKey("shortResumeId");
    }

    @Test
    void testAStoppedAgentRaisesNoApproval() throws Exception {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        AtomicReference<AgentStopSignal> agentStopSignalReference = new AtomicReference<>();

        ApprovalGateToolCallback gate = AgentStopSignal.callAgentTurn(() -> {
            agentStopSignalReference.set(AgentStopSignal.fetchCurrent());

            return createGate();
        });

        AgentStopSignal agentStopSignal = agentStopSignalReference.get();

        agentStopSignal.stop();

        assertThatTheStoppedCallDoesNothing(gate);
    }

    @Test
    void testAnInterruptedThreadRaisesNoApproval() {
        when(actionContext.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        ApprovalGateToolCallback gate = createGate();

        Thread thread = Thread.currentThread();

        thread.interrupt();

        assertThatTheStoppedCallDoesNothing(gate);
    }

    private void assertThatTheStoppedCallDoesNothing(ApprovalGateToolCallback gate) {
        try {
            assertThatThrownBy(() -> gate.call("{}", null)).isInstanceOf(CancellationException.class);
        } finally {
            assertThat(Thread.interrupted()).isTrue();
        }

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            any(), anyInt(), any(), any(), any(), any(), any());
        verify(actionContext, never()).getApprovalLinks(any());
        verify(actionContext, never()).suspend(any());
        verify(delegate, never()).call(any());
        verify(delegate, never()).call(any(), any());
    }

    private ApprovalGateToolCallback createGate() {
        return new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, List.of(), Map.of(), clusterElementDefinitionService,
            actionContext, null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> deliverToTelegram(Map<String, Object> channelParameters) {
        List<ClusterElement> approvalChannels = List.of(
            new ClusterElement(
                null, null, Map.of(), null, "telegram/v1/approvalChannel", channelParameters, "telegram_1"));

        ApprovalGateToolCallback gate = new ApprovalGateToolCallback(
            delegate, GATED_TOOL_CLUSTER_ELEMENT, null, approvalChannels, Map.of(), clusterElementDefinitionService,
            actionContext, null);

        gate.call("{}", null);

        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("telegram"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(), any(),
            any());

        return channelInputParametersArgumentCaptor.getValue();
    }
}
