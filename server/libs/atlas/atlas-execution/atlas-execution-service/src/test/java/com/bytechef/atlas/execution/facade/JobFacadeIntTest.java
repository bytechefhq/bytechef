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

package com.bytechef.atlas.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.event.JobDeletedEvent;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.repository.jdbc.converter.StringToWebhooksConverter;
import com.bytechef.atlas.execution.repository.jdbc.converter.WebhooksToStringConverter;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.data.jdbc.converter.ExecutionErrorToStringConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.event.listener.MessageEventListener;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import javax.sql.DataSource;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Ivica Cardic
 */
@SpringBootTest(
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import({
    JacksonConfiguration.class, LiquibaseConfiguration.class, PostgreSQLContainerConfiguration.class
})
@RecordApplicationEvents
public class JobFacadeIntTest {

    private static final List<Object> BROKER_MESSAGES = new CopyOnWriteArrayList<>();
    private static final List<Job.Status> RESUME_EVENT_JOB_STATUSES = new CopyOnWriteArrayList<>();
    private static final List<UpdatedJobState> UPDATED_JOB_STATES = new CopyOnWriteArrayList<>();
    private static final String WAIT_FOR_APPROVAL_TYPE = "waitForApproval/v1";
    private static final String WORKFLOW_ID = "demo:1234";

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private ContextService contextService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobRepository jobRepository;

    @MockitoSpyBean
    private JobService jobService;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    public void beforeEach() {
        BROKER_MESSAGES.clear();

        reset(contextService, taskFileStorage, workflowService);
    }

    @Test
    public void testRequiredParameters() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> jobFacade.createJob(new JobParametersDTO("aGVsbG8x", Collections.emptyMap())));
    }

    @Test
    public void testDeleteJobRecursivelyDeletesChildJobsAndTaskExecutions() {
        Job parentJob = jobRepository.save(newJob());
        long parentJobId = Validate.notNull(parentJob.getId(), "id");

        TaskExecution parentTaskExecution = taskExecutionRepository.save(newTaskExecution(parentJobId, null));

        long parentTaskExecutionId = Validate.notNull(parentTaskExecution.getId(), "id");

        Job childJob = jobRepository.save(newJob());

        childJob.setParentTaskExecutionId(parentTaskExecutionId);

        jobRepository.save(childJob);

        long childJobId = Validate.notNull(childJob.getId(), "id");

        TaskExecution childTaskExecution = taskExecutionRepository.save(newTaskExecution(childJobId, null));

        long childTaskExecutionId = Validate.notNull(childTaskExecution.getId(), "id");

        jobFacade.deleteJob(parentJobId);

        assertThat(jobRepository.findById(parentJobId)).isEmpty();
        assertThat(jobRepository.findById(childJobId)).isEmpty();
        assertThat(taskExecutionRepository.findById(parentTaskExecutionId)).isEmpty();
        assertThat(taskExecutionRepository.findById(childTaskExecutionId)).isEmpty();

        verify(contextService).deleteStackContexts(parentJobId, Context.Classname.JOB);
        verify(contextService).deleteStackContexts(childJobId, Context.Classname.JOB);
        verify(contextService).deleteStackContexts(parentTaskExecutionId, Context.Classname.TASK_EXECUTION);
        verify(contextService).deleteStackContexts(childTaskExecutionId, Context.Classname.TASK_EXECUTION);
    }

    @Test
    public void testGetEarlierJobIdsReturnsTheEarlierRunsOfASubflow() {
        long jobId = Validate.notNull(
            jobRepository.save(newJob())
                .getId(),
            "id");

        long firstChildJobId = saveChildJob(jobId);

        // the first run of the subflow has a subflow too

        long firstGrandchildJobId = saveChildJob(firstChildJobId);

        assertThat(jobFacade.getEarlierJobIds(jobId)).isEmpty();
        assertThat(jobFacade.getEarlierJobIds(firstChildJobId)).isEmpty();
        assertThat(jobFacade.getEarlierJobIds(firstGrandchildJobId)).isEmpty();

        // a restart

        long secondChildJobId = saveChildJob(jobId);
        long secondGrandchildJobId = saveChildJob(secondChildJobId);

        assertThat(jobFacade.getEarlierJobIds(secondChildJobId)).containsExactly(firstChildJobId);
        assertThat(jobFacade.getEarlierJobIds(secondGrandchildJobId)).containsExactly(firstGrandchildJobId);

        long thirdChildJobId = saveChildJob(jobId);
        long thirdGrandchildJobId = saveChildJob(thirdChildJobId);

        assertThat(jobFacade.getEarlierJobIds(thirdChildJobId)).containsExactly(secondChildJobId, firstChildJobId);
        assertThat(jobFacade.getEarlierJobIds(thirdGrandchildJobId)).containsExactly(
            secondGrandchildJobId, firstGrandchildJobId);
    }

    @Test
    public void testOptimisticLockRejectsConcurrentStoppedResumeClaim() {
        Job job = newJob();

        job.setStatus(Job.Status.WAITING);

        long jobId = Validate.notNull(jobRepository.save(job)
            .getId(), "id");

        Job racerA = jobRepository.findById(jobId)
            .orElseThrow();
        Job racerB = jobRepository.findById(jobId)
            .orElseThrow();

        racerA.setStatus(Job.Status.STARTED);

        jobRepository.save(racerA);

        racerB.setStatus(Job.Status.STARTED);

        assertThatThrownBy(() -> jobRepository.save(racerB)).isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.STARTED);
    }

    @Test
    public void testTryClaimResumeReturnsFalseWithoutThrowingWhenClaimIsLost() {
        Job job = newJob();

        job.setStatus(Job.Status.WAITING);

        long jobId = Validate.notNull(jobRepository.save(job)
            .getId(), "id");

        Job racerA = jobRepository.findById(jobId)
            .orElseThrow();
        Job racerB = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(jobService.tryClaimResume(racerA)).isTrue();

        assertThat(jobService.tryClaimResume(racerB)).isFalse();
    }

    @Test
    public void testTryClaimResumeStartsWaitingJob() {
        Job job = newJob();

        job.setEndDate(Instant.now());
        job.setStatus(Job.Status.WAITING);

        long jobId = Validate.notNull(jobRepository.save(job)
            .getId(), "id");

        Job waitingJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(jobService.tryClaimResume(waitingJob)).isTrue();

        Job claimedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(claimedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(claimedJob.getEndDate()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = "WAITING", mode = EnumSource.Mode.EXCLUDE)
    public void testTryClaimResumeRejectsAJobThatDoesNotWait(Job.Status status) {
        long jobId = saveJob(status);

        Job job = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(jobService.tryClaimResume(job)).isFalse();
        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(status);
    }

    @Test
    public void testRestartToStatusStartedTransitionsStoppedJob() {
        Job job = newJob();

        job.setStatus(Job.Status.STOPPED);

        long jobId = Validate.notNull(jobRepository.save(job)
            .getId(), "id");

        assertThat(jobService.restartToStatusStarted(jobId)
            .getStatus()).isEqualTo(Job.Status.STARTED);
    }

    @Test
    public void testRestartToStatusStartedRejectsAStartedJob() {
        long jobId = saveJob(Job.Status.STARTED);

        assertThatThrownBy(() -> jobService.restartToStatusStarted(jobId))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testRestartJobRejectsARestartOfAStartedJob() {
        long jobId = saveJob(Job.Status.FAILED);

        jobFacade.restartJob(jobId);

        assertThatThrownBy(() -> jobFacade.restartJob(jobId))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(applicationEvents.stream(ResumeJobEvent.class)).hasSize(1);
    }

    @Test
    public void testRestartJobRejectsAWaitingJob() {
        long jobId = saveJob(Job.Status.WAITING);

        assertThatThrownBy(() -> jobFacade.restartJob(jobId))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(applicationEvents.stream(ResumeJobEvent.class)).isEmpty();
        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.WAITING);
    }

    @Test
    public void testResumeApprovalDoesNotResumeAStoppedJob() {
        long jobId = saveJob(Job.Status.STOPPED);

        saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        assertThatThrownBy(() -> jobFacade.resumeApproval(jobId, "uuid-1", true))
            .isInstanceOf(IllegalStateException.class);

        verify(taskFileStorage, never()).storeTaskExecutionOutput(eq(jobId), anyLong(), anyMap());

        assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class)).isEmpty();
    }

    @Test
    public void testResumeClaimedJobPublishesAStartedResumeEvent() {
        jobFacade.resumeClaimedJob(1L, 2L, Map.of("approved", true));

        assertThat(applicationEvents.stream(ResumeJobEvent.class))
            .singleElement()
            .satisfies(resumeJobEvent -> {
                assertThat(resumeJobEvent.isStarted()).isTrue();
                assertThat(resumeJobEvent.getTaskExecutionId()).isEqualTo(2L);
                assertThat(resumeJobEvent.getData()).isEqualTo(Map.of("approved", true));
            });
    }

    @Test
    public void testConcurrentResumeApprovalsCompleteTheWaitingTaskExecutionOnce() throws Exception {
        long jobId = saveJob(Job.Status.WAITING);

        long taskExecutionId = saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        CyclicBarrier statusCheckBarrier = new CyclicBarrier(2);
        AtomicInteger statusCheckCount = new AtomicInteger();

        doAnswer(invocation -> {
            Object job = invocation.callRealMethod();

            if (statusCheckCount.getAndIncrement() < 2) {
                statusCheckBarrier.await(10, TimeUnit.SECONDS);
            }

            return job;
        }).when(jobService)
            .getJob(jobId);

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> firstApproval = executorService.submit(() -> resumeApproval(jobId, "uuid-1"));
            Future<Boolean> secondApproval = executorService.submit(() -> resumeApproval(jobId, "uuid-2"));

            List<Boolean> results = List.of(
                firstApproval.get(30, TimeUnit.SECONDS), secondApproval.get(30, TimeUnit.SECONDS));

            assertThat(results).containsExactlyInAnyOrder(true, false);
        } finally {
            executorService.shutdownNow();
        }

        verify(taskFileStorage, times(1)).storeTaskExecutionOutput(eq(jobId), eq(taskExecutionId), anyMap());
    }

    private boolean resumeApproval(long jobId, String uuid) {
        try {
            jobFacade.resumeApproval(jobId, uuid, true);

            return true;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return false;
        }
    }

    @Test
    public void testResumeApprovalRejectsAJobThatIsNotStopped() {
        long jobId = saveJob(Job.Status.STARTED);

        saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        assertThatThrownBy(() -> jobFacade.resumeApproval(jobId, "uuid-1", true))
            .isInstanceOf(IllegalStateException.class);

        verify(taskFileStorage, never()).storeTaskExecutionOutput(eq(jobId), anyLong(), anyMap());

        assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class)).isEmpty();
    }

    @Test
    public void testResumeApprovalDoesNotCompleteAnUnrelatedTaskExecution() {
        long jobId = saveJob(Job.Status.WAITING);

        saveStartedTaskExecution(jobId, "httpClient/v1/get");

        assertThatThrownBy(() -> jobFacade.resumeApproval(jobId, "uuid-1", true))
            .isInstanceOf(IllegalStateException.class);

        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.WAITING);

        verify(taskFileStorage, never()).storeTaskExecutionOutput(eq(jobId), anyLong(), anyMap());

        assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class)).isEmpty();
    }

    @Test
    public void testResumeApprovalCompletesTheWaitingApprovalTaskExecution() {
        long jobId = saveJob(Job.Status.WAITING);

        long taskExecutionId = saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        jobFacade.resumeApproval(jobId, "uuid-1", true);

        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.STARTED);

        verify(taskFileStorage).storeTaskExecutionOutput(jobId, taskExecutionId, Map.of("approved", true));

        assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class)).hasSize(1);
    }

    @Test
    public void testResumeApprovalOfAnAlreadyProcessedApprovalLeavesTheJobWaiting() {
        long jobId = saveJob(Job.Status.WAITING);

        saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        FileEntry jobContextFileEntry = new FileEntry("job-context-" + jobId + ".json", "memory://" + jobId);

        when(contextService.peek(jobId, Context.Classname.JOB)).thenReturn(jobContextFileEntry);
        doReturn(Map.of("approvals", Map.of("uuid-1", true))).when(taskFileStorage)
            .readContextValue(jobContextFileEntry);

        assertThatThrownBy(() -> jobFacade.resumeApproval(jobId, "uuid-1", false))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Approval already processed");

        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.WAITING);

        verify(taskFileStorage, never()).storeTaskExecutionOutput(eq(jobId), anyLong(), anyMap());

        assertThat(applicationEvents.stream(TaskExecutionCompleteEvent.class)).isEmpty();
    }

    private long saveJob(Job.Status status) {
        Job job = newJob();

        job.setStatus(status);

        return Validate.notNull(jobRepository.save(job)
            .getId(), "id");
    }

    private long saveStartedTaskExecution(long jobId, String type) {
        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(new WorkflowTask(Map.of("name", "task1", "type", type)))
            .build();

        taskExecution.setJobId(jobId);
        taskExecution.setStatus(TaskExecution.Status.STARTED);
        taskExecution.setTaskNumber(1);

        return Validate.notNull(taskExecutionRepository.save(taskExecution)
            .getId(), "id");
    }

    @Test
    public void testDeleteJobPublishesJobDeletedEventForEveryDeletedJob() {
        Job parentJob = jobRepository.save(newJob());
        long parentJobId = Validate.notNull(parentJob.getId(), "id");

        TaskExecution parentTaskExecution = taskExecutionRepository.save(newTaskExecution(parentJobId, null));

        Job childJob = newJob();

        childJob.setParentTaskExecutionId(Validate.notNull(parentTaskExecution.getId(), "id"));

        childJob = jobRepository.save(childJob);

        long childJobId = Validate.notNull(childJob.getId(), "id");

        jobFacade.deleteJob(parentJobId);

        assertThat(applicationEvents.stream(JobDeletedEvent.class))
            .extracting(JobDeletedEvent::jobId)
            .containsExactlyInAnyOrder(parentJobId, childJobId);
    }

    @Test
    public void testResumeApprovalRemovesWaitForApprovalMarker() {
        Job job = newJob();

        job.setMetadata(Map.of(SuspendedJobs.WAIT_FOR_APPROVAL, true, "projectVersion", 2));
        job.setStatus(Job.Status.WAITING);

        job = jobRepository.save(job);

        long jobId = Validate.notNull(job.getId(), "id");

        saveStartedTaskExecution(jobId, WAIT_FOR_APPROVAL_TYPE);

        UPDATED_JOB_STATES.clear();

        jobFacade.resumeApproval(jobId, "approval-uuid", true);

        Job resumedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(resumedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(resumedJob.getMetadata(SuspendedJobs.WAIT_FOR_APPROVAL)).isNull();
        assertThat(resumedJob.getMetadata("projectVersion")).isEqualTo(2);
        assertThat(UPDATED_JOB_STATES)
            .as("the marker must not be removed while the job still waits")
            .doesNotContain(new UpdatedJobState(Job.Status.WAITING, false));
    }

    @Test
    public void testRestartJobStartsJobBeforePublishingResumeEvent() {
        Job job = newJob();

        job.setEndDate(Instant.now());
        job.setStatus(Job.Status.STOPPED);

        job = jobRepository.save(job);

        long jobId = Validate.notNull(job.getId(), "id");

        RESUME_EVENT_JOB_STATUSES.clear();

        jobFacade.restartJob(jobId);

        List<ResumeJobEvent> resumeJobEvents = applicationEvents.stream(ResumeJobEvent.class)
            .toList();

        assertThat(resumeJobEvents).hasSize(1);

        ResumeJobEvent resumeJobEvent = resumeJobEvents.getFirst();

        assertThat(resumeJobEvent.getJobId()).isEqualTo(jobId);
        assertThat(resumeJobEvent.isStarted()).isTrue();
        assertThat(resumeJobEvent.getTaskExecutionId()).isNull();
        assertThat(RESUME_EVENT_JOB_STATUSES)
            .as("the job must already be STARTED when the resume event is published")
            .containsExactly(Job.Status.STARTED);

        Job resumedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(resumedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(resumedJob.getEndDate()).isNull();
    }

    @Test
    public void testRestartJobPublishesNothingWhenJobCannotBeRestarted() {
        Job job = jobRepository.save(newJob());

        long jobId = Validate.notNull(job.getId(), "id");

        assertThatThrownBy(() -> jobFacade.restartJob(jobId))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(applicationEvents.stream(ResumeJobEvent.class)).isEmpty();

        Job persistedJob = jobRepository.findById(jobId)
            .orElseThrow();

        assertThat(persistedJob.getStatus()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    public void testCreateJobWithoutStarting() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        JobParametersDTO jobParametersDTO = new JobParametersDTO(WORKFLOW_ID, Map.of("orderId", 5));

        long startedJobId = jobFacade.createJob(jobParametersDTO);

        BROKER_MESSAGES.clear();

        List<Long> callbackJobIds = new ArrayList<>();

        long jobId = executeInTransaction(transactionManager, () -> {
            long createdJobId = jobFacade.createJobWithoutStarting(jobParametersDTO, callbackJobId -> {
                assertThat(jobRepository.findById(callbackJobId)).isPresent();

                verify(taskFileStorage, never())
                    .storeContextValue(eq(callbackJobId), eq(Context.Classname.JOB), anyMap());

                callbackJobIds.add(callbackJobId);
            });

            assertThat(BROKER_MESSAGES).isEmpty();

            return createdJobId;
        });

        assertThat(callbackJobIds).containsExactly(jobId);
        assertThat(jobRepository.findById(jobId))
            .get()
            .extracting(Job::getStatus)
            .isEqualTo(Job.Status.CREATED);

        Map<String, Object> expectedContext = new HashMap<>();

        expectedContext.put("orderId", 5);
        expectedContext.put("disabledTask", null);
        expectedContext.put(Evaluator.DISABLED_TASK_NAMES, List.of("disabledTask"));

        assertThat(getStoredContext(jobId))
            .isEqualTo(expectedContext)
            .isEqualTo(getStoredContext(startedJobId));

        verify(contextService).push(jobId, Context.Classname.JOB, contextFileEntry(jobId));
        verify(taskFileStorage, never()).deleteContextValue(contextFileEntry(jobId));

        assertThat(applicationEvents.stream(JobStatusApplicationEvent.class))
            .filteredOn(jobStatusApplicationEvent -> jobStatusApplicationEvent.getJobId() == jobId)
            .extracting(JobStatusApplicationEvent::getStatus)
            .containsExactly(Job.Status.CREATED);
        assertThat(applicationEvents.stream(StartJobEvent.class))
            .extracting(StartJobEvent::getJobId)
            .containsExactly(startedJobId);

        assertThat(BROKER_MESSAGES)
            .singleElement()
            .isInstanceOfSatisfying(
                JobStatusApplicationEvent.class,
                jobStatusApplicationEvent -> assertThat(jobStatusApplicationEvent.getJobId()).isEqualTo(jobId));
    }

    @Test
    public void testCreateJobWithoutStartingRolledBack() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        long jobId = Validate.notNull(transactionTemplate.execute(transactionStatus -> {
            long createdJobId = jobFacade.createJobWithoutStarting(
                new JobParametersDTO(WORKFLOW_ID, Map.of()), callbackJobId -> {});

            verify(taskFileStorage, never()).deleteContextValue(contextFileEntry(createdJobId));

            transactionStatus.setRollbackOnly();

            return createdJobId;
        }));

        assertThat(jobRepository.findById(jobId)).isEmpty();

        verify(taskFileStorage).deleteContextValue(contextFileEntry(jobId));

        assertThat(BROKER_MESSAGES).isEmpty();
    }

    @Test
    public void testCreateJobWithoutStartingRolledBackWhenCallbackFails() {
        mockWorkflowWithDisabledTask();

        IllegalStateException callbackException = new IllegalStateException("callback failed");
        List<Long> callbackJobIds = new ArrayList<>();

        assertThatThrownBy(
            () -> jobFacade.createJobWithoutStarting(
                new JobParametersDTO(WORKFLOW_ID, Map.of()), callbackJobId -> {
                    callbackJobIds.add(callbackJobId);

                    throw callbackException;
                })).isSameAs(callbackException);

        long jobId = callbackJobIds.getFirst();

        assertThat(jobRepository.findById(jobId)).isEmpty();

        verify(taskFileStorage, never()).storeContextValue(eq(jobId), eq(Context.Classname.JOB), anyMap());

        assertThat(BROKER_MESSAGES).isEmpty();
    }

    @Test
    public void testCreateJobWithoutStartingRolledBackWhenContextPushFails() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        IllegalStateException pushException = new IllegalStateException("push failed");
        List<Long> callbackJobIds = new ArrayList<>();

        assertThatThrownBy(
            () -> jobFacade.createJobWithoutStarting(
                new JobParametersDTO(WORKFLOW_ID, Map.of()), callbackJobId -> {
                    callbackJobIds.add(callbackJobId);

                    doThrow(pushException).when(contextService)
                        .push(callbackJobId, Context.Classname.JOB, contextFileEntry(callbackJobId));
                })).isSameAs(pushException);

        long jobId = callbackJobIds.getFirst();

        assertThat(jobRepository.findById(jobId)).isEmpty();

        verify(taskFileStorage).deleteContextValue(contextFileEntry(jobId));
    }

    @Test
    public void testCreateJobWithoutStartingRolledBackWhenDeletionFails() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        IllegalStateException originalException = new IllegalStateException("caller failed");
        List<Long> jobIds = new ArrayList<>();

        assertThatThrownBy(
            () -> executeInTransaction(transactionManager, () -> {
                long jobId = jobFacade.createJobWithoutStarting(
                    new JobParametersDTO(WORKFLOW_ID, Map.of()), jobIds::add);

                doThrow(new IllegalArgumentException("deletion failed")).when(taskFileStorage)
                    .deleteContextValue(contextFileEntry(jobId));

                throw originalException;
            })).isSameAs(originalException);

        long jobId = jobIds.getFirst();

        assertThat(jobRepository.findById(jobId)).isEmpty();

        verify(taskFileStorage).deleteContextValue(contextFileEntry(jobId));
    }

    @Test
    public void testCreateJobWithoutStartingKeepsFileWhenOutcomeIsUnknown() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        List<Long> jobIds = new ArrayList<>();

        assertThatThrownBy(
            () -> executeInTransaction(
                new UnknownOutcomeTransactionManager(dataSource),
                () -> jobFacade.createJobWithoutStarting(
                    new JobParametersDTO(WORKFLOW_ID, Map.of()), jobIds::add)))
                        .isInstanceOf(TransactionSystemException.class);

        long jobId = jobIds.getFirst();

        assertThat(jobRepository.findById(jobId)).isPresent();

        verify(taskFileStorage, never()).deleteContextValue(contextFileEntry(jobId));
    }

    @Test
    public void testCreateJobWithoutStartingWritesNothingWithoutTransaction() {
        mockWorkflowWithDisabledTask();
        mockContextFileStorage();

        JobFacadeFactory jobFacadeFactory = new JobFacadeFactoryImpl();

        JobFacade unproxiedJobFacade = jobFacadeFactory.createJobFacade(
            applicationEventPublisher, contextService, jobService, taskExecutionService, taskFileStorage,
            workflowService);

        List<Long> callbackJobIds = new ArrayList<>();

        assertThatThrownBy(
            () -> unproxiedJobFacade.createJobWithoutStarting(
                new JobParametersDTO(WORKFLOW_ID, Map.of()), callbackJobIds::add))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("createJobWithoutStarting must be called in a transaction");

        assertThat(callbackJobIds).isEmpty();

        verifyNoInteractions(contextService, taskFileStorage);
    }

    @Test
    public void testStartCreatedJob() {
        jobFacade.startCreatedJob(17L);

        assertThat(BROKER_MESSAGES)
            .singleElement()
            .isInstanceOfSatisfying(
                StartJobEvent.class, startJobEvent -> assertThat(startJobEvent.getJobId()).isEqualTo(17L));
    }

    private static FileEntry contextFileEntry(long jobId) {
        return new FileEntry("JOB_" + jobId + ".json", "memory://JOB_" + jobId);
    }

    private static long executeInTransaction(
        PlatformTransactionManager transactionManager, LongSupplier longSupplier) {

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        return Validate.notNull(transactionTemplate.execute(transactionStatus -> longSupplier.getAsLong()));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getStoredContext(long jobId) {
        ArgumentCaptor<Map<String, Object>> contextArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(taskFileStorage).storeContextValue(
            eq(jobId), eq(Context.Classname.JOB), contextArgumentCaptor.capture());

        return contextArgumentCaptor.getValue();
    }

    private void mockContextFileStorage() {
        when(taskFileStorage.storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap()))
            .thenAnswer(invocation -> contextFileEntry(invocation.getArgument(0)));
    }

    private void mockWorkflowWithDisabledTask() {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getId()).thenReturn(WORKFLOW_ID);
        when(workflow.getTasks()).thenReturn(
            List.of(
                new WorkflowTask(Map.of("name", "disabledTask", "type", "test/v1/noop", "disabled", true)),
                new WorkflowTask(Map.of("name", "enabledTask", "type", "test/v1/noop"))));
        when(workflowService.getWorkflow(WORKFLOW_ID)).thenReturn(workflow);
    }

    private record UpdatedJobState(Job.Status status, boolean waitingForApproval) {
    }

    private static Job newJob() {
        Job job = new Job();

        job.setStatus(Job.Status.COMPLETED);
        job.setWorkflowId(WORKFLOW_ID);

        return job;
    }

    private long saveChildJob(long parentJobId) {
        TaskExecution parentTaskExecution = taskExecutionRepository.save(newTaskExecution(parentJobId, null));

        Job childJob = newJob();

        childJob.setParentTaskExecutionId(parentTaskExecution.getId());

        childJob = jobRepository.save(childJob);

        return Validate.notNull(childJob.getId(), "id");
    }

    private static TaskExecution newTaskExecution(long jobId, Long parentId) {
        Map<String, Object> taskMap = new HashMap<>();

        taskMap.put("name", "task1");
        taskMap.put("type", "test/v1/noop");

        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(new WorkflowTask(taskMap))
            .build();

        taskExecution.setJobId(jobId);
        taskExecution.setTaskNumber(1);

        if (parentId != null) {
            taskExecution.setParentId(parentId);
        }

        return taskExecution;
    }

    private static class UnknownOutcomeTransactionManager extends JdbcTransactionManager {

        private UnknownOutcomeTransactionManager(DataSource dataSource) {
            super(dataSource);
        }

        @Override
        protected void doCommit(DefaultTransactionStatus transactionStatus) {
            super.doCommit(transactionStatus);

            throw new TransactionSystemException("connection lost during the commit");
        }
    }

    @ComponentScan(basePackages = {
        "com.bytechef.atlas.execution.facade", "com.bytechef.atlas.configuration.converter"
    })
    @EnableAutoConfiguration
    @Configuration
    public static class WorkflowExecutionIntTestConfiguration {

        @Bean
        ContextService contextService() {
            return mock(ContextService.class);
        }

        @Bean
        WorkflowService workflowService() {
            return mock(WorkflowService.class);
        }

        @Bean
        TaskFileStorage taskFileStorage() {
            return mock(TaskFileStorage.class);
        }

        @Bean
        JobFacade jobFacade(
            ApplicationEventPublisher eventPublisher, ContextService contextService, JobService jobService,
            TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
            WorkflowService workflowService) {

            return new JobFacadeImpl(
                eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);
        }

        @Bean
        JobService jobService(JobRepository jobRepository) {
            return new JobServiceImpl(jobRepository) {

                @Override
                public Job update(Job job) {
                    UPDATED_JOB_STATES.add(
                        new UpdatedJobState(job.getStatus(), job.getMetadata(SuspendedJobs.WAIT_FOR_APPROVAL) != null));

                    return super.update(job);
                }
            };
        }

        @Bean
        MessageBroker messageBroker() {
            return (route, message) -> BROKER_MESSAGES.add(message);
        }

        @Bean
        MessageEventListener messageEventListener(MessageBroker messageBroker) {
            return new MessageEventListener(messageBroker, List.of());
        }

        @Bean
        ResumeJobEventJobStatusRecorder resumeJobEventJobStatusRecorder(JobRepository jobRepository) {
            return new ResumeJobEventJobStatusRecorder(jobRepository);
        }

        @Bean
        TaskExecutionService taskExecutionService(TaskExecutionRepository taskExecutionRepository) {
            return new TaskExecutionServiceImpl(taskExecutionRepository);
        }

        public static class ResumeJobEventJobStatusRecorder {

            private final JobRepository jobRepository;

            @SuppressFBWarnings("EI")
            public ResumeJobEventJobStatusRecorder(JobRepository jobRepository) {
                this.jobRepository = jobRepository;
            }

            @EventListener
            public void onResumeJobEvent(ResumeJobEvent resumeJobEvent) {
                Job job = jobRepository.findById(resumeJobEvent.getJobId())
                    .orElseThrow();

                RESUME_EVENT_JOB_STATUSES.add(job.getStatus());
            }
        }

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        public static class WorkflowIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI")
            public WorkflowIntTestJdbcConfiguration(ObjectMapper objectMapper) {
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return Arrays.asList(
                    new ExecutionErrorToStringConverter(objectMapper),
                    new FileEntryToStringConverter(objectMapper),
                    new MapWrapperToStringConverter(objectMapper),
                    new StringToFileEntryConverter(objectMapper),
                    new StringToMapWrapperConverter(objectMapper),
                    new StringToWebhooksConverter(objectMapper),
                    new StringToWorkflowTaskConverter(objectMapper),
                    new WebhooksToStringConverter(objectMapper),
                    new WorkflowTaskToStringConverter(objectMapper));
            }
        }
    }
}
