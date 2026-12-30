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

package com.bytechef.component.approval.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RequestApprovalApprovalActionTest {

    private static final ApprovalLinks APPROVAL_LINKS = new ApprovalLinks(
        "https://example.com/api", "abc", "https://example.com/api/job/resume/abc",
        "https://example.com/api/resume/abc");

    private static final String LINK_ONLY_MESSAGE =
        "The people on the Who Can Answer list cannot answer this request in a Slack message. Add a ByteChef account, "
            +
            "which can answer on the page.";
    private static final List<Map<String, String>> RESPONDENTS = List.of(
        Map.of("place", "SLACK", "id", "U1ABC", "name", "Ana"), Map.of("place", "BYTECHEF", "id", "ana@example.com"));

    @Test
    void testPerformRoutesApprovalChannelThroughTokenRefreshAwareService() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        ComponentConnection componentConnection = new ComponentConnection(
            "googleMail", 1, 5L, Map.of("access_token", "expired"), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

        Parameters inputParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of(
                            "name", "googleMail_1",
                            "type", "googleMail/v1/googleMail",
                            "parameters", Map.of("subject", "Please approve"))))));

        performFunction.apply(inputParameters, Map.of("googleMail_1", componentConnection), extensions, context);

        verify(clusterElementDefinitionService, times(1)).executeApprovalChannel(
            eq("googleMail"), eq(1), eq("googleMail"), any(), eq("https://example.com/api/resume/abc"),
            eq(componentConnection), eq(context));
    }

    @Test
    void testResumePerformAlwaysOutputsACommentAndAnApprover() throws Exception {
        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(
            mock(ClusterElementDefinitionService.class));

        ResumePerformFunction resumePerformFunction = (ResumePerformFunction) actionDefinition.getResumePerform()
            .orElseThrow();

        Parameters emptyParameters = ParametersFactory.create(Map.of());

        ResumeResponse withoutComment = resumePerformFunction.apply(
            emptyParameters, emptyParameters, emptyParameters, ParametersFactory.create(Map.of("approved", true)),
            mock(ActionContext.class));

        assertThat(withoutComment)
            .containsEntry("approved", true)
            .containsEntry("approvedBy", "")
            .containsEntry("comment", "");

        ResumeResponse withComment = resumePerformFunction.apply(
            emptyParameters, emptyParameters, emptyParameters,
            ParametersFactory.create(Map.of("approved", false, "comment", "Too expensive")),
            mock(ActionContext.class));

        assertThat(withComment)
            .containsEntry("approved", false)
            .containsEntry("comment", "Too expensive");

        ResumeResponse withApprover = resumePerformFunction.apply(
            emptyParameters, emptyParameters, emptyParameters,
            ParametersFactory.create(Map.of("approved", true, "approvedBy", "@jane")), mock(ActionContext.class));

        assertThat(withApprover).containsEntry("approvedBy", "@jane");

        Map<String, Object> nullApproverData = new HashMap<>();

        nullApproverData.put("approved", true);
        nullApproverData.put("approvedBy", null);

        ResumeResponse withNullApprover = resumePerformFunction.apply(
            emptyParameters, emptyParameters, emptyParameters, ParametersFactory.create(nullApproverData),
            mock(ActionContext.class));

        assertThat(withNullApprover).containsEntry("approvedBy", "");
    }

    @Test
    void testResumePerformOutputsEveryFormInputWithItsDeclaredType() throws Exception {
        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(
            mock(ClusterElementDefinitionService.class));

        ResumePerformFunction resumePerformFunction = (ResumePerformFunction) actionDefinition.getResumePerform()
            .orElseThrow();

        Parameters emptyParameters = ParametersFactory.create(Map.of());
        Parameters inputParameters = ParametersFactory.create(
            Map.of(
                "inputs",
                List.of(
                    Map.of("fieldName", "amount", "fieldType", 9, "required", true),
                    Map.of("fieldName", "reason", "fieldType", 6),
                    Map.of("fieldName", "confirmed", "fieldType", 1),
                    Map.of("fieldName", "dueDate", "fieldType", 2))));

        ResumeResponse resumeResponse = resumePerformFunction.apply(
            inputParameters, emptyParameters, emptyParameters,
            ParametersFactory.create(Map.of("approved", true, "amount", "7")), mock(ActionContext.class));

        assertThat(resumeResponse)
            .containsEntry("amount", 7L)
            .containsEntry("reason", "")
            .containsEntry("confirmed", false)
            .containsEntry("dueDate", null);
    }

    @Test
    void testPerformMarksTheSuspendAsAnApproval() throws Exception {
        ActionContextAware context = createContext();

        performWithSlack(Map.of(), Map.of(), mock(ClusterElementDefinitionService.class), context);

        Map<String, ?> continueParameters = captureContinueParameters(context);

        assertThat((Boolean) continueParameters.get(MetadataConstants.APPROVAL_RESUME)).isTrue();
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RAISED_AT)).isNotNull();
    }

    @Test
    void testTheChannelsThatDeliveredAreStoredWithThePausedRun() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("channel_not_found"));

        perform(
            Map.of(),
            List.of(
                Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/slack"),
                Map.of("name", "chat_1", "parameters", Map.of(), "type", "chat/v1/chat")),
            clusterElementDefinitionService, context);

        assertThat(captureContinueParameters(context).get(MetadataConstants.DELIVERED_CHANNELS))
            .isEqualTo(List.of("chat"));
    }

    @Test
    void testPerformFailsWithoutChannels() {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        assertThatThrownBy(() -> perform(Map.of(), List.of(), clusterElementDefinitionService, context))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Add at least one channel to ask for approval through.");

        verifyNoInteractions(clusterElementDefinitionService);
        verify(context, never()).suspend(any(Suspend.class));
    }

    @Test
    void testPerformDeliversRemainingChannelsWhenOneFails() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("channel_not_found"));

        Parameters inputParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel"),
                        Map.of(
                            "name", "approvalTask_1", "parameters", Map.of(),
                            "type", "approvalTask/v1/approvalTask")))));

        performFunction.apply(inputParameters, Map.of(), extensions, context);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> channelInputParametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(),
            eq(APPROVAL_LINKS.formUrl()), any(), any());
        verify(context).suspend(any(ActionContext.Suspend.class));

        assertThat(channelInputParametersArgumentCaptor.getValue())
            .containsEntry("resumeId", APPROVAL_LINKS.resumeId())
            .containsEntry("resumeUrl", APPROVAL_LINKS.resumeUrl());
    }

    @Test
    void testPerformLeavesOutTheFallbackChannelWhenAnotherChannelDelivers() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        performWithFallbackChannel(clusterElementDefinitionService);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), any(), anyString(), any(), any());
        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), any(), anyString(), any(), any());
    }

    @Test
    void testPerformUsesTheFallbackChannelWhenNoOtherChannelDelivers() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("chat"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(new IllegalStateException("not started from a chat conversation"));

        performWithFallbackChannel(clusterElementDefinitionService);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("approvalTask"), anyInt(), anyString(), any(), anyString(), any(), any());
    }

    private static void performWithFallbackChannel(ClusterElementDefinitionService clusterElementDefinitionService)
        throws Exception {

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of(
                            "name", "approvalTask_1", "parameters", Map.of("fallback", true),
                            "type", "approvalTask/v1/approvalTask"),
                        Map.of("name", "chat_1", "parameters", Map.of(), "type", "chat/v1/chat")))));

        performFunction.apply(ParametersFactory.create(Map.of()), Map.of(), extensions, context);

        verify(context).suspend(any(ActionContext.Suspend.class));
    }

    @Test
    void testPerformFailsWhenEveryChannelFails() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        when(clusterElementDefinitionService.executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("channel_not_found"));

        Parameters inputParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel"),
                        Map.of(
                            "name", "discord_1", "parameters", Map.of(), "type", "discord/v1/approvalChannel")))));

        IllegalStateException illegalStateException = assertThrows(
            IllegalStateException.class,
            () -> performFunction.apply(inputParameters, Map.of(), extensions, context));

        assertThat(illegalStateException.getCause()).isNull();
        assertThat(illegalStateException.getMessage())
            .startsWith("None of the 2 configured approval channels could deliver the approval request.")
            .contains("slack/approvalChannel: channel_not_found")
            .contains("discord/approvalChannel: channel_not_found");
        assertThat(illegalStateException.getSuppressed()).hasSize(2);

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any());
        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("discord"), anyInt(), anyString(), any(), anyString(), any(), any());
        verify(context, never()).suspend(any(ActionContext.Suspend.class));
    }

    @Test
    void testPerformNamesADisabledOnlyChannelAndDoesNotSuspend() throws Exception {
        String message = "Component 'slack' is disabled by an administrator and cannot be executed.";
        ComponentDisabledException componentDisabledException = new ComponentDisabledException(
            message, mock(ErrorType.class));
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);
        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(componentDisabledException);

        Parameters inputParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel")))));

        IllegalStateException illegalStateException = assertThrows(
            IllegalStateException.class,
            () -> performFunction.apply(inputParameters, Map.of(), extensions, context));

        assertThat(illegalStateException.getMessage())
            .contains("slack/approvalChannel: " + message)
            .doesNotContain("https://");

        verify(context, never()).suspend(any(ActionContext.Suspend.class));
    }

    @Test
    void testPerformPublishesExpiresAtToChannels() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Parameters inputParameters = ParametersFactory.create(Map.of("expiresIn", 4, "expiresInUnit", "HOURS"));
        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel")))));

        performFunction.apply(inputParameters, Map.of(), extensions, context);

        ArgumentCaptor<Map<String, ?>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(), any(),
            any());

        Map<String, ?> channelInputParameters = channelInputParametersArgumentCaptor.getValue();

        Instant expiresAt = Instant.parse((String) channelInputParameters.get("expiresAt"));

        assertTrue(expiresAt.isAfter(Instant.now()
            .plus(3, ChronoUnit.HOURS)));
        assertTrue(expiresAt.isBefore(Instant.now()
            .plus(5, ChronoUnit.HOURS)));
    }

    @Test
    void testPerformPassesTheMintedShortResumeIdToChannels() throws Exception {
        Map<String, ?> channelInputParameters = deliverToTelegram(
            new ApprovalLinks(
                "https://example.com/api", "abc", "https://example.com/api/job/resume/abc",
                "https://example.com/api/resume/abc", "short-1"));

        assertThat(channelInputParameters.get("shortResumeId")).isEqualTo("short-1");
    }

    @Test
    void testPerformDropsAChannelSuppliedShortResumeIdWhenNoneWasMinted() throws Exception {
        Map<String, ?> channelInputParameters = deliverToTelegram(APPROVAL_LINKS);

        assertThat(channelInputParameters.containsKey("shortResumeId")).isFalse();
    }

    @Test
    void testPerformKeepsAChannelSuppliedRequestKindOutOfTheApprovalRequest() throws Exception {
        Map<String, ?> channelInputParameters = deliverWithRequestKind(
            Map.of(), Map.of("chat_id", "7", "requestKind", "QUESTION"));

        assertThat(channelInputParameters.get("chat_id")).isEqualTo("7");
        assertThat(channelInputParameters.containsKey("requestKind")).isFalse();
    }

    @Test
    void testPerformKeepsAnInputSuppliedRequestKindOutOfTheApprovalRequest() throws Exception {
        Map<String, ?> channelInputParameters = deliverWithRequestKind(
            Map.of("requestKind", "QUESTION"), Map.of("chat_id", "7"));

        assertThat(channelInputParameters.containsKey("requestKind")).isFalse();
    }

    @Test
    void testListIsStoredWithThePausedRun() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        performWithSlack(Map.of("respondents", RESPONDENTS), Map.of(), clusterElementDefinitionService, context);

        Map<String, ?> continueParameters = captureContinueParameters(context);

        assertThat(continueParameters.get(MetadataConstants.RESPONDENTS)).isEqualTo(RESPONDENTS);
        assertThat(continueParameters.get(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isEqualTo(List.of(10L));
        assertThat(continueParameters.get(MetadataConstants.APPROVAL_RESUME)).isEqualTo(true);
    }

    @Test
    void testConnectionsAreStoredInAnEditorRun() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        when(context.isEditorEnvironment()).thenReturn(true);

        performWithSlack(Map.of("respondents", RESPONDENTS), Map.of(), clusterElementDefinitionService, context);

        assertThat(captureContinueParameters(context).get(MetadataConstants.RESPONDENT_CONNECTION_IDS))
            .isEqualTo(List.of(10L));
        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testRestrictedFlagReachesTheChannel() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        performWithSlack(
            Map.of("respondents", RESPONDENTS),
            Map.of(
                "respondentConnectionIds", List.of(66L), "respondentPlaces", List.of("TELEGRAM"),
                "respondentsRestricted", false),
            clusterElementDefinitionService, createContext());

        Map<String, ?> channelInputParameters = captureSlackInputParameters(clusterElementDefinitionService);

        assertThat(channelInputParameters.get("respondentsRestricted")).isEqualTo(true);
        assertThat(channelInputParameters.get("respondentPlaces")).isEqualTo(List.of("SLACK", "BYTECHEF"));
        assertThat(channelInputParameters.containsKey("respondents")).isFalse();
        assertThat(channelInputParameters.containsKey("respondentConnectionIds")).isFalse();
    }

    @Test
    void testOnlyTheChatAndTheApprovalTaskChannelGetTheEmails() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        Map<String, Object> channelParameterMap = Map.of("respondentEmails", List.of("eve@example.com"));

        List<Map<String, Object>> approvalChannels = List.of(
            Map.of("name", "chat_1", "parameters", channelParameterMap, "type", "chat/v1/chat"),
            Map.of("name", "approvalTask_1", "parameters", channelParameterMap, "type", "approvalTask/v1/approvalTask"),
            Map.of("name", "slack_1", "parameters", channelParameterMap, "type", "slack/v1/slack"),
            Map.of("name", "myApprovals_1", "parameters", channelParameterMap, "type", "myApprovals/v1/ask"));

        perform(
            Map.of("respondents", RESPONDENTS), approvalChannels, clusterElementDefinitionService, createContext());

        for (String componentName : List.of("chat", "approvalTask")) {
            Map<String, ?> channelInputParameters = captureInputParameters(
                clusterElementDefinitionService, componentName);

            assertThat(channelInputParameters.get("respondentEmails")).isEqualTo(List.of("ana@example.com"));
        }

        for (String componentName : List.of("slack", "myApprovals")) {
            Map<String, ?> channelInputParameters = captureInputParameters(
                clusterElementDefinitionService, componentName);

            assertThat(channelInputParameters.get("respondentsRestricted")).isEqualTo(true);
            assertThat(channelInputParameters.containsKey("respondentEmails")).isFalse();
        }
    }

    @Test
    void testNoListBehavesAsBefore() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        performWithSlack(
            Map.of("respondentPlaces", List.of("SLACK"), "respondentsRestricted", true),
            Map.of(
                "respondentPlaces", List.of("SLACK"), "respondents", RESPONDENTS, "respondentsRestricted", true),
            clusterElementDefinitionService, context);

        Map<String, ?> channelInputParameters = captureSlackInputParameters(clusterElementDefinitionService);

        assertThat(channelInputParameters.containsKey("respondents")).isFalse();
        assertThat(channelInputParameters.containsKey("respondentPlaces")).isFalse();
        assertThat(channelInputParameters.containsKey("respondentsRestricted")).isFalse();

        Map<String, ?> continueParameters = captureContinueParameters(context);

        assertThat(continueParameters.containsKey(MetadataConstants.RESPONDENTS)).isFalse();
        assertThat(continueParameters.containsKey(MetadataConstants.RESPONDENT_CONNECTION_IDS)).isFalse();
    }

    @Test
    void testEmptyListFailsBeforeAsking() {
        assertFailsBeforeAsking(List.of(), "Who Can Answer lists nobody, so nobody could answer.");
    }

    @Test
    void testNullListFailsBeforeAsking() {
        assertFailsBeforeAsking(null, "Who Can Answer lists nobody, so nobody could answer.");
    }

    @Test
    void testUnreachableListFailsBeforeAsking() {
        assertFailsBeforeAsking(
            List.of(Map.of("place", "TELEGRAM", "id", "42")),
            "Nobody on the Who Can Answer list can answer through the chosen channels. Add a channel for one " +
                "of them, or a ByteChef account, which can answer on the page.");
    }

    @Test
    void testMalformedListFailsBeforeAsking() {
        assertFailsBeforeAsking(
            List.of(Map.of("place", "SIGNAL", "id", "42")),
            "Who Can Answer has an entry without a known place or without an ID. Choose a place and enter the " +
                "person's ID.");
    }

    @Test
    void testALinkThatNobodyOnTheListCanAnswerFailsTheStep() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();

        refuseALinkWithoutAByteChefAccount(clusterElementDefinitionService);

        Map<String, Object> slackRespondents = Map.of(
            "respondents", List.of(Map.of("place", "SLACK", "id", "U1")));

        assertThatThrownBy(
            () -> performWithSlack(slackRespondents, Map.of(), clusterElementDefinitionService, context))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(LINK_ONLY_MESSAGE);

        verify(context, never()).suspend(any(Suspend.class));

        performWithSlack(
            Map.of("respondents", RESPONDENTS), Map.of(), clusterElementDefinitionService, context);

        verify(context).suspend(any(Suspend.class));
    }

    @Test
    void testOnlyAChannelNobodyOnTheListAnswersThroughDeliveringFailsTheStep() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();
        RuntimeException slackException = new RuntimeException("channel_not_found");

        when(clusterElementDefinitionService.executeApprovalChannel(
            eq("slack"), anyInt(), anyString(), any(), anyString(), any(), any()))
                .thenThrow(slackException);

        List<Map<String, Object>> approvalChannels = List.of(
            Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/slack"),
            Map.of("name", "email_1", "parameters", Map.of(), "type", "email/v1/email"));

        assertThatThrownBy(
            () -> perform(
                Map.of("respondents", List.of(Map.of("place", "SLACK", "id", "U1"))), approvalChannels,
                clusterElementDefinitionService, context))
                    .isInstanceOf(IllegalStateException.class)
                    .hasNoCause()
                    .hasSuppressedException(slackException)
                    .hasMessage(
                        "The request was sent, but nobody on the Who Can Answer list can answer through the " +
                            "channels that delivered it. slack/slack: channel_not_found");

        verify(context, never()).suspend(any(Suspend.class));

        perform(
            Map.of(
                "respondents",
                List.of(
                    Map.of("place", "SLACK", "id", "U1"), Map.of("place", "BYTECHEF", "id", "ana@example.com"))),
            approvalChannels, clusterElementDefinitionService, context);

        verify(context).suspend(any(Suspend.class));
    }

    private static void assertFailsBeforeAsking(@Nullable List<Map<String, String>> respondents, String message) {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ActionContextAware context = createContext();
        Map<String, Object> inputParameters = new HashMap<>();

        inputParameters.put("respondents", respondents);

        assertThatThrownBy(
            () -> performWithSlack(inputParameters, Map.of(), clusterElementDefinitionService, context))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);

        verifyNoInteractions(clusterElementDefinitionService);
        verify(context, never()).getApprovalLinks(any());
        verify(context, never()).suspend(any(Suspend.class));
    }

    private static Map<String, ?> captureContinueParameters(ActionContextAware context) {
        ArgumentCaptor<Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(context).suspend(suspendArgumentCaptor.capture());

        Suspend suspend = suspendArgumentCaptor.getValue();

        return suspend.continueParameters();
    }

    private static Map<String, ?> captureSlackInputParameters(
        ClusterElementDefinitionService clusterElementDefinitionService) {

        return captureInputParameters(clusterElementDefinitionService, "slack");
    }

    private static Map<String, ?> captureInputParameters(
        ClusterElementDefinitionService clusterElementDefinitionService, String componentName) {

        ArgumentCaptor<Map<String, ?>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq(componentName), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(),
            any(),
            any());

        return channelInputParametersArgumentCaptor.getValue();
    }

    private static void
        refuseALinkWithoutAByteChefAccount(ClusterElementDefinitionService clusterElementDefinitionService) {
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

    private static ActionContextAware createContext() {
        ActionContextAware context = mock(ActionContextAware.class);

        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        return context;
    }

    private static void performWithSlack(
        Map<String, Object> inputParameterMap, Map<String, Object> channelParameterMap,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware context)
        throws Exception {

        perform(
            inputParameterMap,
            List.of(Map.of("name", "slack_1", "parameters", channelParameterMap, "type", "slack/v1/slack")),
            clusterElementDefinitionService, context);
    }

    private static void perform(
        Map<String, Object> inputParameterMap, List<Map<String, Object>> approvalChannels,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware context)
        throws Exception {

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        Parameters extensions = ParametersFactory.create(
            Map.of("clusterElements", Map.of("approvalChannels", approvalChannels)));

        performFunction.apply(
            ParametersFactory.create(inputParameterMap),
            Map.of("slack_1", new ComponentConnection("slack", 1, 10L, Map.of(), null)), extensions, context);
    }

    private static Map<String, ?> deliverWithRequestKind(
        Map<String, Object> inputParameterMap, Map<String, Object> channelParameterMap) throws Exception {

        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of(
                            "name", "telegram_1", "parameters", channelParameterMap, "type",
                            "telegram/v1/approvalChannel")))));

        performFunction.apply(ParametersFactory.create(inputParameterMap), Map.of(), extensions, context);

        ArgumentCaptor<Map<String, ?>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("telegram"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(), any(),
            any());

        return channelInputParametersArgumentCaptor.getValue();
    }

    private static Map<String, ?> deliverToTelegram(ApprovalLinks approvalLinks) throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(false);
        when(context.getApprovalLinks(any())).thenReturn(approvalLinks);

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of(
                            "name", "telegram_1", "parameters", Map.of("chat_id", "7", "shortResumeId", "spoofed"),
                            "type", "telegram/v1/approvalChannel")))));

        performFunction.apply(ParametersFactory.create(Map.of()), Map.of(), extensions, context);

        ArgumentCaptor<Map<String, ?>> channelInputParametersArgumentCaptor = ArgumentCaptor.captor();

        verify(clusterElementDefinitionService).executeApprovalChannel(
            eq("telegram"), anyInt(), anyString(), channelInputParametersArgumentCaptor.capture(), anyString(), any(),
            any());

        return channelInputParametersArgumentCaptor.getValue();
    }

    @Test
    void testPerformWithoutLinksNamesThePublicUrl() {
        assertThatThrownBy(() -> deliverToTelegram(null))
            .hasMessage(
                "Cannot generate approval form URL. Ensure the server's public URL is configured and the workflow is " +
                    "running in a proper execution context.");
    }

    @Test
    void testPerformWithoutRunControlNamesOnlyThatReason() {
        ActionContextAware context = mock(ActionContextAware.class);
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        doThrow(new IllegalStateException("No control over the run")).when(context)
            .checkRunControl();

        assertThatThrownBy(() -> performWithSlack(Map.of(), Map.of(), clusterElementDefinitionService, context))
            .hasMessage("No control over the run");

        verifyNoInteractions(clusterElementDefinitionService);
    }

    @Test
    void testPerformUsesConfiguredExpiry() throws Exception {
        ActionContextAware context = createContext();

        performWithSlack(Map.of("expiresIn", 4, "expiresInUnit", "HOURS"), Map.of(),
            mock(ClusterElementDefinitionService.class), context);

        ArgumentCaptor<ActionContext.Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(
            ActionContext.Suspend.class);

        verify(context).suspend(suspendArgumentCaptor.capture());

        ActionContext.Suspend suspend = suspendArgumentCaptor.getValue();

        Instant expiresAt = suspend.expiresAt();

        assertTrue(expiresAt.isAfter(Instant.now()
            .plus(3, ChronoUnit.HOURS)));
        assertTrue(expiresAt.isBefore(Instant.now()
            .plus(5, ChronoUnit.HOURS)));
    }

    @Test
    void testPerformDefaultsExpiryToSixtyDays() throws Exception {
        ActionContextAware context = createContext();

        performWithSlack(Map.of(), Map.of(), mock(ClusterElementDefinitionService.class), context);

        ArgumentCaptor<ActionContext.Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(
            ActionContext.Suspend.class);

        verify(context).suspend(suspendArgumentCaptor.capture());

        ActionContext.Suspend suspend = suspendArgumentCaptor.getValue();

        Instant expiresAt = suspend.expiresAt();

        assertTrue(expiresAt.isAfter(Instant.now()
            .plus(59, ChronoUnit.DAYS)));
        assertTrue(expiresAt.isBefore(Instant.now()
            .plus(61, ChronoUnit.DAYS)));
    }

    @Test
    void testPerformInEditorEnvironmentWithoutJobIdSuspendsWithoutEmitting() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(true);
        when(context.getJobId()).thenReturn(null);
        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Parameters inputParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(Map.of());

        Object result = performFunction.apply(inputParameters, Map.of(), extensions, context);

        assertNull(result);

        verify(context).suspend(any(ActionContext.Suspend.class));

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), anyString(), any(), any());
    }

    @Test
    void testPausableRunSuspendsWithoutLinksOrChannels() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getTitle()).thenReturn("Slack");
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "approvalChannel"))
            .thenReturn(clusterElementDefinition);

        ActionContextAware context = createEditorContext(true);

        List<Map<String, Object>> inputs = List.of(Map.of("fieldName", "reason", "fieldType", 6));

        Suspend suspend = performInEditor(
            clusterElementDefinitionService, context,
            Map.of("formTitle", "Refund order 42", "formDescription", "Over the limit", "inputs", inputs));

        Map<String, ?> continueParameters = suspend.continueParameters();

        assertThat(continueParameters)
            .containsOnlyKeys(MetadataConstants.APPROVAL_RAISED_AT, MetadataConstants.TEST_RUN_INTERACTION)
            .doesNotContainKeys("formUrl", MetadataConstants.APPROVAL_RESUME);

        Instant expiresAt = suspend.expiresAt();

        assertThat(continueParameters.get(MetadataConstants.TEST_RUN_INTERACTION)).isEqualTo(
            Map.of(
                "type", "approval_request", "formTitle", "Refund order 42", "formDescription", "Over the limit",
                "expiresAt", expiresAt.toString(), "inputs", inputs, "channels",
                List.of(
                    Map.of("clusterElementName", "approvalChannel", "componentName", "slack", "label", "Slack"))));

        verify(context, never()).getApprovalLinks(any());
        verifyNoChannelExecuted(clusterElementDefinitionService);
    }

    @Test
    void testApproveWithRequiredInputsAndNoneSubmittedContinues() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        Map<String, Object> inputParameterMap = Map.of(
            "inputs", List.of(Map.of("fieldName", "amount", "fieldType", 9, "required", true)));

        Suspend suspend = performInEditor(
            clusterElementDefinitionService, createEditorContext(true), inputParameterMap);

        ResumePerformFunction resumePerformFunction =
            (ResumePerformFunction) RequestApprovalApprovalAction.of(clusterElementDefinitionService)
                .getResumePerform()
                .orElseThrow();

        Map<String, ?> continueParameters = JsonUtils.readMap(JsonUtils.write(suspend.continueParameters()));

        assertThat(continueParameters).containsKey(MetadataConstants.TEST_RUN_INTERACTION);

        ResumeResponse resumeResponse = resumePerformFunction.apply(
            ParametersFactory.create(inputParameterMap), ParametersFactory.create(Map.of()),
            ParametersFactory.create(continueParameters),
            ParametersFactory.create(Map.of("approved", true, "comment", "go ahead")), mock(ActionContext.class));

        assertThat(resumeResponse)
            .containsEntry("approved", true)
            .containsEntry("comment", "go ahead")
            .containsEntry("amount", null);
    }

    @Test
    void testNonPausableEditorRunKeepsTodaysBehaviour() throws Exception {
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);

        ActionContextAware context = createEditorContext(false);

        when(context.getApprovalLinks(any())).thenReturn(APPROVAL_LINKS);

        Suspend suspend = performInEditor(clusterElementDefinitionService, context, Map.of("formTitle", "Refund"));

        assertThat(suspend.continueParameters())
            .containsOnlyKeys("formUrl", MetadataConstants.APPROVAL_RAISED_AT, MetadataConstants.APPROVAL_RESUME);

        verifyNoChannelExecuted(clusterElementDefinitionService);
    }

    private static ActionContextAware createEditorContext(boolean pausableTestRun) {
        ActionContextAware context = mock(ActionContextAware.class);

        when(context.isEditorEnvironment()).thenReturn(true);
        when(context.isPausableTestRun()).thenReturn(pausableTestRun);

        return context;
    }

    private static Suspend performInEditor(
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware context,
        Map<String, Object> inputParameterMap) throws Exception {

        ModifiableActionDefinition actionDefinition = RequestApprovalApprovalAction.of(clusterElementDefinitionService);

        MultipleConnectionsPerformFunction performFunction = (MultipleConnectionsPerformFunction) actionDefinition
            .getPerform()
            .orElseThrow();

        Parameters extensions = ParametersFactory.create(
            Map.of(
                "clusterElements",
                Map.of(
                    "approvalChannels",
                    List.of(
                        Map.of("name", "slack_1", "parameters", Map.of(), "type", "slack/v1/approvalChannel")))));

        assertNull(performFunction.apply(ParametersFactory.create(inputParameterMap), Map.of(), extensions, context));

        ArgumentCaptor<Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(context).suspend(suspendArgumentCaptor.capture());

        return suspendArgumentCaptor.getValue();
    }

    private static void verifyNoChannelExecuted(ClusterElementDefinitionService clusterElementDefinitionService)
        throws Exception {

        verify(clusterElementDefinitionService, never()).executeApprovalChannel(
            anyString(), anyInt(), anyString(), any(), any(), any(), any());
    }
}
