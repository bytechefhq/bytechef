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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.JobRestartGuard;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.dao.DuplicateKeyException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TriggerDeliveryFacadeTest {

    private static final String DELIVERY_ID = "delivery-1\nforged log line";
    private static final FileEntry OUTPUT = new FileEntry("11.json", "file:/11.json");
    private static final long TRIGGER_EXECUTION_ID = 11;
    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 1, "workflow-uuid", "trigger_1");
    private static final Logger log = (Logger) LoggerFactory.getLogger(TriggerDeliveryFacadeImpl.class);

    private final JobFacade jobFacade = mock(JobFacade.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final JobRestartGuard jobRestartGuard = mock(JobRestartGuard.class);
    private final JobService jobService = mock(JobService.class);
    private final JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);
    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();
    private final TriggerDeliveryJobFacade triggerDeliveryJobFacade = mock(TriggerDeliveryJobFacade.class);
    private final TriggerDeliveryService triggerDeliveryService = mock(TriggerDeliveryService.class);
    private final TriggerExecution triggerExecution = TriggerExecution.builder()
        .id(TRIGGER_EXECUTION_ID)
        .output(OUTPUT)
        .status(TriggerExecution.Status.STARTED)
        .workflowExecutionId(WORKFLOW_EXECUTION_ID)
        .workflowTrigger(new WorkflowTrigger(Map.of("name", "trigger_1", "type", "webhook/v1/autoRespond")))
        .build();
    private final TriggerExecutionService triggerExecutionService = mock(TriggerExecutionService.class);
    private final TriggerFileStorage triggerFileStorage = mock(TriggerFileStorage.class);

    private TriggerDeliveryFacade triggerDeliveryFacade;

    @BeforeEach
    void beforeEach() {
        when(jobPrincipalAccessor.getType()).thenReturn(PlatformType.AUTOMATION);
        when(jobPrincipalAccessor.getWorkflowId(1, "workflow-uuid")).thenReturn("workflow-1");
        doReturn(Map.of("region", "eu"))
            .when(jobPrincipalAccessor)
            .getInputMap(1, "workflow-uuid");
        doReturn(Map.of("projectVersion", 3))
            .when(jobPrincipalAccessor)
            .getMetadataMap(1);
        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.empty());
        when(triggerFileStorage.readTriggerExecutionOutput(OUTPUT)).thenReturn(List.of("first", "second"));

        when(triggerDeliveryJobFacade.updateUnlessJobsCreated(any(), any())).thenReturn(true);

        when(jobPrincipalAccessor.isWorkflowEnabled(1, "workflow-uuid")).thenReturn(true);
        when(jobRestartGuard.fetchRefusalReason(any(), any())).thenReturn(Optional.empty());

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("jobRestartGuard", jobRestartGuard));

        ObjectProvider<JobRestartGuard> jobRestartGuardProvider = beanFactory.getBeanProvider(JobRestartGuard.class);

        triggerDeliveryFacade = new TriggerDeliveryFacadeImpl(
            jobFacade, new JobPrincipalAccessorRegistry(List.of(jobPrincipalAccessor)), jobRestartGuardProvider,
            jobResumeFacade, jobService, triggerDeliveryJobFacade, triggerDeliveryService, triggerExecutionService,
            triggerFileStorage);

        listAppender.start();
        log.addAppender(listAppender);
        log.setLevel(Level.DEBUG);
    }

    @AfterEach
    void afterEach() {
        log.setLevel(null);
        log.detachAppender(listAppender);
    }

    @Test
    void testCreateJobsPassesTheParametersOfEachRun() {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any())).thenReturn(List.of(1L, 2L));

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        verify(triggerDeliveryJobFacade).createJobs(
            triggerExecution, DELIVERY_ID, List.of(createJobParameters("first"), createJobParameters("second")));
        verify(jobFacade).startCreatedJob(1);
        verify(jobFacade).startCreatedJob(2);
    }

    @Test
    void testCreateJobsKeepsTheRunsWhenAStartFails() {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any())).thenReturn(List.of(1L, 2L, 3L));
        doThrow(new IllegalStateException("broker is down"))
            .when(jobFacade)
            .startCreatedJob(1);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        verify(jobFacade).startCreatedJob(2);
        verify(jobFacade).startCreatedJob(3);
        verify(triggerDeliveryJobFacade, times(1)).createJobs(any(), any(), any());
    }

    @Test
    void testCreateJobsTriesThreeTimes() {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenThrow(new IllegalStateException("first"))
            .thenThrow(new IllegalStateException("second"))
            .thenReturn(List.of(1L));

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();

        verify(triggerDeliveryJobFacade, times(3)).createJobs(any(), any(), any());
        verify(jobFacade).startCreatedJob(1);

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.WARN, Level.WARN);
        assertNothingLoggedFromOutside();
    }

    @Test
    void testCreateJobsThrowsTheExceptionOfTheThirdTryAndLeavesNoTraceOfIt() {
        IllegalStateException thirdException = new IllegalStateException("third");

        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenAnswer(invocation -> failAfterChanges(new IllegalStateException("first")))
            .thenAnswer(invocation -> failAfterChanges(new IllegalStateException("second")))
            .thenAnswer(invocation -> failAfterChanges(thirdException));

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .isSameAs(thirdException);

        verify(triggerDeliveryJobFacade, times(3)).createJobs(any(), any(), any());
        verifyNoInteractions(jobFacade);

        assertThat(triggerExecution.getJobIds()).isEmpty();
        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.STARTED);
        assertThat(triggerExecution.getOutput()).isEqualTo(OUTPUT);
    }

    @Test
    void testCreateJobsGivesEachTryTheUnchangedTriggerExecution() {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenAnswer(invocation -> failAfterChanges(new IllegalStateException("first")))
            .thenAnswer(invocation -> {
                assertThat(triggerExecution.getJobIds()).isEmpty();
                assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.STARTED);

                return List.of(1L);
            });

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
    }

    @Test
    void testCreateJobsGoesOnWhenTheRowCannotBeReadAfterAFailedTry() {
        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.empty())
            .thenThrow(new IllegalStateException("database is down"))
            .thenReturn(Optional.empty());
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenThrow(new IllegalStateException("first"))
            .thenReturn(List.of(1L));

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isTrue();
    }

    @Test
    void testCreateJobsNeverShowsTheDeliveryIdOfAConflict() {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenThrow(new DuplicateKeyException("Key (" + DELIVERY_ID + ") already exists"));

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasNoCause()
            .hasMessageContaining(String.valueOf(TRIGGER_EXECUTION_ID))
            .hasMessageNotContaining("delivery-1");

        assertNothingLoggedFromOutside();
    }

    @ParameterizedTest
    @MethodSource("conflicts")
    void testCreateJobsNamesTheConstraintOfAConflict(String message, String expectedConstraint) {
        when(triggerDeliveryJobFacade.createJobs(any(), any(), any()))
            .thenThrow(new DuplicateKeyException("SQL [INSERT INTO \"job\"]", new SQLException(message)));

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .hasNoCause()
            .hasMessageContaining(expectedConstraint)
            .hasMessageNotContaining("delivery-1");

        assertNothingLoggedFromOutside();
    }

    @Test
    void testCreateJobsLeavesNoTraceOfAFailedUpdateOfARepeat() {
        IllegalStateException updateException = new IllegalStateException("database is down");

        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(12)));
        failUpdate(updateException);

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .isSameAs(updateException);

        assertUnchanged();
    }

    @Test
    void testCreateJobsLeavesNoTraceOfAFailedUpdateWithoutRuns() {
        IllegalStateException updateException = new IllegalStateException("database is down");

        when(triggerFileStorage.readTriggerExecutionOutput(OUTPUT)).thenReturn(List.of());
        failUpdate(updateException);

        assertThatThrownBy(() -> triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID))
            .isSameAs(updateException);

        assertUnchanged();
    }

    @Test
    void testCreateJobsFinishesAnEmptyOutputWhoseRunsWereCreatedMeanwhileAsARepeat() {
        when(triggerFileStorage.readTriggerExecutionOutput(OUTPUT)).thenReturn(List.of());
        when(triggerDeliveryJobFacade.updateUnlessJobsCreated(any(), any())).thenReturn(false);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(triggerFileStorage).deleteTriggerExecutionOutput(OUTPUT);

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.DEBUG);
        assertNothingLoggedFromOutside();
    }

    @Test
    void testCreateJobsDeletesTheOutputOfARepeatWhoseExecutionWasDeleted() {
        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(TRIGGER_EXECUTION_ID)));
        when(triggerExecutionService.getTriggerExecutions(List.of(TRIGGER_EXECUTION_ID))).thenReturn(List.of());

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(triggerFileStorage).deleteTriggerExecutionOutput(OUTPUT);
        verifyNoInteractions(jobFacade);
    }

    @Test
    void testCreateJobsDoesNotReadTheOutputOfARepeat() {
        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(12)));

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(triggerFileStorage, never()).readTriggerExecutionOutput(any());
        verify(triggerFileStorage).deleteTriggerExecutionOutput(OUTPUT);
        verify(triggerDeliveryJobFacade, never()).createJobs(any(), any(), any());

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.DEBUG);
        assertNothingLoggedFromOutside();
    }

    @Test
    void testCreateJobsFinishesARepeatWhoseFileCannotBeDeleted() {
        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(12)));
        doThrow(new IllegalStateException("storage is down"))
            .when(triggerFileStorage)
            .deleteTriggerExecutionOutput(OUTPUT);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(triggerDeliveryJobFacade).updateUnlessJobsCreated(triggerExecution, DELIVERY_ID);

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.DEBUG, Level.WARN);
    }

    @Test
    void testRepeatedDeliveryRestartsOnlyTheFailedRuns() {
        Job failedJob = stubRuns(Job.Status.COMPLETED, Job.Status.FAILED, Job.Status.STOPPED);

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(jobResumeFacade).restartFailedJobKeepingRestarter(2, failedJob.getStartDate());
        verifyNoMoreInteractions(jobResumeFacade);
        verify(triggerDeliveryJobFacade).updateUnlessJobsCreated(triggerExecution, DELIVERY_ID);
        assertNothingLoggedFromOutside();
    }

    @Test
    void testRepeatedDeliveryRestartsTheOtherRunsWhenOneFailsToRestart() {
        stubRuns(Job.Status.FAILED, Job.Status.FAILED, Job.Status.FAILED);

        doThrow(new JobRestartRejectedException(1, JobRestartRejectedException.Reason.PAYMENT_REQUIRED))
            .when(jobResumeFacade)
            .restartFailedJobKeepingRestarter(eq(1L), any());
        doThrow(new IllegalStateException("database is down"))
            .when(jobResumeFacade)
            .restartFailedJobKeepingRestarter(eq(2L), any());

        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verify(jobResumeFacade).restartFailedJobKeepingRestarter(eq(3L), any());
        verify(triggerDeliveryJobFacade).updateUnlessJobsCreated(triggerExecution, DELIVERY_ID);

        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getLevel)
            .containsExactly(Level.DEBUG, Level.INFO, Level.ERROR, Level.INFO);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, mode = EnumSource.Mode.EXCLUDE, names = "FAILED")
    void testRepeatedDeliveryDoesNotRestartARunThatDidNotFail(Job.Status status) {
        stubRuns(status);

        assertRepeatRestartsNothing();
    }

    @Test
    void testRepeatedDeliveryDoesNotRestartARunTheGuardRefuses() {
        stubRuns(Job.Status.FAILED);

        when(jobRestartGuard.fetchRefusalReason(any(), eq(WORKFLOW_EXECUTION_ID)))
            .thenReturn(Optional.of("CONNECTION_INVALID"));

        assertRepeatRestartsNothing();
    }

    @Test
    void testRepeatedDeliveryDoesNotRestartARunOfADisabledWorkflow() {
        stubRuns(Job.Status.FAILED);

        when(jobPrincipalAccessor.isWorkflowEnabled(1, "workflow-uuid")).thenReturn(false);

        assertRepeatRestartsNothing();
    }

    @Test
    void testRepeatedDeliveryWithAnEmptyOutputRestartsNothing() {
        stubRuns(Job.Status.FAILED);

        when(triggerFileStorage.readTriggerExecutionOutput(OUTPUT)).thenReturn(List.of());

        assertRepeatRestartsNothing();
    }

    @Test
    void testRepeatedDeliveryWhoseExecutionIsAlreadyCompletedRestartsNothing() {
        stubRuns(Job.Status.FAILED);

        TriggerExecution completedTriggerExecution = TriggerExecution.builder()
            .id(TRIGGER_EXECUTION_ID)
            .status(TriggerExecution.Status.COMPLETED)
            .build();

        when(triggerExecutionService.getTriggerExecutions(List.of(TRIGGER_EXECUTION_ID)))
            .thenReturn(List.of(completedTriggerExecution));

        assertRepeatRestartsNothing();
    }

    @Test
    void testHasFailedJobs() {
        assertThat(triggerDeliveryFacade.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isFalse();

        stubRuns(Job.Status.COMPLETED, Job.Status.STARTED, Job.Status.STOPPED);

        assertThat(triggerDeliveryFacade.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isFalse();

        stubRuns(Job.Status.COMPLETED, Job.Status.FAILED);

        assertThat(triggerDeliveryFacade.hasFailedJobs(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isTrue();
    }

    @Test
    void testFetchTriggerExecutionId() {
        assertThat(triggerDeliveryFacade.fetchTriggerExecutionId(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).isEmpty();

        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(12)));

        assertThat(triggerDeliveryFacade.fetchTriggerExecutionId(WORKFLOW_EXECUTION_ID, DELIVERY_ID)).hasValue(12);
    }

    private void assertNothingLoggedFromOutside() {
        assertThat(listAppender.list)
            .extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(message -> message.contains("delivery-1") || message.contains("first"));
        assertThat(listAppender.list)
            .extracting(loggingEvent -> ThrowableProxyUtil.asString(loggingEvent.getThrowableProxy()))
            .noneMatch(stackTrace -> stackTrace.contains("delivery-1"));
    }

    private void assertRepeatRestartsNothing() {
        assertThat(triggerDeliveryFacade.createJobs(triggerExecution, DELIVERY_ID)).isFalse();

        verifyNoInteractions(jobResumeFacade);
        verify(triggerDeliveryJobFacade).updateUnlessJobsCreated(triggerExecution, DELIVERY_ID);
    }

    private void assertUnchanged() {
        verify(triggerFileStorage, never()).deleteTriggerExecutionOutput(any());

        assertThat(triggerExecution.getJobIds()).isEmpty();
        assertThat(triggerExecution.getOutput()).isEqualTo(OUTPUT);
        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.STARTED);
    }

    private static Stream<Arguments> conflicts() {
        return Stream.of(
            arguments(
                "ERROR: duplicate key value violates unique constraint \"uk_trigger_delivery\"\n  Detail: Key " +
                    "(delivery_id)=(" + DELIVERY_ID + ") already exists.",
                "uk_trigger_delivery"),
            arguments(
                "Unique index or primary key violation: \"PUBLIC.UK_JOB_INDEX_2 ON PUBLIC.JOB(ID NULLS FIRST) VALUES " +
                    "( /* 1 */ '" + DELIVERY_ID + "' )\"",
                "PUBLIC.UK_JOB_INDEX_2"),
            arguments("Key (\"" + DELIVERY_ID + "\") already exists", "unknown"),
            arguments("no quotes\n\"" + DELIVERY_ID + "\"", "unknown"));
    }

    private static JobParametersDTO createJobParameters(String triggerOutput) {
        return new JobParametersDTO(
            "workflow-1",
            Map.of("region", "eu", "trigger_1", triggerOutput, JobInputConstants.TRIGGER_NAME_INPUT, "trigger_1"),
            Map.of("projectVersion", 3));
    }

    private static TriggerDelivery createTriggerDelivery(long triggerExecutionId) {
        return new TriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID, triggerExecutionId, Instant.now());
    }

    private Job stubRuns(Job.Status... statuses) {
        Job failedJob = null;
        List<Long> jobIds = new ArrayList<>();

        for (Job.Status status : statuses) {
            long jobId = jobIds.size() + 1L;

            Job job = new Job(jobId);

            job.setStartDate(Instant.ofEpochSecond(jobId));
            job.setStatus(status);

            when(jobService.fetchJob(jobId)).thenReturn(Optional.of(job));

            jobIds.add(jobId);

            if (status == Job.Status.FAILED) {
                failedJob = job;
            }
        }

        TriggerExecution createdTriggerExecution = TriggerExecution.builder()
            .id(12L)
            .status(TriggerExecution.Status.COMPLETED)
            .build();

        createdTriggerExecution.setJobIds(jobIds);

        when(triggerDeliveryService.fetchTriggerDelivery(WORKFLOW_EXECUTION_ID, DELIVERY_ID))
            .thenReturn(Optional.of(createTriggerDelivery(12)));
        when(triggerExecutionService.getTriggerExecutions(List.of(12L)))
            .thenReturn(List.of(createdTriggerExecution));

        return failedJob;
    }

    private void failUpdate(RuntimeException exception) {
        doThrow(exception)
            .when(triggerDeliveryJobFacade)
            .updateUnlessJobsCreated(any(), any());
        doThrow(exception)
            .when(triggerExecutionService)
            .update(any());
    }

    private List<Long> failAfterChanges(RuntimeException exception) {
        triggerExecution.setJobIds(List.of(98L, 99L));
        triggerExecution.setStatus(TriggerExecution.Status.COMPLETED);

        throw exception;
    }
}
