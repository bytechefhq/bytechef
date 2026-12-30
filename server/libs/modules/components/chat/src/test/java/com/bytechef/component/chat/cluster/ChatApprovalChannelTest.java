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

package com.bytechef.component.chat.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.component.definition.Parameters;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ChatApprovalChannelTest {

    private static final List<String> EMAILS = List.of("bob@example.com", "carol@example.com");
    private static final String FORM_URL = "https://example.com/resume/abc123";
    private static final String RESUME_URL = "https://example.com/job/resume/abc123";
    private static final Map<String, String> RESUME_PARAMETERS = Map.of("resumeId", "abc123", "resumeUrl", RESUME_URL);
    private static final Map<String, Object> STARTED_BY_ANA = Map.of(MetadataConstants.STARTED_BY, "ana");

    private final ApprovalTaskFacade approvalTaskFacade = mock(ApprovalTaskFacade.class);
    private final JobService jobService = mock(JobService.class);
    private final MessageBroker messageBroker = mock(MessageBroker.class);

    private void givenJob(long jobId, Map<String, ?> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);

        when(jobService.getJob(jobId)).thenReturn(job);
    }

    @Test
    void testPerformPublishesApprovalRequestEventOnJobStream() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        givenJob(17L, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

        Parameters inputParameters = ParametersFactory.create(
            Map.of(
                "formTitle", "Expense approval",
                "formDescription", "Approve the expense report.",
                "inputs", List.of(Map.of("fieldName", "amount", "fieldType", 8)),
                "resumeId", "abc123",
                "resumeUrl", RESUME_URL));

        ChatApprovalChannel.perform(
            inputParameters, FORM_URL, context, approvalTaskFacade, jobService, messageBroker);

        ArgumentCaptor<SseStreamEvent> eventCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker).send(eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), eventCaptor.capture());

        SseStreamEvent sseStreamEvent = eventCaptor.getValue();

        assertThat(sseStreamEvent.getJobId()).isEqualTo(17L);
        assertThat(sseStreamEvent.getEventType()).isEqualTo(SseStreamEvent.EVENT_TYPE_DATA);
        assertThat(sseStreamEvent.getMetadata(TenantContext.CURRENT_TENANT_ID)).isNotNull();

        @SuppressWarnings("unchecked")
        Map<String, Object> eventData = (Map<String, Object>) sseStreamEvent.getPayload();

        assertThat(eventData)
            .containsEntry("__eventType", "approval_request")
            .containsEntry("resumeId", "abc123")
            .containsEntry("resumeUrl", RESUME_URL)
            .containsEntry("formUrl", FORM_URL)
            .containsEntry("formTitle", "Expense approval")
            .containsEntry("formDescription", "Approve the expense report.")
            .containsKey("inputs")
            .doesNotContainKey("respondentsAsked");

        verifyNoInteractions(approvalTaskFacade);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testTheCardOfACalledWorkflowGoesToTheChatThatStartedTheRun(boolean streamedExecution) {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        givenJob(
            17L,
            Map.of(MetadataConstants.STREAMED_EXECUTION, streamedExecution, MetadataConstants.STREAM_JOB_ID, 3));

        ChatApprovalChannel.perform(
            ParametersFactory.create(RESUME_PARAMETERS), FORM_URL, context, approvalTaskFacade, jobService,
            messageBroker);

        ArgumentCaptor<SseStreamEvent> eventCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker).send(eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), eventCaptor.capture());

        SseStreamEvent sseStreamEvent = eventCaptor.getValue();

        assertThat(sseStreamEvent.getJobId()).isEqualTo(3L);
        assertThat(sseStreamEvent.getPayload()).asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsEntry("resumeId", "abc123")
            .containsEntry("resumeUrl", RESUME_URL);
    }

    @Test
    void testPerformOmitsAbsentFormMetadataAndDefaultsInputs() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        givenJob(17L, Map.of(MetadataConstants.STREAMED_EXECUTION, true));

        ChatApprovalChannel.perform(
            ParametersFactory.create(RESUME_PARAMETERS), FORM_URL, context, approvalTaskFacade, jobService,
            messageBroker);

        ArgumentCaptor<SseStreamEvent> eventCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker).send(eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), eventCaptor.capture());

        @SuppressWarnings("unchecked")
        Map<String, Object> eventData = (Map<String, Object>) eventCaptor.getValue()
            .getPayload();

        assertThat(eventData)
            .doesNotContainKey("formTitle")
            .doesNotContainKey("formDescription")
            .containsEntry("inputs", List.of());

        verifyNoInteractions(approvalTaskFacade);
    }

    @Test
    void testPerformWithoutJobIdFailsLoudly() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(null);

        assertThatThrownBy(
            () -> ChatApprovalChannel.perform(
                ParametersFactory.create(Map.of()), FORM_URL, context, approvalTaskFacade, jobService, messageBroker))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("chat origin");

        verifyNoInteractions(approvalTaskFacade, messageBroker);
    }

    @Test
    void testPerformFailsForRunNotStartedFromChat() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        givenJob(17L, Map.of());

        assertThatThrownBy(
            () -> ChatApprovalChannel.perform(
                ParametersFactory.create(RESUME_PARAMETERS), FORM_URL, context, approvalTaskFacade, jobService,
                messageBroker))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("chat origin");

        verifyNoInteractions(approvalTaskFacade, messageBroker);
    }

    @Test
    void testQuestionInAScheduledRunIsNotDelivered() {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        givenJob(17L, Map.of());

        Parameters inputParameters = ParametersFactory.create(
            Map.of(
                "formTitle", "The AI agent has a question",
                "inputs", List.of(Map.of("fieldName", "question1", "fieldType", 1)),
                "requestKind", "QUESTION",
                "resumeId", "abc123",
                "resumeUrl", RESUME_URL));

        assertThatThrownBy(
            () -> ChatApprovalChannel.perform(
                inputParameters, FORM_URL, context, approvalTaskFacade, jobService, messageBroker))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("chat origin");

        verifyNoInteractions(approvalTaskFacade, messageBroker);
    }

    @Test
    void testTheOthersAreAskedBeforeTheCardIsSent() {
        givenRespondentApprovalTasks(RespondentApprovalTasks.CREATED);

        Map<String, Object> eventData = deliver(STARTED_BY_ANA, listParameters(Map.of()));

        assertThat(eventData).containsEntry("respondentsAsked", true);

        ArgumentCaptor<ApprovalTask> approvalTaskArgumentCaptor = ArgumentCaptor.forClass(ApprovalTask.class);

        InOrder inOrder = inOrder(approvalTaskFacade, messageBroker);

        inOrder.verify(approvalTaskFacade)
            .createRespondentApprovalTasks(approvalTaskArgumentCaptor.capture(), eq(EMAILS), eq(true));
        inOrder.verify(messageBroker)
            .send(eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), any(SseStreamEvent.class));

        ApprovalTask approvalTask = approvalTaskArgumentCaptor.getValue();

        assertThat(approvalTask.getName()).isEqualTo("Expense approval");
        assertThat(approvalTask.getDescription()).isEqualTo("Approve the expense report.");
        assertThat(approvalTask.getDueDate()).isEqualTo(Instant.parse("2099-01-01T00:00:00Z"));
        assertThat(approvalTask.getJobResumeId()).isEqualTo("abc123");
        assertThat(approvalTask.getPriority()).isEqualTo(ApprovalTask.Priority.MEDIUM);
        assertThat(approvalTask.getStatus()).isEqualTo(ApprovalTask.Status.OPEN);
        assertThat(approvalTask.getAssigneeId()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = RespondentApprovalTasks.class, names = {
        "NO_ACCOUNT", "NOT_SUPPORTED"
    })
    void testTheCardSaysThatNobodyCouldBeAsked(RespondentApprovalTasks respondentApprovalTasks) {
        givenRespondentApprovalTasks(respondentApprovalTasks);

        Map<String, Object> eventData = deliver(STARTED_BY_ANA, listParameters(Map.of()));

        assertThat(eventData).containsEntry("respondentsAsked", false);
        assertThat(eventData.containsKey("formUrl"))
            .isEqualTo(respondentApprovalTasks == RespondentApprovalTasks.NOT_SUPPORTED);
    }

    @Test
    void testTheCardOfAListedPersonStaysAsItIs() {
        givenRespondentApprovalTasks(RespondentApprovalTasks.NOT_NEEDED);

        assertThat(deliver(STARTED_BY_ANA, listParameters(Map.of()))).doesNotContainKey("respondentsAsked");
    }

    @ParameterizedTest
    @EnumSource(value = RespondentApprovalTasks.class, names = {
        "CREATED", "NO_ACCOUNT", "NOT_SUPPORTED"
    })
    void testTheCardOfAnUnknownPersonStaysAsItIs(RespondentApprovalTasks respondentApprovalTasks) {
        givenRespondentApprovalTasks(respondentApprovalTasks);

        assertThat(deliver(Map.of(), listParameters(Map.of()))).doesNotContainKey("respondentsAsked");
        assertThat(
            deliver(
                Map.of(MetadataConstants.RESTARTED_BY, "bob", MetadataConstants.STARTED_BY, "ana"),
                listParameters(Map.of()))).doesNotContainKey("respondentsAsked");

        verify(approvalTaskFacade, times(2)).createRespondentApprovalTasks(any(), eq(EMAILS), eq(true));
    }

    @Test
    void testAFailedTaskFailsTheChannelWhenThePersonIsNotListed() {
        givenFailingApprovalTasks();

        assertThatThrownBy(() -> deliver(STARTED_BY_ANA, listParameters(Map.of())))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("down");

        verifyNoInteractions(messageBroker);
    }

    @Test
    void testAFailedTaskStillSendsTheCardToAListedPersonWhoseLoginIsNotTheEmail() {
        givenFailingApprovalTasks();

        when(approvalTaskFacade.fetchRespondentApprovalTasks("abc123", EMAILS))
            .thenReturn(RespondentApprovalTasks.NOT_NEEDED);

        assertThat(deliver(STARTED_BY_ANA, listParameters(Map.of())))
            .containsEntry("resumeId", "abc123")
            .doesNotContainKey("respondentsAsked");
    }

    @Test
    void testAFailedTaskFailsTheChannelWhenThePersonCannotBeLookedUp() {
        givenFailingApprovalTasks();

        when(approvalTaskFacade.fetchRespondentApprovalTasks("abc123", EMAILS))
            .thenThrow(new IllegalStateException("still down"));

        assertThatThrownBy(() -> deliver(STARTED_BY_ANA, listParameters(Map.of())))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("down");

        verifyNoInteractions(messageBroker);
    }

    @Test
    void testAFailedTaskStillSendsTheCardToAListedOrUnknownPerson() {
        givenFailingApprovalTasks();

        List<Map<String, Object>> metadataOfPeople = List.of(
            Map.of(MetadataConstants.STARTED_BY, "Bob@example.com"), Map.of(),
            Map.of(MetadataConstants.RESTARTED_BY, "bob", MetadataConstants.STARTED_BY, "ana"));

        for (Map<String, Object> metadata : metadataOfPeople) {
            assertThat(deliver(metadata, listParameters(Map.of())))
                .containsEntry("resumeId", "abc123")
                .doesNotContainKey("respondentsAsked");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "FORM", "QUESTION"
    })
    void testAQuestionOrAFormCreatesNoTask(String requestKind) {
        for (List<String> emails : List.of(EMAILS, List.<String>of())) {
            assertThat(
                deliver(
                    STARTED_BY_ANA, listParameters(Map.of("requestKind", requestKind, "respondentEmails", emails))))
                        .doesNotContainKey("respondentsAsked");
        }

        verifyNoInteractions(approvalTaskFacade);
    }

    @Test
    void testAListWithoutAByteChefAccountCreatesNoTask() {
        Map<String, Object> inputParameters = listParameters(
            Map.of("respondentEmails", List.of(), "respondentPlaces", List.of("SLACK")));

        assertThat(deliver(STARTED_BY_ANA, inputParameters)).containsEntry("respondentsAsked", false)
            .doesNotContainKey("formUrl");
        assertThat(deliver(Map.of(), inputParameters)).containsKey("formUrl")
            .doesNotContainKey("respondentsAsked");

        verifyNoInteractions(approvalTaskFacade);
    }

    @Test
    void testARequestWithoutAListCreatesNoTask() {
        assertThat(deliver(STARTED_BY_ANA, listParameters(Map.of("respondentsRestricted", false))))
            .doesNotContainKey("respondentsAsked");

        verifyNoInteractions(approvalTaskFacade);
    }

    @Test
    void testTheCardCarriesNoEmail() {
        givenRespondentApprovalTasks(RespondentApprovalTasks.CREATED);

        Map<String, Object> eventData = deliver(STARTED_BY_ANA, listParameters(Map.of()));

        assertThat(eventData).doesNotContainKey("respondentEmails");
        assertThat(eventData.toString()).doesNotContain("@example.com");
    }

    private Map<String, Object> deliver(Map<String, Object> metadata, Map<String, Object> inputParameters) {
        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.getJobId()).thenReturn(17L);

        Map<String, Object> jobMetadata = new HashMap<>(metadata);

        jobMetadata.put(MetadataConstants.STREAMED_EXECUTION, true);

        givenJob(17L, jobMetadata);

        ChatApprovalChannel.perform(
            ParametersFactory.create(inputParameters), FORM_URL, context, approvalTaskFacade, jobService,
            messageBroker);

        ArgumentCaptor<SseStreamEvent> eventCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker, atLeastOnce()).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS), eventCaptor.capture());

        SseStreamEvent sseStreamEvent = eventCaptor.getValue();

        @SuppressWarnings("unchecked")
        Map<String, Object> eventData = (Map<String, Object>) sseStreamEvent.getPayload();

        return eventData;
    }

    private void givenFailingApprovalTasks() {
        when(approvalTaskFacade.createRespondentApprovalTasks(any(), anyList(), anyBoolean()))
            .thenThrow(new IllegalStateException("down"));
    }

    private void givenRespondentApprovalTasks(RespondentApprovalTasks respondentApprovalTasks) {
        when(approvalTaskFacade.createRespondentApprovalTasks(any(), anyList(), anyBoolean()))
            .thenReturn(respondentApprovalTasks);
    }

    private static Map<String, Object> listParameters(Map<String, Object> parameters) {
        Map<String, Object> listParameters = new HashMap<>(RESUME_PARAMETERS);

        listParameters.put("expiresAt", "2099-01-01T00:00:00Z");
        listParameters.put("formDescription", "Approve the expense report.");
        listParameters.put("formTitle", "Expense approval");
        listParameters.put("respondentEmails", EMAILS);
        listParameters.put("respondentPlaces", List.of("BYTECHEF"));
        listParameters.put("respondentsRestricted", true);
        listParameters.putAll(parameters);

        return listParameters;
    }
}
