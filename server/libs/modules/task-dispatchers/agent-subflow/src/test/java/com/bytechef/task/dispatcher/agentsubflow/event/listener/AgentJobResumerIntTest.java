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

package com.bytechef.task.dispatcher.agentsubflow.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.jdbc.converter.StringToWebhooksConverter;
import com.bytechef.atlas.execution.repository.jdbc.converter.WebhooksToStringConverter;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.data.jdbc.converter.ExecutionErrorToStringConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToExecutionErrorConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.SubflowBatch;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AgentJobResumerIntTest.AgentJobResumerIntTestConfiguration.class)
@Import({
    JacksonConfiguration.class, LiquibaseConfiguration.class, PostgreSQLContainerConfiguration.class
})
class AgentJobResumerIntTest {

    private static final AtomicReference<@Nullable Runnable> AFTER_NEXT_CONSUMING_UPDATE = new AtomicReference<>();
    private static final String AGENT_JOB_RESUME_ID = "agent-resume-id";
    private static final AtomicBoolean CONCURRENT_START_BEFORE_NEXT_CLAIM = new AtomicBoolean();
    private static final AtomicBoolean CONCURRENT_CONSUME_ON_NEXT_GET = new AtomicBoolean();
    private static final AtomicBoolean CONCURRENT_UPDATE_ON_NEXT_GET = new AtomicBoolean();
    private static final AtomicInteger CONCURRENT_UPDATES_ON_GETS_OF_JOB = new AtomicInteger();
    private static final AtomicLong CONCURRENTLY_UPDATED_JOB_ID = new AtomicLong();
    private static final String LAUNCH_ERROR = "Could not start sub-workflow 'missing:1'";
    private static final String NEXT_AGENT_JOB_RESUME_ID = "next-agent-resume-id";
    private static final AtomicBoolean THROW_ON_NEXT_CLAIM = new AtomicBoolean();
    private static final List<Object> PUBLISHED_EVENTS = new CopyOnWriteArrayList<>();
    private static final SubflowOutcome SUBFLOW_OUTCOME = new SubflowOutcome.Completed("done");
    private static final long TASK_EXECUTION_RESUME_ID = 7L;
    private static final AtomicLong TRACKED_JOB_ID = new AtomicLong();
    private static final List<TrackedUpdate> TRACKED_UPDATES = new CopyOnWriteArrayList<>();
    private static final AtomicInteger TRANSIENT_FAILURES_OF_WAITING_WRITES = new AtomicInteger();
    private static final AtomicInteger TRY_CLAIM_RESUME_CALLS = new AtomicInteger();

    @MockitoBean
    private JobFacade jobFacade;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobService jobService;

    @MockitoBean
    private TaskExecutionService taskExecutionService;

    @MockitoBean
    private TaskFileStorage taskFileStorage;

    private ListAppender<ILoggingEvent> resumerLogAppender;

    @BeforeEach
    void beforeEach() {
        PUBLISHED_EVENTS.clear();

        doAnswer(invocation -> Map.of("url", invocation.<FileEntry>getArgument(0)
            .getUrl())).when(taskFileStorage)
                .readJobOutputs(any());

        resumerLogAppender = new ListAppender<>();

        resumerLogAppender.start();

        getResumerLogger().addAppender(resumerLogAppender);
    }

    @AfterEach
    void afterEach() {
        getResumerLogger().detachAppender(resumerLogAppender);

        CONCURRENT_START_BEFORE_NEXT_CLAIM.set(false);
        CONCURRENT_CONSUME_ON_NEXT_GET.set(false);
        CONCURRENT_UPDATE_ON_NEXT_GET.set(false);
        CONCURRENT_UPDATES_ON_GETS_OF_JOB.set(0);
        CONCURRENTLY_UPDATED_JOB_ID.set(0);
        THROW_ON_NEXT_CLAIM.set(false);
        AFTER_NEXT_CONSUMING_UPDATE.set(null);
        TRACKED_JOB_ID.set(0);
        TRACKED_UPDATES.clear();
        TRANSIENT_FAILURES_OF_WAITING_WRITES.set(0);
        TRY_CLAIM_RESUME_CALLS.set(0);

        for (Job job : jobRepository.findAll()) {
            jobRepository.deleteById(job.getId());
        }
    }

    @Test
    void testResumesTheAgentAndConsumesTheSuspend() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        boolean resumed = resume(agentJob);

        assertThat(resumed).isTrue();

        Job storedAgentJob = getStoredJob(agentJob);

        Map<String, Object> storedMetadata = new HashMap<>(storedAgentJob.getMetadata());

        assertThat(storedMetadata).containsEntry(MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID)
            .doesNotContainKey(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);
        assertThat(storedAgentJob.getVersion()).isGreaterThan(agentJob.getVersion());

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);

        verify(jobFacade).resumeClaimedJob(
            getAgentJobId(agentJob), TASK_EXECUTION_RESUME_ID, Map.of("status", "completed", "result", "done"));
    }

    @Test
    void testDoesNotResumeTheSameSuspendTwice() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        assertThat(resume(agentJob)).isTrue();
        assertThat(resume(agentJob)).isFalse();

        verify(jobFacade).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testDoesNotResumeAnAgentThatDoesNotWait() {
        Job agentJob = saveAgentJob(Job.Status.STARTED, waitingMetadata());

        assertNotResumedAndUnchanged(agentJob);
    }

    @Test
    void testDoesNotResumeAStoppedAgentWhateverItsMetadata() {
        Job agentJob = saveAgentJob(Job.Status.STOPPED, waitingMetadata());

        assertNotResumedAndUnchanged(agentJob);
    }

    @Test
    void testDoesNotRecordTheEndOfACalledWorkflowOnAStoppedAgent() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");
        Job agentJob = saveAgentJob(
            Job.Status.STOPPED, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isFalse();

        assertNotResumedAndUnchanged(agentJob);
    }

    @Test
    void testDoesNotResumeAnAgentWaitingOnAnotherSuspend() {
        Map<String, Object> metadata = waitingMetadata();

        metadata.put(MetadataConstants.JOB_RESUME_ID, "another-resume-id");

        Job agentJob = saveAgentJob(Job.Status.WAITING, metadata);

        assertNotResumedAndUnchanged(agentJob);
    }

    @Test
    void testDoesNotResumeAnAlreadyConsumedSuspend() {
        Map<String, Object> metadata = waitingMetadata();

        metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);

        Job agentJob = saveAgentJob(Job.Status.WAITING, metadata);

        assertNotResumedAndUnchanged(agentJob);
    }

    @Test
    void testFailsTheAgentWhenItHasNoTaskExecutionToResume() {
        Map<String, Object> metadata = waitingMetadata();

        metadata.remove(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        Job agentJob = saveAgentJob(Job.Status.WAITING, metadata);

        assertThat(resume(agentJob)).isFalse();

        assertFailedWith(agentJob, MetadataConstants.TASK_EXECUTION_RESUME_ID);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testRetriesALedgerWriteThatFailsWithATransientDataAccessError() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        TRANSIENT_FAILURES_OF_WAITING_WRITES.set(2);

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        assertResumedAndConsumed(agentJob);
        assertThat(PUBLISHED_EVENTS).isEmpty();
    }

    @Test
    void testFailsTheAgentWhenItsLedgerWriteKeepsFailing() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        TRANSIENT_FAILURES_OF_WAITING_WRITES.set(Integer.MAX_VALUE);

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isFalse();

        assertFailedWith(agentJob, "could not be written to its sub-workflow batch");

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testRetriesTheResumeWhenAConcurrentUpdateWins() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        CONCURRENT_UPDATE_ON_NEXT_GET.set(true);

        boolean resumed = resume(agentJob);

        assertThat(resumed).isTrue();

        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getLabel()).isEqualTo("concurrently updated");
        Map<String, Object> storedMetadata = new HashMap<>(storedAgentJob.getMetadata());

        assertThat(storedMetadata).containsEntry(MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);
        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);

        verify(jobFacade).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testDoesNotResumeWhenAConcurrentUpdateConsumesTheSuspend() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        CONCURRENT_CONSUME_ON_NEXT_GET.set(true);

        boolean resumed = resume(agentJob);

        assertThat(resumed).isFalse();

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testGivesUpAfterRepeatedConcurrentUpdates() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        CONCURRENTLY_UPDATED_JOB_ID.set(Objects.requireNonNull(agentJob.getId()));
        CONCURRENT_UPDATES_ON_GETS_OF_JOB.set(Integer.MAX_VALUE);

        boolean resumed = resume(agentJob);

        assertThat(resumed).isFalse();
        assertThat(getStoredJob(agentJob).getMetadata()).doesNotContainKey(MetadataConstants.CONSUMED_JOB_RESUME_ID);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testDoesNotResumeWhenTheClaimIsLost() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        CONCURRENT_START_BEFORE_NEXT_CLAIM.set(true);

        boolean resumed = resume(agentJob);

        assertThat(resumed).isFalse();

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testRollsTheJobBackToWaitingWhenDispatchingTheResumeFails() {
        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        agentJob.setEndDate(Instant.now());

        agentJob = jobRepository.save(agentJob);

        doThrow(new IllegalStateException("broker down")).when(jobFacade)
            .resumeClaimedJob(anyLong(), any(), any());

        boolean resumed = resume(agentJob);

        assertThat(resumed).isFalse();

        Job storedAgentJob = getStoredJob(agentJob);

        Map<String, Object> storedMetadata = new HashMap<>(storedAgentJob.getMetadata());

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(storedAgentJob.getEndDate()).isNull();
        assertThat(storedMetadata).containsEntry(MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);
        assertThat(resumerLogAppender.list).noneMatch(
            loggingEvent -> loggingEvent.getFormattedMessage()
                .contains("stays stopped"));
    }

    @Test
    void testADispatchFailureRollsTheClaimBackSoADuplicateReDrivesTheResume() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        agentJob.setEndDate(Instant.now());

        agentJob = jobRepository.save(agentJob);

        doThrow(new IllegalStateException("broker down")).doNothing()
            .when(jobFacade)
            .resumeClaimedJob(anyLong(), any(), any());

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isFalse();

        Job rolledBackAgentJob = getStoredJob(agentJob);

        assertThat(rolledBackAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(rolledBackAgentJob.getEndDate()).isNotNull();
        assertThat(new HashMap<String, Object>(rolledBackAgentJob.getMetadata())).containsEntry(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID)
            .doesNotContainKey(MetadataConstants.CLAIMED_JOB_RESUME_ID);
        assertThat(getStoredBatch(agentJob).isComplete()).isTrue();

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        Job resumedAgentJob = getStoredJob(agentJob);

        assertThat(resumedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(new HashMap<String, Object>(resumedAgentJob.getMetadata())).containsEntry(
            MetadataConstants.CLAIMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);

        verify(jobFacade, times(2)).resumeClaimedJob(
            eq(getAgentJobId(agentJob)), eq(TASK_EXECUTION_RESUME_ID), any());

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isFalse();

        verify(jobFacade, times(2)).resumeClaimedJob(anyLong(), any(), any());
    }

    @RepeatedTest(20)
    void testConcurrentCompletionsResumeExactlyOnceWithEveryOutcome() throws Exception {
        List<Job> childJobs = new ArrayList<>();
        List<String> requestIds = new ArrayList<>();

        for (int index = 0; index < 5; index++) {
            childJobs.add(saveChildJob(Job.Status.STARTED, "out-" + index));
            requestIds.add("request-" + index);
        }

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata(), pendingBatch(requestIds, childJobs));

        List<Callable<Boolean>> completions = new ArrayList<>();

        for (int index = 0; index < 5; index++) {
            String requestId = requestIds.get(index);
            long childJobId = getJobId(childJobs.get(index));

            completions.add(() -> record(agentJob, requestId, childJobId, Job.Status.COMPLETED, null));
        }

        List<Boolean> recorded = runTogether(completions);

        assertThat(recorded).containsOnly(true);

        Map<String, Map<String, Object>> subflowOutcomes = captureSubflowOutcomes(agentJob);

        Map<String, Map<String, Object>> expectedOutcomes = new HashMap<>();

        for (int index = 0; index < 5; index++) {
            expectedOutcomes.put(
                requestIds.get(index),
                Map.of("status", "completed", "result", Map.of("url", outputsUrl("out-" + index))));
        }

        assertThat(subflowOutcomes).isEqualTo(expectedOutcomes);

        assertResumedAndConsumed(agentJob);
    }

    @RepeatedTest(20)
    void testDuplicateCompletionDoesNotResumeTwice() throws Exception {
        Job firstChildJob = saveChildJob(Job.Status.STARTED, "first");
        Job secondChildJob = saveChildJob(Job.Status.STARTED, "second");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("first", "second"), List.of(firstChildJob, secondChildJob)));

        assertThat(record(agentJob, "first", getJobId(firstChildJob), Job.Status.COMPLETED, null)).isTrue();

        Job recordedAgentJob = getStoredJob(agentJob);

        assertThat(record(agentJob, "first", getJobId(firstChildJob), Job.Status.COMPLETED, null)).isFalse();

        assertThat(getStoredJob(agentJob).getVersion()).isEqualTo(recordedAgentJob.getVersion());

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        Callable<Boolean> secondCompletion = () -> record(
            agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null);

        runTogether(List.of(secondCompletion, secondCompletion));

        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("first", "second");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testCompletionAfterTheResumeIsIgnored() {
        Job childJob = saveChildJob(Job.Status.STARTED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        Job resumedAgentJob = getStoredJob(agentJob);

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isFalse();
        assertThat(record(agentJob, "unknown", getJobId(childJob), Job.Status.FAILED, null)).isFalse();

        assertThat(getStoredJob(agentJob).getVersion()).isEqualTo(resumedAgentJob.getVersion());

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testAnUnknownRequestIsIgnoredButItsHealOfEndedEntriesIsSaved() {
        Job endedChildJob = saveChildJob(Job.Status.COMPLETED, "ended");
        Job runningChildJob = saveChildJob(Job.Status.STARTED, "running");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("ended", "running"), List.of(endedChildJob, runningChildJob)));

        assertThat(record(agentJob, "unknown", getJobId(runningChildJob), Job.Status.COMPLETED, null)).isFalse();

        SubflowBatch storedBatch = getStoredBatch(agentJob);

        assertThat(storedBatch.entries()
            .get("ended")
            .state()).isEqualTo(SubflowBatch.State.DONE);
        assertThat(storedBatch.entries()
            .get("running")
            .state()).isEqualTo(SubflowBatch.State.PENDING);
        assertThat(storedBatch.entries()).doesNotContainKey("unknown");

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @RepeatedTest(20)
    void testCompletionRacingTheLaunchFailureRecordResumesOnce() throws Exception {
        Job launchedChildJob = saveChildJob(Job.Status.STARTED, "launched");

        SubflowBatch subflowBatch = SubflowBatch.pending(AGENT_JOB_RESUME_ID, List.of("launched", "failed"))
            .withChildJobId("launched", getJobId(launchedChildJob));

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata(), subflowBatch);

        runTogether(
            List.of(
                () -> record(agentJob, "launched", getJobId(launchedChildJob), Job.Status.COMPLETED, null),
                () -> record(agentJob, "failed", null, null, LAUNCH_ERROR)));

        assertThat(captureSubflowOutcomes(agentJob)).isEqualTo(
            Map.of(
                "launched", Map.of("status", "completed", "result", Map.of("url", outputsUrl("launched"))),
                "failed", Map.of("status", "failed", "error", LAUNCH_ERROR)));

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testALostCompletionIsHealedByTheNextSiblingsRecord() {
        Job lostChildJob = saveChildJob(Job.Status.COMPLETED, "lost");
        Job siblingChildJob = saveChildJob(Job.Status.COMPLETED, "sibling");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("lost", "sibling"), List.of(lostChildJob, siblingChildJob)));

        assertThat(record(agentJob, "sibling", getJobId(siblingChildJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(captureSubflowOutcomes(agentJob)).isEqualTo(
            Map.of(
                "lost", Map.of("status", "completed", "result", Map.of("url", outputsUrl("lost"))),
                "sibling", Map.of("status", "completed", "result", Map.of("url", outputsUrl("sibling")))));

        SubflowBatch.Entry healedEntry = getStoredBatch(agentJob).entries()
            .get("lost");

        assertThat(healedEntry).isEqualTo(
            new SubflowBatch.Entry(SubflowBatch.State.DONE, getJobId(lostChildJob), Job.Status.COMPLETED, null));

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testRetryExhaustionLogsAndLeavesTheLedgerForHealing() {
        Job exhaustedChildJob = saveChildJob(Job.Status.COMPLETED, "exhausted");
        Job siblingChildJob = saveChildJob(Job.Status.STARTED, "sibling");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("exhausted", "sibling"), List.of(exhaustedChildJob, siblingChildJob)));

        CONCURRENTLY_UPDATED_JOB_ID.set(getJobId(agentJob));
        CONCURRENT_UPDATES_ON_GETS_OF_JOB.set(5);

        assertThat(record(agentJob, "exhausted", getJobId(exhaustedChildJob), Job.Status.COMPLETED, null)).isFalse();

        assertThat(CONCURRENT_UPDATES_ON_GETS_OF_JOB.get()).isZero();
        assertThat(resumerLogAppender.list).anyMatch(loggingEvent -> loggingEvent.getLevel() == Level.ERROR);

        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(getStoredBatch(agentJob).entries()
            .get("exhausted")
            .state()).isEqualTo(SubflowBatch.State.PENDING);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        siblingChildJob.setStatus(Job.Status.COMPLETED);

        jobRepository.save(siblingChildJob);

        assertThat(record(agentJob, "sibling", getJobId(siblingChildJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("exhausted", "sibling");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testRetriesTheBatchRecordFromAFreshCopyWhenAConcurrentUpdateWins() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        CONCURRENTLY_UPDATED_JOB_ID.set(getAgentJobId(agentJob));
        CONCURRENT_UPDATES_ON_GETS_OF_JOB.set(1);

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(CONCURRENT_UPDATES_ON_GETS_OF_JOB.get()).isZero();
        assertThat(getStoredJob(agentJob).getLabel()).isEqualTo("concurrently updated");
        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("only");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testRetriesTheBatchClaimFromAFreshCopyWhenAConcurrentUpdateWins() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        AFTER_NEXT_CONSUMING_UPDATE.set(() -> updateConcurrently(agentJob));

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(AFTER_NEXT_CONSUMING_UPDATE.get()).isNull();
        assertThat(getStoredJob(agentJob).getLabel()).isEqualTo("concurrently updated");
        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("only");

        assertResumedAndConsumed(agentJob);
    }

    @RepeatedTest(20)
    void testCrashBetweenConsumeAndClaimIsReDrivenExactlyOnce() throws Exception {
        Job firstChildJob = saveChildJob(Job.Status.COMPLETED, "first");
        Job secondChildJob = saveChildJob(Job.Status.STARTED, "second");

        SubflowBatch subflowBatch = pendingBatch(List.of("first", "second"), List.of(firstChildJob, secondChildJob))
            .withDone("first", getJobId(firstChildJob), Job.Status.COMPLETED, null);

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata(), subflowBatch);

        THROW_ON_NEXT_CLAIM.set(true);

        assertThat(record(agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null)).isFalse();

        Job crashedAgentJob = getStoredJob(agentJob);

        assertThat(crashedAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(new HashMap<String, Object>(crashedAgentJob.getMetadata())).containsEntry(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);
        assertThat(crashedAgentJob.getMetadata()).doesNotContainKey(MetadataConstants.CLAIMED_JOB_RESUME_ID);
        assertThat(getStoredBatch(agentJob).isComplete()).isTrue();

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        runTogether(
            List.of(
                () -> record(agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null),
                () -> record(agentJob, "first", getJobId(firstChildJob), Job.Status.COMPLETED, null)));

        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("first", "second");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testAStaleCloserDoesNotResumeAfterAReDriveAndANewSuspend() {
        Job firstChildJob = saveChildJob(Job.Status.COMPLETED, "first");
        Job secondChildJob = saveChildJob(Job.Status.STARTED, "second");

        SubflowBatch subflowBatch = pendingBatch(List.of("first", "second"), List.of(firstChildJob, secondChildJob))
            .withDone("first", getJobId(firstChildJob), Job.Status.COMPLETED, null);

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata(), subflowBatch);

        AFTER_NEXT_CONSUMING_UPDATE.set(() -> {
            // The closer stalls after its consuming write: a sibling's duplicate re-drives the resume, and the agent
            // runs and suspends again on a new resume id before the closer wakes.

            assertThat(record(agentJob, "first", getJobId(firstChildJob), Job.Status.COMPLETED, null)).isTrue();

            Job resumedAgentJob = getStoredJob(agentJob);

            assertThat(resumedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);

            Map<String, Object> metadata = new HashMap<>(resumedAgentJob.getMetadata());

            metadata.put(MetadataConstants.JOB_RESUME_ID, NEXT_AGENT_JOB_RESUME_ID);
            metadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_RESUME_ID + 1);

            resumedAgentJob.setMetadata(metadata);
            resumedAgentJob.setStatus(Job.Status.WAITING);

            jobRepository.save(resumedAgentJob);
        });

        boolean recorded = record(agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null);

        assertThat(recorded).isTrue();
        assertThat(AFTER_NEXT_CONSUMING_UPDATE.get()).isNull();

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());
        verify(jobFacade).resumeClaimedJob(eq(getAgentJobId(agentJob)), eq(TASK_EXECUTION_RESUME_ID), any());

        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(new HashMap<String, Object>(storedAgentJob.getMetadata())).containsEntry(
            MetadataConstants.JOB_RESUME_ID, NEXT_AGENT_JOB_RESUME_ID);
    }

    @Test
    void testTheClaimAndItsMarkerLandInOneVersionedWrite() {
        Job childJob = saveChildJob(Job.Status.STARTED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        TRACKED_JOB_ID.set(getAgentJobId(agentJob));

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(TRY_CLAIM_RESUME_CALLS.get()).isZero();
        assertThat(TRACKED_UPDATES).noneMatch(trackedUpdate -> trackedUpdate.started() && !trackedUpdate.claimed());

        List<TrackedUpdate> claimingUpdates = TRACKED_UPDATES.stream()
            .filter(TrackedUpdate::started)
            .toList();

        assertThat(claimingUpdates).hasSize(1);

        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getVersion()).isEqualTo(claimingUpdates.getFirst()
            .version());
        assertThat(storedAgentJob.getEndDate()).isNull();

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testACompletionOfAnotherChildJobIsIgnored() {
        Job childJob = saveChildJob(Job.Status.STARTED, "recorded");
        Job otherChildJob = saveChildJob(Job.Status.COMPLETED, "other");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        assertThat(record(agentJob, "only", getJobId(otherChildJob), Job.Status.COMPLETED, null)).isFalse();

        assertThat(getStoredJob(agentJob).getVersion()).isEqualTo(agentJob.getVersion());
        assertThat(getStoredBatch(agentJob).entries()
            .get("only")
            .state()).isEqualTo(SubflowBatch.State.PENDING);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testUserStopAfterTheResumeIsNotUndoneByALateDuplicate() {
        Job firstChildJob = saveChildJob(Job.Status.STARTED, "first");
        Job secondChildJob = saveChildJob(Job.Status.STARTED, "second");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("first", "second"), List.of(firstChildJob, secondChildJob)));

        assertThat(record(agentJob, "first", getJobId(firstChildJob), Job.Status.COMPLETED, null)).isTrue();
        assertThat(record(agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null)).isTrue();

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());

        Job userStoppedAgentJob = getStoredJob(agentJob);

        assertThat(userStoppedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);

        userStoppedAgentJob.setStatus(Job.Status.STOPPED);

        jobRepository.save(userStoppedAgentJob);

        assertThat(new HashMap<String, Object>(getStoredJob(agentJob).getMetadata())).containsEntry(
            MetadataConstants.JOB_RESUME_ID, AGENT_JOB_RESUME_ID);

        assertThat(record(agentJob, "second", getJobId(secondChildJob), Job.Status.COMPLETED, null)).isFalse();

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());

        assertThat(getStoredJob(agentJob).getStatus()).isEqualTo(Job.Status.STOPPED);
    }

    @Test
    void testRestartedFailedChildIsStillReadAsFailed() {
        Job restartedChildJob = saveChildJob(Job.Status.COMPLETED, "restarted");
        Job siblingChildJob = saveChildJob(Job.Status.STARTED, "sibling");

        SubflowBatch subflowBatch = pendingBatch(
            List.of("restarted", "sibling"), List.of(restartedChildJob, siblingChildJob))
                .withDone("restarted", getJobId(restartedChildJob), Job.Status.FAILED, null);

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata(), subflowBatch);

        assertThat(record(agentJob, "sibling", getJobId(siblingChildJob), Job.Status.COMPLETED, null)).isTrue();

        Map<String, Map<String, Object>> subflowOutcomes = captureSubflowOutcomes(agentJob);

        assertThat(subflowOutcomes.get("restarted")).containsEntry("status", "failed")
            .doesNotContainKey("result");
        assertThat(subflowOutcomes.get("sibling")).containsEntry("status", "completed");
    }

    @Test
    void testLongChildKeepsTheAgentWaitingUntilItEnds() {
        Job shortChildJob = saveChildJob(Job.Status.COMPLETED, "short");
        Job longChildJob = saveChildJob(Job.Status.WAITING, "long");

        longChildJob.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, "long-child-resume-id"));

        jobRepository.save(longChildJob);

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("short", "long"), List.of(shortChildJob, longChildJob)));

        assertThat(record(agentJob, "short", getJobId(shortChildJob), Job.Status.COMPLETED, null)).isTrue();

        Job waitingAgentJob = getStoredJob(agentJob);

        assertThat(waitingAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(waitingAgentJob.getMetadata()).doesNotContainKey(MetadataConstants.CONSUMED_JOB_RESUME_ID);
        assertThat(getStoredBatch(agentJob).entries()
            .get("long")
            .state()).isEqualTo(SubflowBatch.State.PENDING);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        Job finishedLongChildJob = getStoredJob(longChildJob);

        finishedLongChildJob.setStatus(Job.Status.COMPLETED);

        jobRepository.save(finishedLongChildJob);

        assertThat(record(agentJob, "long", getJobId(longChildJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(captureSubflowOutcomes(agentJob)).containsOnlyKeys("short", "long");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testAUserStoppedChildFailsItsOwnCallAndTheAgentWaitsForItsSibling() {
        Job stoppedChildJob = saveChildJob(Job.Status.STARTED, "stopped");
        Job siblingChildJob = saveChildJob(Job.Status.STARTED, "sibling");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(),
            pendingBatch(List.of("stopped", "sibling"), List.of(stoppedChildJob, siblingChildJob)));

        linkToAgent(stoppedChildJob, agentJob, "stopped");
        linkToAgent(siblingChildJob, agentJob, "sibling");

        AgentSubflowResumeListener agentSubflowResumeListener = new AgentSubflowResumeListener(
            createAgentJobResumer(), jobService);

        Job userStoppedChildJob = getStoredJob(stoppedChildJob);

        userStoppedChildJob.setStatus(Job.Status.STOPPED);

        jobRepository.save(userStoppedChildJob);

        JobStatusApplicationEvent stopEvent = new JobStatusApplicationEvent(
            getJobId(stoppedChildJob), Job.Status.STOPPED);

        assertThat(stopEvent.isSuspended()).isFalse();

        agentSubflowResumeListener.onApplicationEvent(stopEvent);

        Job waitingAgentJob = getStoredJob(agentJob);

        assertThat(waitingAgentJob.getStatus()).isEqualTo(Job.Status.WAITING);
        assertThat(waitingAgentJob.getMetadata()).doesNotContainKey(MetadataConstants.CONSUMED_JOB_RESUME_ID);
        assertThat(getStoredJob(siblingChildJob).getStatus()).isEqualTo(Job.Status.STARTED);

        SubflowBatch waitingSubflowBatch = getStoredBatch(agentJob);

        assertThat(waitingSubflowBatch.entries()
            .get("stopped")).isEqualTo(
                new SubflowBatch.Entry(SubflowBatch.State.DONE, getJobId(stoppedChildJob), Job.Status.STOPPED, null));
        assertThat(waitingSubflowBatch.entries()
            .get("sibling")
            .state()).isEqualTo(SubflowBatch.State.PENDING);

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        Job completedSiblingChildJob = getStoredJob(siblingChildJob);

        completedSiblingChildJob.setStatus(Job.Status.COMPLETED);

        jobRepository.save(completedSiblingChildJob);

        agentSubflowResumeListener.onApplicationEvent(
            new JobStatusApplicationEvent(getJobId(siblingChildJob), Job.Status.COMPLETED));

        Map<String, Map<String, Object>> subflowOutcomes = captureSubflowOutcomes(agentJob);

        assertThat(subflowOutcomes).containsOnlyKeys("stopped", "sibling");
        assertThat(subflowOutcomes.get("stopped")).containsEntry("status", "failed")
            .containsEntry("error", "Sub-workflow 'child:stopped' was stopped before it finished");
        assertThat(subflowOutcomes.get("sibling")).containsEntry("status", "completed");

        assertResumedAndConsumed(agentJob);
    }

    @Test
    void testAnOutcomeThatLandedIsReportedWhenTheClaimRetriesRunOut() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        AFTER_NEXT_CONSUMING_UPDATE.set(() -> {
            // The consuming write landed; a concurrent update makes its claim lose, and every re-drive loses too.

            updateConcurrently(agentJob);

            CONCURRENTLY_UPDATED_JOB_ID.set(getAgentJobId(agentJob));
            CONCURRENT_UPDATES_ON_GETS_OF_JOB.set(4);
        });

        assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        assertThat(CONCURRENT_UPDATES_ON_GETS_OF_JOB.get()).isZero();

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());

        assertThat(new HashMap<String, Object>(getStoredJob(agentJob).getMetadata())).containsEntry(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);
    }

    @Test
    void testAnOutcomeThatLandedIsReportedWhenTheRetryIsInterrupted() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "only");

        Job agentJob = saveAgentJob(
            Job.Status.WAITING, waitingMetadata(), pendingBatch(List.of("only"), List.of(childJob)));

        AFTER_NEXT_CONSUMING_UPDATE.set(() -> {
            updateConcurrently(agentJob);

            Thread.currentThread()
                .interrupt();
        });

        try {
            assertThat(record(agentJob, "only", getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();
        } finally {
            Thread.interrupted();
        }

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    @Test
    void testLegacyRecordResumesAtOnceWithTheFlatOutcome() {
        Job childJob = saveChildJob(Job.Status.COMPLETED, "legacy");

        Job agentJob = saveAgentJob(Job.Status.WAITING, waitingMetadata());

        assertThat(record(agentJob, null, getJobId(childJob), Job.Status.COMPLETED, null)).isTrue();

        verify(jobFacade).resumeClaimedJob(
            getAgentJobId(agentJob), TASK_EXECUTION_RESUME_ID,
            Map.of("status", "completed", "result", Map.of("url", outputsUrl("legacy"))));

        assertThat(getStoredJob(agentJob).getMetadata()).doesNotContainKey(MetadataConstants.SUBFLOW_BATCH);
    }

    private void assertFailedWith(Job agentJob, String reason) {
        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.FAILED);
        assertThat(storedAgentJob.getEndDate()).isNotNull();

        ExecutionError executionError = storedAgentJob.getError();

        assertThat(executionError).isNotNull();
        assertThat(executionError.getMessage()).contains("Agent job " + getAgentJobId(agentJob))
            .contains(reason);
        assertThat(PUBLISHED_EVENTS).singleElement()
            .isInstanceOfSatisfying(JobStatusApplicationEvent.class, event -> {
                assertThat(event.getJobId()).isEqualTo(getAgentJobId(agentJob));
                assertThat(event.getStatus()).isEqualTo(Job.Status.FAILED);
            });
    }

    private void assertNotResumedAndUnchanged(Job agentJob) {
        boolean resumed = resume(agentJob);

        assertThat(resumed).isFalse();

        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getVersion()).isEqualTo(agentJob.getVersion());

        verify(jobFacade, never()).resumeClaimedJob(anyLong(), any(), any());
    }

    private void assertResumedAndConsumed(Job agentJob) {
        Job storedAgentJob = getStoredJob(agentJob);

        assertThat(storedAgentJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(new HashMap<String, Object>(storedAgentJob.getMetadata())).containsEntry(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID)
            .containsEntry(MetadataConstants.CLAIMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID)
            .doesNotContainKey(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID);
        assertThat(getStoredBatch(agentJob).isComplete()).isTrue();

        verify(jobFacade, times(1)).resumeClaimedJob(anyLong(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> captureSubflowOutcomes(Job agentJob) {
        ArgumentCaptor<Map<String, ?>> resumeDataCaptor = ArgumentCaptor.forClass(Map.class);

        verify(jobFacade, times(1)).resumeClaimedJob(
            eq(getAgentJobId(agentJob)), eq(TASK_EXECUTION_RESUME_ID), resumeDataCaptor.capture());

        Map<String, ?> resumeData = resumeDataCaptor.getValue();

        assertThat(resumeData).containsOnlyKeys(MetadataConstants.SUBFLOW_OUTCOMES);

        return (Map<String, Map<String, Object>>) resumeData.get(MetadataConstants.SUBFLOW_OUTCOMES);
    }

    private SubflowBatch getStoredBatch(Job agentJob) {
        return SubflowBatch.fetch(getStoredJob(agentJob))
            .orElseThrow();
    }

    private boolean record(
        Job agentJob, @Nullable String requestId, @Nullable Long childJobId, Job.@Nullable Status childStatus,
        @Nullable String error) {

        return createAgentJobResumer().record(
            getAgentJobId(agentJob), AGENT_JOB_RESUME_ID, requestId, childJobId, childStatus, error);
    }

    private AgentJobResumer createAgentJobResumer() {
        return new AgentJobResumer(
            new AgentJobFailer(PUBLISHED_EVENTS::add, jobService), jobFacade, jobService,
            new SubflowOutcomeReader(jobService, taskExecutionService, taskFileStorage));
    }

    private static <T> List<T> runTogether(List<Callable<T>> callables) throws Exception {
        ExecutorService executorService = Executors.newFixedThreadPool(callables.size());
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            List<Future<T>> futures = new ArrayList<>();

            for (Callable<T> callable : callables) {
                futures.add(executorService.submit(() -> {
                    startLatch.await();

                    return callable.call();
                }));
            }

            startLatch.countDown();

            List<T> results = new ArrayList<>();

            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }

            return results;
        } finally {
            executorService.shutdownNow();
        }
    }

    private static SubflowBatch pendingBatch(List<String> requestIds, List<Job> childJobs) {
        SubflowBatch subflowBatch = SubflowBatch.pending(AGENT_JOB_RESUME_ID, requestIds);

        for (int index = 0; index < requestIds.size(); index++) {
            subflowBatch = subflowBatch.withChildJobId(requestIds.get(index), getJobId(childJobs.get(index)));
        }

        return subflowBatch;
    }

    private Job saveAgentJob(Job.Status status, Map<String, Object> metadata, SubflowBatch subflowBatch) {
        Job job = new Job();

        job.setMetadata(metadata);

        subflowBatch.writeTo(job);

        job.setStatus(status);
        job.setWorkflowId("agent:1");

        return jobRepository.save(job);
    }

    private Job saveChildJob(Job.Status status, String outputsName) {
        Job job = new Job();

        job.setOutputs(new FileEntry(outputsName + ".json", outputsUrl(outputsName)));
        job.setStatus(status);
        job.setWorkflowId("child:" + outputsName);

        return jobRepository.save(job);
    }

    private void linkToAgent(Job childJob, Job agentJob, String requestId) {
        Job storedChildJob = getStoredJob(childJob);

        storedChildJob.setMetadata(
            new AgentSubflowLink(getAgentJobId(agentJob), AGENT_JOB_RESUME_ID, requestId).toMetadata());

        jobRepository.save(storedChildJob);
    }

    private static String outputsUrl(String outputsName) {
        return "base64:///" + outputsName + ".json";
    }

    private static long getJobId(Job job) {
        return Objects.requireNonNull(job.getId());
    }

    private static Logger getResumerLogger() {
        return (Logger) LoggerFactory.getLogger(AgentJobResumer.class);
    }

    private Job getStoredJob(Job job) {
        return OptionalUtils.get(jobRepository.findById(job.getId()));
    }

    private void updateConcurrently(Job job) {
        Job concurrentCopy = getStoredJob(job);

        concurrentCopy.setLabel("concurrently updated");

        jobRepository.save(concurrentCopy);
    }

    private boolean resume(Job agentJob) {
        AgentJobResumer agentJobResumer = createAgentJobResumer();

        return agentJobResumer.resume(getAgentJobId(agentJob), AGENT_JOB_RESUME_ID, SUBFLOW_OUTCOME);
    }

    private static long getAgentJobId(Job agentJob) {
        return Objects.requireNonNull(agentJob.getId());
    }

    private Job saveAgentJob(Job.Status status, Map<String, Object> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);
        job.setStatus(status);
        job.setWorkflowId("agent:1");

        return jobRepository.save(job);
    }

    private static Map<String, Object> waitingMetadata() {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put(MetadataConstants.JOB_RESUME_ID, AGENT_JOB_RESUME_ID);
        metadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_RESUME_ID);
        metadata.put(SubflowRequestConstants.LAUNCHED_SUBFLOW_RESUME_ID, AGENT_JOB_RESUME_ID);

        return metadata;
    }

    private record TrackedUpdate(int version, boolean started, boolean claimed) {
    }

    // The platform execution repositories come with the execution service on the test classpath (for the stop path of
    // AgentSubflowLaunchListenerIntTest); this test does not use them and its JDBC configuration cannot map them.
    @EnableAutoConfiguration(
        excludeName = "com.bytechef.platform.workflow.execution.config.PlatformWorkflowExecutionJdbcRepositoryConfiguration")
    @Configuration
    static class AgentJobResumerIntTestConfiguration {

        @Bean
        JobService jobService(JobRepository jobRepository, PlatformTransactionManager transactionManager) {
            TransactionTemplate concurrentTransactionTemplate = new TransactionTemplate(transactionManager);

            concurrentTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            return new JobServiceImpl(jobRepository) {

                @Override
                public Job getJob(long id) {
                    Job job = super.getJob(id);

                    boolean consume = CONCURRENT_CONSUME_ON_NEXT_GET.getAndSet(false);

                    if (CONCURRENT_UPDATE_ON_NEXT_GET.getAndSet(false) || consume ||
                        (CONCURRENTLY_UPDATED_JOB_ID.get() == id &&
                            CONCURRENT_UPDATES_ON_GETS_OF_JOB.getAndUpdate(count -> Math.max(0, count - 1)) > 0)) {

                        concurrentTransactionTemplate.executeWithoutResult(status -> {
                            Job concurrentCopy = OptionalUtils.get(jobRepository.findById(id));

                            concurrentCopy.setLabel("concurrently updated");

                            if (consume) {
                                Map<String, Object> metadata = new HashMap<>(concurrentCopy.getMetadata());

                                metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, AGENT_JOB_RESUME_ID);

                                concurrentCopy.setMetadata(metadata);
                            }

                            jobRepository.save(concurrentCopy);
                        });
                    }

                    return job;
                }

                @Override
                public Job update(Job job) {
                    if (job.getStatus() == Job.Status.STARTED && THROW_ON_NEXT_CLAIM.getAndSet(false)) {
                        throw new IllegalStateException("crashed before the claim");
                    }

                    if (job.getStatus() == Job.Status.WAITING &&
                        TRANSIENT_FAILURES_OF_WAITING_WRITES.getAndUpdate(count -> Math.max(0, count - 1)) > 0) {

                        throw new TransientDataAccessResourceException("connection reset");
                    }

                    Job updatedJob = super.update(job);

                    if (Objects.equals(updatedJob.getId(), TRACKED_JOB_ID.get())) {
                        TRACKED_UPDATES.add(
                            new TrackedUpdate(
                                updatedJob.getVersion(), updatedJob.getStatus() == Job.Status.STARTED,
                                updatedJob.getMetadata(MetadataConstants.CLAIMED_JOB_RESUME_ID) != null));
                    }

                    if (updatedJob.getStatus() == Job.Status.WAITING &&
                        updatedJob.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID) != null) {

                        Runnable afterConsumingUpdate = AFTER_NEXT_CONSUMING_UPDATE.getAndSet(null);

                        if (afterConsumingUpdate != null) {
                            afterConsumingUpdate.run();
                        }
                    }

                    return updatedJob;
                }

                @Override
                public boolean tryClaimResume(Job job) {
                    TRY_CLAIM_RESUME_CALLS.incrementAndGet();

                    if (THROW_ON_NEXT_CLAIM.getAndSet(false)) {
                        throw new IllegalStateException("crashed before the claim");
                    }

                    if (CONCURRENT_START_BEFORE_NEXT_CLAIM.getAndSet(false)) {
                        concurrentTransactionTemplate.executeWithoutResult(
                            status -> jobRepository.updateStatusAndClearEndDateIfCurrentStatus(
                                Objects.requireNonNull(job.getId()), Job.Status.WAITING.ordinal(),
                                Job.Status.STARTED.ordinal(), Instant.now()));
                    }

                    return super.tryClaimResume(job);
                }
            };
        }

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class AgentJobResumerIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            AgentJobResumerIntTestJdbcConfiguration(ObjectMapper objectMapper) {
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return Arrays.asList(
                    new ExecutionErrorToStringConverter(objectMapper),
                    new FileEntryToStringConverter(objectMapper),
                    new MapWrapperToStringConverter(objectMapper),
                    new StringToExecutionErrorConverter(objectMapper),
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
