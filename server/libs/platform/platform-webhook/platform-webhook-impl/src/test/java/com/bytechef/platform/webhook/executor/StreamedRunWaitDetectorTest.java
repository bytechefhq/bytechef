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

package com.bytechef.platform.webhook.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.webhook.executor.StreamedRunWaitDetector.WaitState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.LongStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class StreamedRunWaitDetectorTest {

    private static final long CALLED_JOB_ID = 2L;
    private static final long CALL_TASK_ID = 11L;
    private static final long OTHER_TASK_ID = 12L;
    private static final long PARALLEL_TASK_ID = 10L;
    private static final long ROOT_JOB_ID = 1L;

    private JobService jobService;
    private StreamedRunWaitDetector streamedRunWaitDetector;
    private TaskExecutionService taskExecutionService;

    @BeforeEach
    void beforeEach() {
        jobService = mock(JobService.class);
        taskExecutionService = mock(TaskExecutionService.class);

        when(jobService.getUnfinishedChildJobs(anyLong(), anyInt())).thenAnswer(invocation -> {
            List<Long> childJobIds = jobService.getChildJobIds(invocation.getArgument(0));
            int limit = invocation.getArgument(1);

            return childJobIds.stream()
                .map(jobService::fetchJob)
                .flatMap(Optional::stream)
                .filter(StreamedRunWaitDetectorTest::isUnfinished)
                .limit(limit)
                .toList();
        });

        streamedRunWaitDetector = new StreamedRunWaitDetector(jobService, taskExecutionService);

        addJob(ROOT_JOB_ID, null, Job.Status.STARTED, Map.of());
        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.WAITING, approval("called"));

        when(jobService.getChildJobIds(ROOT_JOB_ID)).thenReturn(List.of(CALLED_JOB_ID));

        addTasks(
            ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.STARTED),
            task(CALL_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED),
            task(OTHER_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.COMPLETED));
        addTasks(CALLED_JOB_ID, suspendedTask(20L, "called"));
    }

    @Test
    void testARunWhoseCalledWorkflowWaitsForAnApproval() {
        assertThat(isWaitingOnlyForPeople()).isTrue();
    }

    @Test
    void testARunWhoseCalledWorkflowWaitsForAnAnswer() {
        addJob(
            CALLED_JOB_ID, CALL_TASK_ID, Job.Status.WAITING,
            Map.of(MetadataConstants.QUESTION_RESUME, true, MetadataConstants.JOB_RESUME_ID, "called"));

        assertThat(isWaitingOnlyForPeople()).isTrue();
    }

    @Test
    void testARunWithAnotherBranchThatRuns() {
        addTasks(
            ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.STARTED),
            task(CALL_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED),
            task(OTHER_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.CREATED));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWhoseCalledWorkflowEndedButWhoseCallIsStillOpen() {
        addJob(3L, OTHER_TASK_ID, Job.Status.COMPLETED, Map.of());

        when(jobService.getChildJobIds(ROOT_JOB_ID)).thenReturn(List.of(CALLED_JOB_ID, 3L));

        addTasks(
            ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.STARTED),
            task(CALL_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED),
            task(OTHER_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWhoseResumedStepStillRuns() {
        addTasks(
            ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.STARTED),
            task(CALL_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED),
            suspendedTask(OTHER_TASK_ID, "answered"));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunThatIsBeingResumed() {
        addJob(ROOT_JOB_ID, null, Job.Status.STARTED, approval("root"));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWhoseRequestWasAnswered() {
        Map<String, Object> metadata = approval("called");

        metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, "called");

        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.WAITING, metadata);

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunThatAlsoWaitsForATimer() {
        addJob(
            ROOT_JOB_ID, null, Job.Status.WAITING, Map.of(MetadataConstants.JOB_RESUME_ID, "timer"));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunThatAlsoWaitsOnAWaitForApprovalStep() {
        addJob(
            ROOT_JOB_ID, null, Job.Status.WAITING,
            Map.of(MetadataConstants.JOB_RESUME_ID, "root", SuspendedJobs.WAIT_FOR_APPROVAL, true));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWithAnotherRequestQueuedBehindItsOwn() {
        Map<String, Object> metadata = approval("current");

        metadata.put(
            MetadataConstants.QUEUED_SUSPENDS, List.of(Map.of(MetadataConstants.JOB_RESUME_ID, "queued")));

        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.WAITING, metadata);
        addTasks(CALLED_JOB_ID, suspendedTask(20L, "current"), suspendedTask(21L, "queued"));

        assertThat(isWaitingOnlyForPeople()).isTrue();
    }

    @Test
    void testAnAgentThatWaitsForItsCalledWorkflow() {
        addAgentThatWaitsFor(CALLED_JOB_ID);

        assertThat(isWaitingOnlyForPeople()).isTrue();
    }

    @Test
    void testAnAgentWhoseCalledWorkflowEnded() {
        addJob(3L, null, Job.Status.COMPLETED, Map.of());
        addAgentThatWaitsFor(3L);

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunThatDoesNotWaitForAPerson() {
        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.STARTED, Map.of());

        assertThat(isWaitingOnlyForPeople()).isFalse();

        verify(taskExecutionService, never()).getJobTaskExecutions(anyLong());
    }

    @Test
    void testARunThatEnded() {
        addJob(ROOT_JOB_ID, null, Job.Status.STOPPED, Map.of());

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWithoutAnOpenTask() {
        addTasks(ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.COMPLETED));

        assertThat(isWaitingOnlyForPeople()).isFalse();
    }

    @Test
    void testARunWithManyFinishedCalls() {
        givenCallsBeforeTheWaitingOne(Job.Status.COMPLETED);

        assertThat(getWaitState()).isEqualTo(WaitState.ONLY_PEOPLE);
    }

    @Test
    void testARunWithTooManyOpenCallsIsCheckedAgain() {
        givenCallsBeforeTheWaitingOne(Job.Status.STARTED);

        assertThat(getWaitState()).isEqualTo(WaitState.ALSO_PEOPLE);
    }

    @Test
    void testAnOpenRequestIsReportedWhileAnotherBranchRuns() {
        addTasks(
            ROOT_JOB_ID, task(PARALLEL_TASK_ID, null, TaskExecution.Status.STARTED),
            task(CALL_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.STARTED),
            task(OTHER_TASK_ID, PARALLEL_TASK_ID, TaskExecution.Status.CREATED));

        assertThat(getWaitState()).isEqualTo(WaitState.ALSO_PEOPLE);
    }

    @Test
    void testAQueuedRequestIsReportedWhileTheAnsweredOneResumes() {
        Map<String, Object> metadata = approval("current");

        metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, "current");
        metadata.put(
            MetadataConstants.QUEUED_SUSPENDS, List.of(Map.of(MetadataConstants.JOB_RESUME_ID, "queued")));

        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.STARTED, metadata);

        assertThat(getWaitState()).isEqualTo(WaitState.ALSO_PEOPLE);
    }

    @Test
    void testNobodyIsAwaitedWhenTheOnlyRequestWasAnswered() {
        Map<String, Object> metadata = approval("called");

        metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, "called");

        addJob(CALLED_JOB_ID, CALL_TASK_ID, Job.Status.STARTED, metadata);

        assertThat(getWaitState()).isEqualTo(WaitState.NOBODY);
    }

    @Test
    void testNobodyIsAwaitedWhenTheResumedStepRuns() {
        addJob(
            CALLED_JOB_ID, CALL_TASK_ID, Job.Status.STARTED,
            Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.CONSUMED_JOB_RESUME_ID, "called"));

        assertThat(getWaitState()).isEqualTo(WaitState.NOBODY);
    }

    @Test
    void testNobodyIsAwaitedWhenTheRunEnded() {
        addJob(ROOT_JOB_ID, null, Job.Status.COMPLETED, Map.of());

        assertThat(getWaitState()).isEqualTo(WaitState.NOBODY);
    }

    private boolean isWaitingOnlyForPeople() {
        return getWaitState() == WaitState.ONLY_PEOPLE;
    }

    private WaitState getWaitState() {
        return streamedRunWaitDetector.getWaitState(ROOT_JOB_ID);
    }

    private void givenCallsBeforeTheWaitingOne(Job.Status status) {
        List<Long> jobIds = LongStream.rangeClosed(1000, 1500)
            .boxed()
            .toList();

        for (long jobId : jobIds) {
            addJob(jobId, CALL_TASK_ID, status, Map.of());
        }

        List<Long> calledJobIds = new ArrayList<>(jobIds);

        calledJobIds.add(CALLED_JOB_ID);

        when(jobService.getChildJobIds(ROOT_JOB_ID)).thenReturn(calledJobIds);
    }

    private void addAgentThatWaitsFor(long calledJobId) {
        addJob(
            ROOT_JOB_ID, null, Job.Status.WAITING,
            Map.of(
                MetadataConstants.SUBFLOW_RESUME, true, MetadataConstants.JOB_RESUME_ID, "agent",
                MetadataConstants.SUBFLOW_JOB, Map.of("jobResumeId", "agent", "jobId", calledJobId)));
        addTasks(ROOT_JOB_ID, suspendedTask(PARALLEL_TASK_ID, "agent"));
    }

    private void addJob(
        long jobId, @Nullable Long parentTaskExecutionId, Job.Status status, Map<String, ?> metadata) {

        Job job = new Job(jobId);

        job.setMetadata(metadata);
        job.setParentTaskExecutionId(parentTaskExecutionId);
        job.setStatus(status);

        when(jobService.fetchJob(jobId)).thenReturn(Optional.of(job));
    }

    private void addTasks(long jobId, TaskExecution... taskExecutions) {
        when(taskExecutionService.getJobTaskExecutions(jobId)).thenReturn(List.of(taskExecutions));
    }

    private static Map<String, Object> approval(String jobResumeId) {
        return new HashMap<>(
            Map.of(MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, jobResumeId));
    }

    private static TaskExecution suspendedTask(long taskExecutionId, String jobResumeId) {
        TaskExecution taskExecution = task(taskExecutionId, null, TaskExecution.Status.COMPLETED);

        taskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, jobResumeId);

        return taskExecution;
    }

    private static TaskExecution task(long taskExecutionId, @Nullable Long parentId, TaskExecution.Status status) {
        TaskExecution taskExecution = new TaskExecution();

        taskExecution.setId(taskExecutionId);
        taskExecution.setParentId(parentId);
        taskExecution.setStatus(status);

        return taskExecution;
    }

    private static boolean isUnfinished(Job job) {
        return switch (job.getStatus()) {
            case CREATED, STARTED, WAITING -> true;
            case CANCELLED, COMPLETED, FAILED, PAYMENT_REQUIRED, STOPPED -> false;
        };
    }
}
