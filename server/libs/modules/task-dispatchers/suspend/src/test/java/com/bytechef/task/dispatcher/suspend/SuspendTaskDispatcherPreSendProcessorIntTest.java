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

package com.bytechef.task.dispatcher.suspend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.task.dispatcher.suspend.config.SuspendIntTestConfiguration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = SuspendIntTestConfiguration.class)
class SuspendTaskDispatcherPreSendProcessorIntTest {

    private static final Instant EXPIRES_AT = Instant.parse("2030-01-01T00:00:00Z");
    private static final long QUEUED_TASK_EXECUTION_ID = 2L;
    private static final long SUSPENDED_TASK_EXECUTION_ID = 1L;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    private final List<Object> publishedEvents = new CopyOnWriteArrayList<>();
    private final InMemoryTaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
    private final TriggerScheduler triggerScheduler = mock(TriggerScheduler.class);

    private volatile long jobId;
    private JobResumeId jobResumeId;

    @BeforeEach
    void beforeEach() {
        Job job = new Job();

        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId("demo:1234");

        job = jobRepository.save(job);

        jobId = Objects.requireNonNull(job.getId());
        jobResumeId = JobResumeId.of(jobId);

        taskStateFacade.save(jobResumeId, new Suspend(Map.of(), EXPIRES_AT));

        job.setMetadata(
            Map.of(
                MetadataConstants.JOB_RESUME_ID, jobResumeId.toString(),
                MetadataConstants.RESUME_DATA, Map.of("approved", true),
                MetadataConstants.TASK_EXECUTION_RESUME_ID, SUSPENDED_TASK_EXECUTION_ID));

        jobRepository.save(job);
    }

    @Test
    void testProcessPausesTheJobOnASuspendQueuedJustBeforeTheResumeIsSaved() {
        JobResumeId queuedJobResumeId = JobResumeId.of(jobId);
        Suspend queuedSuspend = new Suspend(Map.of(), null);

        taskStateFacade.save(queuedJobResumeId, queuedSuspend);

        JobSuspender jobSuspender = new JobSuspender(
            publishedEvents::add, jobService, taskStateFacade, triggerScheduler);

        TaskExecution taskExecution = process(
            updateCall -> updateCall == 1,
            () -> jobSuspender.suspend(
                jobId, QUEUED_TASK_EXECUTION_ID, queuedJobResumeId.toString(), queuedSuspend));

        assertThat(taskExecution.getStatus()).isNotEqualTo(TaskExecution.Status.CANCELLED);
        assertThat(taskExecution.getMetadata()).containsKey(MetadataConstants.SUSPEND);
        assertThat(taskExecution.getMetadata()
            .get(MetadataConstants.RESUME_DATA)).isEqualTo(Map.of("approved", true));

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(queuedJobResumeId.toString());
        assertThat(job.getMetadata()).doesNotContainKeys(
            MetadataConstants.QUEUED_SUSPENDS, MetadataConstants.RESUME_DATA);
        assertThat(MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID))
            .isEqualTo(QUEUED_TASK_EXECUTION_ID);
        assertThat(taskStateFacade.fetchValue(jobResumeId)).isEmpty();
        assertThat(publishedEvents).hasSize(1);
    }

    @Test
    void testProcessCancelsTheTaskOfAJobStoppedJustBeforeTheResumeIsSaved() {
        TaskExecution taskExecution = process(
            updateCall -> updateCall == 1, () -> jobService.setStatusToStopped(jobId));

        assertThat(taskExecution.getStatus()).isEqualTo(TaskExecution.Status.CANCELLED);

        Job job = getJob();

        assertThat(job.getStatus()).isEqualTo(Job.Status.STOPPED);
        assertThat(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(jobResumeId.toString());
        assertThat(taskStateFacade.fetchValue(jobResumeId)).isPresent();
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void testProcessCancelsTheTaskWhenItsResumeIsConsumedJustBeforeItIsSaved() {
        TaskExecution taskExecution = process(
            updateCall -> updateCall == 1, () -> changeJobMetadata(MetadataConstants.JOB_RESUME_ID, null));

        assertThat(taskExecution.getStatus()).isEqualTo(TaskExecution.Status.CANCELLED);
        assertThat(getJob().getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void testProcessGivesUpAfterFiveConflicts() {
        AtomicInteger concurrentWrites = new AtomicInteger();

        assertThatThrownBy(
            () -> process(
                updateCall -> true,
                () -> changeJobMetadata("concurrentWrite", concurrentWrites.incrementAndGet())))
                    .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(concurrentWrites.get()).isEqualTo(5);
        assertThat(getJob().getMetadata(MetadataConstants.JOB_RESUME_ID)).isEqualTo(jobResumeId.toString());
        assertThat(taskStateFacade.fetchValue(jobResumeId)).isPresent();

        verify(triggerScheduler, never()).cancelOneTimeTask(anyLong());
    }

    private void changeJobMetadata(String key, Object value) {
        Job job = getJob();

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        if (value == null) {
            jobMetadata.remove(key);
        } else {
            jobMetadata.put(key, value);
        }

        job.setMetadata(jobMetadata);

        jobService.update(job);
    }

    private Job getJob() {
        return jobRepository.findById(jobId)
            .orElseThrow();
    }

    private TaskExecution process(IntPredicate raceOnUpdateCall, Runnable concurrentWrite) {
        JobService racingJobService = mock(JobService.class, AdditionalAnswers.delegatesTo(jobService));
        AtomicInteger updateCalls = new AtomicInteger();

        doAnswer(invocation -> {
            if (raceOnUpdateCall.test(updateCalls.incrementAndGet())) {
                concurrentWrite.run();
            }

            return jobService.update(invocation.getArgument(0));
        }).when(racingJobService)
            .update(any(Job.class));

        TaskExecution taskExecution = TaskExecution.builder()
            .id(SUSPENDED_TASK_EXECUTION_ID)
            .jobId(jobId)
            .build();

        SuspendTaskDispatcherPreSendProcessor preSendProcessor = new SuspendTaskDispatcherPreSendProcessor(
            publishedEvents::add, racingJobService, taskStateFacade, triggerScheduler);

        assertThat(preSendProcessor.canProcess(taskExecution)).isTrue();

        return preSendProcessor.process(taskExecution);
    }
}
