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

package com.bytechef.platform.coordinator.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.tenant.TenantContext;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class SseStreamApplicationEventListenerTest {

    private static final long JOB_ID = 7L;
    private static final long STREAM_JOB_ID = 3L;

    private final JobService jobService = mock(JobService.class);
    private final MessageBroker messageBroker = mock(MessageBroker.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskFileStorage taskFileStorage = mock(TaskFileStorage.class);
    private final SseStreamApplicationEventListener sseStreamApplicationEventListener =
        new SseStreamApplicationEventListener(jobService, messageBroker, taskExecutionService, taskFileStorage);

    @Test
    void testFailedJobStatusEventCarriesTheFailedTaskErrorMessage() {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .build();

        taskExecution.setStatus(TaskExecution.Status.FAILED);
        taskExecution.setError(new ExecutionError("Model call failed", List.of()));

        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(List.of(taskExecution));

        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.FAILED));

        SseStreamEvent sseStreamEvent = captureSentEvent();

        assertThat(sseStreamEvent.getPayload()).isEqualTo("FAILED");
        assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_ERROR_MESSAGE)).isEqualTo("Model call failed");
    }

    @Test
    void testFailedJobStatusEventIsSentWhenTheTaskLookupFails() {
        when(taskExecutionService.getJobTaskExecutions(anyLong())).thenThrow(new IllegalStateException("DB down"));

        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.FAILED));

        SseStreamEvent sseStreamEvent = captureSentEvent();

        assertThat(sseStreamEvent.getPayload()).isEqualTo("FAILED");
        assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_ERROR_MESSAGE)).isNull();
    }

    @Test
    void testCompletedJobWithoutAWebhookResponseSendsOnlyTheStatusEvent() {
        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        assertThat(captureSentEvent().getPayload()).isEqualTo("COMPLETED");
    }

    @Test
    void testCompletedJobSendsTheLastWebhookResponseAsAResultEventBeforeTheStatusEvent() {
        FileEntry earlierOutput = new FileEntry("earlier.json", "memory://earlier");
        FileEntry laterOutput = new FileEntry("later.json", "memory://later");

        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(
            List.of(
                webhookResponseTaskExecution(laterOutput, Instant.parse("2026-10-17T10:00:02Z")),
                webhookResponseTaskExecution(earlierOutput, Instant.parse("2026-10-17T10:00:01Z"))));
        when(taskFileStorage.readTaskExecutionOutput(earlierOutput)).thenReturn(
            Map.of("body", Map.of("message", "earlier reply")));
        when(taskFileStorage.readTaskExecutionOutput(laterOutput)).thenReturn(
            Map.of("body", Map.of("message", "final reply")));

        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        List<SseStreamEvent> sseStreamEvents = captureSentEvents(2);

        assertThat(sseStreamEvents.getFirst()
            .getEventType()).isEqualTo(SseStreamEvent.EVENT_TYPE_DATA);
        assertThat(sseStreamEvents.getFirst()
            .getPayload()).isEqualTo(Map.of("event", "result", "result", Map.of("message", "final reply")));
        assertThat(sseStreamEvents.getLast()
            .getPayload()).isEqualTo("COMPLETED");
    }

    @Test
    void testCompletedJobSendsARawTextWebhookResponseAsTheResultMessage() {
        FileEntry output = new FileEntry("reply.json", "memory://reply");

        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(
            List.of(webhookResponseTaskExecution(output, Instant.parse("2026-10-17T10:00:01Z"))));
        when(taskFileStorage.readTaskExecutionOutput(output)).thenReturn(Map.of("body", "plain reply"));

        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        assertThat(captureSentEvents(2).getFirst()
            .getPayload()).isEqualTo(Map.of("event", "result", "result", Map.of("message", "plain reply")));
    }

    @Test
    void testCompletedJobStatusEventIsSentWhenTheWebhookResponseLookupFails() {
        when(taskExecutionService.getJobTaskExecutions(anyLong())).thenThrow(new IllegalStateException("DB down"));

        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        assertThat(captureSentEvent().getPayload()).isEqualTo("COMPLETED");
    }

    @Test
    void testWaitingJobStatusEventDoesNotLookUpTheWebhookResponse() {
        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        verify(taskExecutionService, never()).getJobTaskExecutions(anyLong());
    }

    @Test
    void testWaitingJobStatusEventOfASuspendedJobIsMarkedSuspended() {
        sseStreamApplicationEventListener.onApplicationEvent(
            JobStatusApplicationEvent.suspended(JOB_ID));

        SseStreamEvent sseStreamEvent = captureSentEvent();

        assertThat(sseStreamEvent.getPayload()).isEqualTo("WAITING");
        assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_SUSPENDED)).isEqualTo(true);
    }

    @Test
    void testWaitingJobStatusEventOfAJobWaitingOnASubflowIsMarkedAwaitingSubflow() {
        Job job = new Job();

        job.setStatus(Job.Status.WAITING);
        job.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.SUBFLOW_RESUME, true));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        SseStreamEvent sseStreamEvent = captureSentEvent();

        assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_SUSPENDED)).isEqualTo(true);
        assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW)).isEqualTo(true);
    }

    @Test
    void testWaitingJobStatusEventOfASuspendedJobNotWaitingOnASubflowIsNotMarkedAwaitingSubflow() {
        Job job = new Job();

        job.setStatus(Job.Status.WAITING);
        job.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, "resume-1"));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        assertThat(captureSentEvent().getMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        MetadataConstants.APPROVAL_RESUME, MetadataConstants.QUESTION_RESUME
    })
    void testACalledWorkflowThatWaitsForAPersonPausesTheStreamedRunFirst(String resumeKey) {
        givenWaitingCalledWorkflow(resumeKey);

        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        List<SseStreamEvent> sseStreamEvents = captureSentEvents(2);

        assertThat(sseStreamEvents).extracting(SseStreamEvent::getJobId)
            .containsExactly(STREAM_JOB_ID, JOB_ID);
        assertThat(sseStreamEvents).allSatisfy(sseStreamEvent -> {
            assertThat(sseStreamEvent.getPayload()).isEqualTo("WAITING");
            assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_SUSPENDED)).isEqualTo(true);
            assertThat(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW)).isNull();
            assertThat(sseStreamEvent.getMetadata(TenantContext.CURRENT_TENANT_ID)).isNotNull();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        MetadataConstants.STREAMING_RESUME, MetadataConstants.SUBFLOW_RESUME
    })
    void testACalledWorkflowThatWaitsForSomethingElseLeavesTheStreamedRunOpen(String resumeKey) {
        givenWaitingCalledWorkflow(resumeKey);

        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        assertThat(captureSentEvent().getJobId()).isEqualTo(JOB_ID);
    }

    @Test
    void testOneAwaitingSubflowEventPerBatch() {
        long shortChildJobId = 8L;
        long longChildJobId = 9L;

        Job agentJob = new Job();

        agentJob.setStatus(Job.Status.WAITING);
        agentJob.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, "agent-resume-1", MetadataConstants.SUBFLOW_RESUME, true));

        SubflowBatch.pending("agent-resume-1", List.of("request-short", "request-long"))
            .withChildJobId("request-short", shortChildJobId)
            .withChildJobId("request-long", longChildJobId)
            .writeTo(agentJob);

        Job longChildJob = new Job();

        longChildJob.setStatus(Job.Status.WAITING);
        longChildJob.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, "child-resume-1"));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(agentJob));
        when(jobService.fetchJob(longChildJobId)).thenReturn(Optional.of(longChildJob));

        // The agent suspends once for its batch of two sub-workflows; one child completes at once and the other
        // suspends on its own step.

        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));
        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(shortChildJobId, Job.Status.COMPLETED));
        sseStreamApplicationEventListener.onApplicationEvent(JobStatusApplicationEvent.suspended(longChildJobId));

        List<SseStreamEvent> awaitingSubflowEvents = captureSentEvents(3).stream()
            .filter(sseStreamEvent -> Boolean.TRUE.equals(
                sseStreamEvent.getMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW)))
            .toList();

        assertThat(awaitingSubflowEvents).hasSize(1);
        assertThat(awaitingSubflowEvents.getFirst()
            .getJobId()).isEqualTo(JOB_ID);
        assertThat(awaitingSubflowEvents.getFirst()
            .getPayload()).isEqualTo("WAITING");
    }

    @Test
    void testStoppedJobStatusEventOfAJobStoppedWhileRunningIsNotMarkedSuspended() {
        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        assertThat(captureSentEvent().getMetadata(SseStreamEvent.METADATA_SUSPENDED)).isEqualTo(false);
    }

    @Test
    void testCompletedJobStatusEventIsNotMarkedSuspended() {
        sseStreamApplicationEventListener.onApplicationEvent(
            new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        assertThat(captureSentEvent().getMetadata(SseStreamEvent.METADATA_SUSPENDED)).isNull();
    }

    private void givenWaitingCalledWorkflow(String resumeKey) {
        Job job = new Job(JOB_ID);

        job.setStatus(Job.Status.WAITING);
        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, "resume-1", MetadataConstants.STREAM_JOB_ID, STREAM_JOB_ID,
                resumeKey, true));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }

    private List<SseStreamEvent> captureSentEvents(int count) {
        ArgumentCaptor<SseStreamEvent> sseStreamEventArgumentCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker, times(count)).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS),
            sseStreamEventArgumentCaptor.capture());

        return sseStreamEventArgumentCaptor.getAllValues();
    }

    private static TaskExecution webhookResponseTaskExecution(FileEntry output, Instant endDate) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(JOB_ID)
            .build();

        taskExecution.setEndDate(endDate);
        taskExecution.setMetadata(Map.of(MetadataConstants.WEBHOOK_RESPONSE, true));
        taskExecution.setOutput(output);

        return taskExecution;
    }

    private SseStreamEvent captureSentEvent() {
        ArgumentCaptor<SseStreamEvent> sseStreamEventArgumentCaptor = ArgumentCaptor.forClass(SseStreamEvent.class);

        verify(messageBroker).send(
            eq(SseStreamMessageRoute.SSE_STREAM_EVENTS),
            sseStreamEventArgumentCaptor.capture());

        return sseStreamEventArgumentCaptor.getValue();
    }
}
