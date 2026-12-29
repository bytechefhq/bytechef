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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class StoppedWaitApplicationEventListenerTest {

    private static final long JOB_ID = 7L;

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final JobService jobService = mock(JobService.class);
    private final JobResumeId jobResumeId = JobResumeId.of(JOB_ID);
    private final TaskStateFacade taskStateFacade = mock(TaskStateFacade.class);

    private final StoppedWaitApplicationEventListener listener = new StoppedWaitApplicationEventListener(
        eventPublisher, jobService, taskStateFacade);

    @Test
    void testStoppingAJobThatWaitedForAnApprovalDeletesItsStateAndClosesTheApproval() {
        givenJob(Job.Status.STOPPED, true, true);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskStateFacade).delete(jobResumeId);
        verify(eventPublisher).publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
    }

    @Test
    void testStoppingAJobThatWaitedForAnAnswerDeletesItsStateAndClosesTheQuestion() {
        Job job = new Job(JOB_ID);

        job.setMetadata(
            Map.of(MetadataConstants.JOB_RESUME_ID, jobResumeId.toString(), MetadataConstants.QUESTION_RESUME, true));
        job.setStatus(Job.Status.STOPPED);

        SuspendedJobs.closeCancelledWait(job);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskStateFacade).delete(jobResumeId);
        verify(eventPublisher).publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
    }

    @Test
    void testStoppingAJobThatWaitedForATimerClosesNoApproval() {
        givenJob(Job.Status.STOPPED, true, false);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(taskStateFacade).delete(jobResumeId);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void testStoppingARunningJobChangesNothing() {
        givenJob(Job.Status.STOPPED, false, true);

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verifyNoInteractions(eventPublisher, taskStateFacade);
    }

    @Test
    void testAWaitingJobKeepsItsStateAndItsApproval() {
        givenJob(Job.Status.WAITING, false, true);

        listener.onApplicationEvent(JobStatusApplicationEvent.suspended(JOB_ID));

        verifyNoInteractions(eventPublisher, taskStateFacade);
    }

    @Test
    void testAFailedDeleteOfTheStateStillClosesTheApproval() {
        givenJob(Job.Status.STOPPED, true, true);

        doThrow(new IllegalStateException("database unavailable")).when(taskStateFacade)
            .delete(any());

        listener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.STOPPED));

        verify(eventPublisher).publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
    }

    @Test
    void testTheWaitOfAJobRestartedSinceIsStillClosed() {
        Job job = givenJob(Job.Status.STOPPED, true, true);

        JobStatusApplicationEvent jobStatusApplicationEvent = JobStatusApplicationEvent.stopped(job);

        SuspendedJobs.clearSuspends(job);

        job.setStatus(Job.Status.STARTED);

        listener.onApplicationEvent(jobStatusApplicationEvent);

        verify(taskStateFacade).delete(jobResumeId);
        verify(eventPublisher).publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
    }

    @Test
    void testOnlyTheOldApprovalOfAJobThatWaitsAgainIsClosed() {
        Job job = givenJob(Job.Status.STOPPED, true, true);

        JobStatusApplicationEvent jobStatusApplicationEvent = JobStatusApplicationEvent.stopped(job);

        JobResumeId newJobResumeId = JobResumeId.of(JOB_ID);

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, newJobResumeId.toString()));
        job.setStatus(Job.Status.WAITING);

        listener.onApplicationEvent(jobStatusApplicationEvent);

        verify(taskStateFacade).delete(jobResumeId);
        verify(eventPublisher).publishEvent(new JobApprovalClosedEvent(JOB_ID, Set.of(jobResumeId.toString())));
    }

    private Job givenJob(Job.Status status, boolean stoppedWhileWaiting, boolean approval) {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId.toString());

        if (approval) {
            metadata.put(MetadataConstants.APPROVAL_RESUME, true);
        }

        Job job = new Job(JOB_ID);

        job.setMetadata(metadata);
        job.setStatus(status);

        if (stoppedWhileWaiting) {
            SuspendedJobs.closeCancelledWait(job);
        }

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        return job;
    }
}
