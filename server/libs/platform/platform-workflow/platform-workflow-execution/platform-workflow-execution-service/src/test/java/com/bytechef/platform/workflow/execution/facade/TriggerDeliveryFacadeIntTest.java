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

package com.bytechef.platform.workflow.execution.facade;

import static com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.getWorkflowExecutionId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestConfiguration;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture;
import com.bytechef.platform.workflow.execution.config.TriggerDeliveryIntTestFixture.RecordedStart;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.util.PostgreSQLLockUtils;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = TriggerDeliveryIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class TriggerDeliveryFacadeIntTest {

    private static final String DELIVERY_ID = "delivery-1";
    private static final Map<String, Object> OUTPUT = Map.of("orderId", 17);
    private static final List<String> THREE_ITEMS = List.of("first", "second", "third");
    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = getWorkflowExecutionId("workflow-a", "trigger_1");

    @Autowired
    private TriggerDeliveryIntTestFixture fixture;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobService jobService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PrincipalJobFacade principalJobFacade;

    @Autowired
    private PrincipalJobService principalJobService;

    @MockitoSpyBean
    private TaskFileStorage taskFileStorage;

    @Autowired
    private TriggerDeliveryFacade triggerDeliveryFacade;

    @MockitoSpyBean
    private TriggerDeliveryJobFacade triggerDeliveryJobFacade;

    @MockitoSpyBean
    private TriggerDeliveryService triggerDeliveryService;

    @MockitoSpyBean
    private TriggerExecutionService triggerExecutionService;

    @Autowired
    private TriggerFileStorage triggerFileStorage;

    @AfterEach
    void afterEach() {
        fixture.clear();
    }

    @Test
    void testCreateJobsOnce() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution repeatedTriggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        FileEntry repeatedOutputFileEntry = repeatedTriggerExecution.getOutput();

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
        assertThat(triggerDeliveryFacade.createJobs(repeatedTriggerExecution, DELIVERY_ID)).isFalse();

        long jobId = getOnlyJobId();

        Job job = jobService.getJob(jobId);

        assertThat(job.getInputs()).isEqualTo(
            Map.of("region", "eu", "trigger_1", OUTPUT, JobInputConstants.TRIGGER_NAME_INPUT, "trigger_1"));
        assertThat(job.getMetadata()).isEqualTo(Map.of("projectVersion", 3));
        assertThat(job.getStatus()).isEqualTo(Job.Status.CREATED);
        assertThat(job.getWorkflowId()).isEqualTo("workflow-1");
        assertThat(principalJobService.fetchJobPrincipalId(jobId, PlatformType.AUTOMATION)).contains(9L);
        assertThat(fixture.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));

        assertCompleted(triggerExecution, List.of(jobId));
        assertThat(triggerFileStorage.readTriggerExecutionOutput(getStoredOutput(triggerExecution))).isEqualTo(OUTPUT);

        assertCompleted(repeatedTriggerExecution, List.of());
        assertThat(getStoredOutput(repeatedTriggerExecution)).isNull();
        assertThat(fixture.isOutputFilePresent(repeatedOutputFileEntry)).isFalse();

        assertThat(triggerDeliveryFacade.fetchTriggerExecutionId(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .hasValue(TriggerDeliveryIntTestFixture.getId(triggerExecution));
    }

    @RepeatedTest(5)
    void testCreateJobsConcurrently() throws Exception {
        List<FileEntry> outputFileEntries = new ArrayList<>();
        List<TriggerExecution> triggerExecutions = new ArrayList<>();

        for (int index = 0; index < 8; index++) {
            TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

            outputFileEntries.add(triggerExecution.getOutput());
            triggerExecutions.add(triggerExecution);
        }

        List<Boolean> results = fixture.createJobsConcurrently(triggerExecutions, DELIVERY_ID);

        assertThat(results).containsOnlyOnce(true);

        long jobId = getOnlyJobId();

        assertThat(fixture.countRows("trigger_delivery")).isEqualTo(1);
        assertThat(fixture.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));

        for (int index = 0; index < 8; index++) {
            boolean created = results.get(index);

            assertCompleted(triggerExecutions.get(index), created ? List.of(jobId) : List.of());
            assertThat(fixture.isOutputFilePresent(outputFileEntries.get(index))).isEqualTo(created);
        }
    }

    @Test
    void testRepeatedCompletionKeepsOutputAndJobs() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution otherTriggerExecution = fixture.createMessage(triggerExecution, OUTPUT);

        FileEntry outputFileEntry = triggerExecution.getOutput();
        FileEntry otherOutputFileEntry = otherTriggerExecution.getOutput();

        assertThat(otherOutputFileEntry.getUrl()).isNotEqualTo(outputFileEntry.getUrl());

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        long jobId = getOnlyJobId();

        assertCompleted(triggerExecution, List.of(jobId));
        assertThat(getStoredOutput(triggerExecution)).isEqualTo(outputFileEntry);
        assertThat(fixture.isOutputFilePresent(outputFileEntry)).isTrue();

        assertThat(triggerDeliveryFacade.createJobs(otherTriggerExecution, DELIVERY_ID)).isFalse();

        assertThat(getOnlyJobId()).isEqualTo(jobId);
        assertCompleted(triggerExecution, List.of(jobId));
        assertThat(getStoredOutput(triggerExecution)).isEqualTo(outputFileEntry);
        assertThat(fixture.isOutputFilePresent(outputFileEntry)).isTrue();
        assertThat(fixture.isOutputFilePresent(otherOutputFileEntry)).isFalse();
    }

    @RepeatedTest(5)
    void testRepeatedCompletionConcurrently() throws Exception {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        List<TriggerExecution> triggerExecutions = List.of(
            triggerExecution, fixture.createMessage(triggerExecution, OUTPUT),
            fixture.createMessage(triggerExecution, OUTPUT), fixture.createMessage(triggerExecution, OUTPUT));

        List<Boolean> results = fixture.createJobsConcurrently(triggerExecutions, DELIVERY_ID);

        assertThat(results).containsOnlyOnce(true);

        assertCompleted(triggerExecution, List.of(getOnlyJobId()));

        FileEntry storedOutputFileEntry = getStoredOutput(triggerExecution);

        for (int index = 0; index < triggerExecutions.size(); index++) {
            boolean created = results.get(index);

            FileEntry outputFileEntry = triggerExecutions.get(index)
                .getOutput();

            assertThat(outputFileEntry.equals(storedOutputFileEntry)).isEqualTo(created);
            assertThat(fixture.isOutputFilePresent(outputFileEntry)).isEqualTo(created);
        }
    }

    @Test
    void testDifferentDeliveriesAndWorkflows() {
        WorkflowExecutionId otherWorkflowExecutionId = getWorkflowExecutionId("workflow-b", "trigger_1");
        WorkflowExecutionId otherTriggerWorkflowExecutionId = getWorkflowExecutionId("workflow-a", "trigger_2");

        assertThat(createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, OUTPUT)).isTrue();
        assertThat(createJobs(WORKFLOW_EXECUTION_ID, "delivery-2", OUTPUT)).isTrue();
        assertThat(createJobs(otherWorkflowExecutionId, DELIVERY_ID, OUTPUT)).isTrue();
        assertThat(createJobs(otherTriggerWorkflowExecutionId, DELIVERY_ID, OUTPUT)).isTrue();

        assertThat(fixture.getJobIds()).hasSize(4);
        assertThat(fixture.countRows("trigger_delivery")).isEqualTo(4);
        assertThat(fixture.getRecordedStarts()).hasSize(4);
    }

    @Test
    void testCreateJobsAllOrNothingWhenOneTryFails() {
        List<FileEntry> contextFileEntries = new ArrayList<>();

        doAnswer(invocation -> {
            if (contextFileEntries.size() == 1 && isSecondItem(invocation)) {
                doAnswer(nextInvocation -> storeContextValue(nextInvocation, contextFileEntries))
                    .when(taskFileStorage)
                    .storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());

                throw new IllegalStateException("second run failed");
            }

            return storeContextValue(invocation, contextFileEntries);
        })
            .when(taskFileStorage)
            .storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());

        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        List<Long> jobIds = fixture.getJobIds();

        assertThat(jobIds).hasSize(3);
        assertCompleted(triggerExecution, jobIds);
        assertThat(triggerExecution.getJobIds()).containsExactlyInAnyOrderElementsOf(jobIds);
        assertThat(fixture.countRows("trigger_delivery")).isEqualTo(1);
        assertThat(fixture.countRows("principal_job")).isEqualTo(3);
        assertThat(jobService.getJobs(jobIds))
            .extracting(job -> MapUtils.getString(job.getInputs(), "trigger_1"))
            .containsExactlyInAnyOrderElementsOf(THREE_ITEMS);
        assertThat(fixture.getRecordedStarts())
            .containsExactlyElementsOf(
                jobIds.stream()
                    .map(jobId -> new RecordedStart(jobId, true))
                    .toList());

        assertThat(contextFileEntries).hasSize(4);
        assertThat(contextFileEntries)
            .extracting(fixture::isContextFilePresent)
            .containsExactly(false, true, true, true);
    }

    @Test
    void testCreateJobsAllOrNothingWhenEveryTryFails() {
        List<FileEntry> contextFileEntries = new ArrayList<>();

        doAnswer(invocation -> {
            if (isSecondItem(invocation)) {
                throw new IllegalStateException("second run failed");
            }

            return storeContextValue(invocation, contextFileEntries);
        })
            .when(taskFileStorage)
            .storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());

        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .hasMessage("second run failed");

        assertThat(fixture.getJobIds()).isEmpty();
        assertThat(fixture.countRows("principal_job")).isZero();
        assertThat(fixture.countRows("trigger_delivery")).isZero();
        assertThat(fixture.countRows("trigger_execution_job")).isZero();
        assertThat(fixture.getRecordedStarts()).isEmpty();
        assertThat(contextFileEntries).hasSize(3)
            .noneMatch(fixture::isContextFilePresent);
        assertThat(fixture.isOutputFilePresent(triggerExecution.getOutput())).isTrue();
        assertThat(triggerExecution.getJobIds()).isEmpty();
        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.STARTED);

        doCallRealMethod()
            .when(taskFileStorage)
            .storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());

        TriggerExecution nextTriggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

        assertThat(triggerDeliveryFacade.createJobs(nextTriggerExecution, DELIVERY_ID)).isTrue();

        assertThat(fixture.getJobIds()).hasSize(3);
        assertCompleted(nextTriggerExecution, fixture.getJobIds());
    }

    @Test
    void testCreateJobsNeverShowsTheDeliveryIdOfAFailedInsert() {
        String tooLongDeliveryId = "d".repeat(5000);

        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, tooLongDeliveryId))
            .satisfies(
                exception -> assertThat(ExceptionUtils.getStackTrace(exception)).doesNotContain("d".repeat(50)));

        assertThat(fixture.getJobIds()).isEmpty();
    }

    @Test
    void testCreateJobsWhoseCommitFails() {
        jdbcTemplate.execute("CREATE SEQUENCE commit_sequence");
        jdbcTemplate.execute("""
            CREATE FUNCTION fail_first_commit() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
                IF nextval('commit_sequence') = 1 THEN
                    RAISE EXCEPTION 'commit failed';
                END IF;

                RETURN NULL;
            END $$
            """);
        jdbcTemplate.execute("""
            CREATE CONSTRAINT TRIGGER fail_first_commit AFTER INSERT ON trigger_delivery
            DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION fail_first_commit()
            """);

        try {
            TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

            assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

            verify(triggerDeliveryJobFacade, times(2)).createJobs(any(), any(), any());

            List<Long> jobIds = fixture.getJobIds();

            assertThat(jobIds).hasSize(3);
            assertCompleted(triggerExecution, jobIds);
            assertThat(fixture.countRows("trigger_delivery")).isEqualTo(1);
            assertThat(fixture.countRows("principal_job")).isEqualTo(3);
            assertThat(fixture.getRecordedStarts())
                .extracting(RecordedStart::jobId)
                .containsExactlyElementsOf(jobIds);
        } finally {
            jdbcTemplate.execute("DROP TRIGGER fail_first_commit ON trigger_delivery");
            jdbcTemplate.execute("DROP FUNCTION fail_first_commit()");
            jdbcTemplate.execute("DROP SEQUENCE commit_sequence");
        }
    }

    @Test
    void testCreateJobsWhoseCommitAnswerIsLost() {
        doAnswer(invocation -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    throw new IllegalStateException("connection lost during the commit");
                }
            });

            return invocation.callRealMethod();
        })
            .when(triggerDeliveryJobFacade)
            .createJobs(any(), any(), any());

        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        List<Long> jobIds = fixture.getJobIds();

        assertThat(jobIds).hasSize(3);
        assertCompleted(triggerExecution, jobIds);
        assertThat(fixture.isOutputFilePresent(getStoredOutput(triggerExecution))).isTrue();
        assertThat(fixture.getRecordedStarts())
            .extracting(RecordedStart::jobId)
            .containsExactlyInAnyOrderElementsOf(jobIds);
    }

    @Test
    void testEmptyOutput() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, List.of());

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        assertCompleted(triggerExecution, List.of());
        assertThat(fixture.getJobIds()).isEmpty();
        assertThat(fixture.countRows("trigger_delivery")).isZero();

        assertThat(createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, List.of("first"))).isTrue();
        assertThat(fixture.getJobIds()).hasSize(1);
    }

    @Test
    void testEmptyOutputKeepsTheRunsCreatedAfterItsFirstLookup() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution emptyTriggerExecution = fixture.createMessage(triggerExecution, List.of());

        FileEntry emptyOutputFileEntry = emptyTriggerExecution.getOutput();
        FileEntry outputFileEntry = triggerExecution.getOutput();

        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();

            try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
                Future<Boolean> createFuture = executorService.submit(
                    () -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID));

                assertThat(createFuture.get(20, TimeUnit.SECONDS)).isTrue();
            }

            return result;
        })
            .doCallRealMethod()
            .when(triggerDeliveryService)
            .fetchTriggerDelivery(any(), any());

        boolean created = triggerDeliveryFacade.createJobs(emptyTriggerExecution, DELIVERY_ID);

        assertCompleted(triggerExecution, List.of(getOnlyJobId()));
        assertThat(getStoredOutput(triggerExecution)).isEqualTo(outputFileEntry);
        assertThat(created).isFalse();
        assertThat(fixture.isOutputFilePresent(outputFileEntry)).isTrue();
        assertThat(fixture.isOutputFilePresent(emptyOutputFileEntry)).isFalse();
    }

    @Test
    void testNullOutput() {
        assertThat(createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, null)).isTrue();

        Job job = jobService.getJob(getOnlyJobId());

        Map<String, ?> inputs = job.getInputs();

        assertThat(inputs.get("trigger_1")).isEqualTo(Map.of());
    }

    @Test
    void testCreateJobsInsideATransactionIsRefused() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(
            () -> transactionTemplate.execute(
                status -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)))
                    .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void testFailTriggerExecutionAfterItsRunsWereCreated() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS);

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        List<Long> jobIds = fixture.getJobIds();

        assertThat(triggerDeliveryFacade.failTriggerExecution(createFailure(triggerExecution), DELIVERY_ID)).isFalse();

        assertCompleted(triggerExecution, jobIds);
    }

    @Test
    void testFailTriggerExecutionOfAnotherExecution() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution failedTriggerExecution = createFailure(
            fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT));

        List<Long> failedJobIds = fixture.getJobIds();

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        assertThat(triggerDeliveryFacade.failTriggerExecution(failedTriggerExecution, DELIVERY_ID)).isTrue();

        TriggerExecution storedTriggerExecution = fixture.getStoredTriggerExecution(failedTriggerExecution);

        assertThat(storedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.FAILED);
        assertThat(storedTriggerExecution.getJobIds()).isEqualTo(failedJobIds);
        assertCompleted(triggerExecution, triggerExecution.getJobIds());
    }

    @Test
    void testFailTriggerExecutionWaitsForTheTransactionThatCreatesItsRuns() throws Exception {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution failedTriggerExecution = createFailure(triggerExecution);

        CountDownLatch updatedCountDownLatch = new CountDownLatch(1);
        CountDownLatch releaseCountDownLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();

            updatedCountDownLatch.countDown();

            assertThat(releaseCountDownLatch.await(20, TimeUnit.SECONDS)).isTrue();

            return result;
        })
            .doCallRealMethod()
            .when(triggerExecutionService)
            .update(any());

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Boolean> createFuture = executorService.submit(
                () -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID));

            Future<Boolean> failFuture;

            try {
                assertThat(updatedCountDownLatch.await(20, TimeUnit.SECONDS)).isTrue();

                failFuture = executorService.submit(
                    () -> triggerDeliveryFacade.failTriggerExecution(failedTriggerExecution, DELIVERY_ID));

                PostgreSQLLockUtils.awaitBlockedTransaction(jdbcTemplate, "trigger_execution");
            } finally {
                releaseCountDownLatch.countDown();
            }

            assertThat(createFuture.get(20, TimeUnit.SECONDS)).isTrue();
            assertThat(failFuture.get(20, TimeUnit.SECONDS)).isFalse();
        }

        assertRealRunIsLinked(triggerExecution);
    }

    @Test
    void testFailTriggerExecutionBeforeTheRunsAreLinked() throws Exception {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);
        TriggerExecution failedTriggerExecution = createFailure(triggerExecution);

        CountDownLatch createdCountDownLatch = new CountDownLatch(1);
        CountDownLatch releaseCountDownLatch = new CountDownLatch(1);

        doAnswer(invocation -> {
            createdCountDownLatch.countDown();

            assertThat(releaseCountDownLatch.await(20, TimeUnit.SECONDS)).isTrue();

            return invocation.callRealMethod();
        })
            .doCallRealMethod()
            .when(triggerExecutionService)
            .update(any());

        try (ExecutorService executorService = Executors.newFixedThreadPool(1)) {
            Future<Boolean> createFuture = executorService.submit(
                () -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID));

            try {
                assertThat(createdCountDownLatch.await(20, TimeUnit.SECONDS)).isTrue();
                assertThat(triggerDeliveryFacade.failTriggerExecution(failedTriggerExecution, DELIVERY_ID)).isTrue();
            } finally {
                releaseCountDownLatch.countDown();
            }

            assertThat(createFuture.get(20, TimeUnit.SECONDS)).isTrue();
        }

        assertRealRunIsLinked(triggerExecution);
    }

    @Test
    void testRepeatStartsCreatedRuns() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        long jobId = getOnlyJobId();

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        assertThat(getOnlyJobId()).isEqualTo(jobId);
        assertThat(fixture.getRecordedStarts())
            .containsExactly(new RecordedStart(jobId, true), new RecordedStart(jobId, true));

        jobService.setStatusToStarted(jobId);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();
        assertThat(fixture.getRecordedStarts()).hasSize(2);
    }

    @Test
    void testRepeatedDeliveryRestartsItsFailedRunEachTimeItFailed() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        long jobId = getOnlyJobId();

        failJob(jobId, Map.of(MetadataConstants.RESTARTED_BY, "jane@example.com"));

        assertThat(triggerDeliveryFacade.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isTrue();
        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();
        assertThat(fixture.getRecordedRestartJobIds()).isEmpty();

        TriggerExecution repeatedTriggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        assertThat(triggerDeliveryFacade.createJobs(repeatedTriggerExecution, DELIVERY_ID)).isFalse();

        Job restartedJob = jobService.getJob(getOnlyJobId());

        assertThat(restartedJob.getStatus()).isEqualTo(Job.Status.STARTED);
        assertThat(restartedJob.getMetadata(MetadataConstants.RESTARTED_BY)).isEqualTo("jane@example.com");
        assertThat(fixture.getRecordedRestartJobIds()).containsExactly(jobId);
        assertThat(triggerDeliveryFacade.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isFalse();
        assertCompleted(repeatedTriggerExecution, List.of());

        failJob(jobId, Map.of());

        assertThat(
            triggerDeliveryFacade.createJobs(
                fixture.createMessage(repeatedTriggerExecution, OUTPUT), DELIVERY_ID)).isFalse();
        assertThat(fixture.getRecordedRestartJobIds()).containsExactly(jobId);

        assertThat(createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, OUTPUT)).isFalse();
        assertThat(fixture.getRecordedRestartJobIds()).containsExactly(jobId, jobId);
    }

    @RepeatedTest(5)
    void testRepeatedDeliveriesAtTheSameTimeRestartOneFailedRunOnce() throws Exception {
        createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, THREE_ITEMS);

        List<Long> jobIds = fixture.getJobIds();

        long failedJobId = jobIds.get(1);

        failJob(failedJobId, Map.of());

        List<TriggerExecution> triggerExecutions = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            triggerExecutions.add(fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, THREE_ITEMS));
        }

        assertThat(fixture.createJobsConcurrently(triggerExecutions, DELIVERY_ID)).containsOnly(false);

        assertThat(fixture.getJobIds()).isEqualTo(jobIds);
        assertThat(fixture.getRecordedRestartJobIds()).containsExactly(failedJobId);

        for (TriggerExecution triggerExecution : triggerExecutions) {
            assertCompleted(triggerExecution, List.of());
        }
    }

    @Test
    void testDeletedRun() {
        TriggerExecution triggerExecution = fixture.createTriggerExecution(WORKFLOW_EXECUTION_ID, OUTPUT);

        triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID);

        long jobId = getOnlyJobId();

        triggerExecutionService.deleteJobTriggerExecution(jobId);

        jdbcTemplate.update("DELETE FROM principal_job");

        jobFacade.deleteJob(jobId);

        assertThat(createJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID, OUTPUT)).isFalse();
        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        assertThat(fixture.getJobIds()).isEmpty();
        assertThat(fixture.getRecordedStarts()).hasSize(1);
    }

    private void assertCompleted(TriggerExecution triggerExecution, List<Long> jobIds) {
        TriggerExecution storedTriggerExecution = fixture.getStoredTriggerExecution(triggerExecution);

        assertThat(storedTriggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
        assertThat(storedTriggerExecution.getJobIds()).containsExactlyInAnyOrderElementsOf(jobIds);
    }

    private void assertRealRunIsLinked(TriggerExecution triggerExecution) {
        List<RecordedStart> recordedStarts = fixture.getRecordedStarts();

        assertThat(recordedStarts).hasSize(1);

        RecordedStart recordedStart = recordedStarts.getFirst();

        assertCompleted(triggerExecution, List.of(recordedStart.jobId()));

        Job job = jobService.getJob(recordedStart.jobId());

        assertThat(job.getStatus()).isEqualTo(Job.Status.CREATED);
    }

    private TriggerExecution createFailure(TriggerExecution triggerExecution) {
        Job job = principalJobFacade.createSyncJob(
            new JobParametersDTO("workflow-1"), WORKFLOW_EXECUTION_ID.getJobPrincipalId(), PlatformType.AUTOMATION);

        job.setStatus(Job.Status.FAILED);

        job = jobService.update(job);

        TriggerExecution failedTriggerExecution = fixture.createMessage(triggerExecution, null);

        failedTriggerExecution.addJobId(Objects.requireNonNull(job.getId()));
        failedTriggerExecution.setStatus(TriggerExecution.Status.FAILED);

        return failedTriggerExecution;
    }

    private void failJob(long jobId, Map<String, Object> metadata) {
        Job job = jobService.getJob(jobId);

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.putAll(metadata);

        job.setMetadata(jobMetadata);

        if (job.getStartDate() == null) {
            job.setStartDate(Instant.parse("2026-01-01T10:00:00Z"));
        }

        job.setStatus(Job.Status.FAILED);

        jobService.update(job);
    }

    private boolean createJobs(WorkflowExecutionId workflowExecutionId, String deliveryId, Object output) {
        return triggerDeliveryFacade.createJobs(
            fixture.createTriggerExecution(workflowExecutionId, output), deliveryId);
    }

    private long getOnlyJobId() {
        List<Long> jobIds = fixture.getJobIds();

        assertThat(jobIds).hasSize(1);

        return jobIds.getFirst();
    }

    private FileEntry getStoredOutput(TriggerExecution triggerExecution) {
        TriggerExecution storedTriggerExecution = fixture.getStoredTriggerExecution(triggerExecution);

        return storedTriggerExecution.getOutput();
    }

    private static boolean isSecondItem(InvocationOnMock invocation) {
        Map<String, ?> context = invocation.getArgument(2);

        return "second".equals(context.get("trigger_1"));
    }

    private static FileEntry storeContextValue(InvocationOnMock invocation, List<FileEntry> contextFileEntries)
        throws Throwable {

        FileEntry fileEntry = (FileEntry) invocation.callRealMethod();

        contextFileEntries.add(fileEntry);

        return fileEntry;
    }
}
