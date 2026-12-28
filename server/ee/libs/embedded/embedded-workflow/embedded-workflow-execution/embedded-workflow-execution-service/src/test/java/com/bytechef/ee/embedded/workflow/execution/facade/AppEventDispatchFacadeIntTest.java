/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.TaskCoordinator;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.job.JobExecutor;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.instance.accessor.IntegrationJobPrincipalAccessor;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.CommitResponseLosingBeanPostProcessor;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.RecordedStart;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestConfiguration.RecordingMessageBroker;
import com.bytechef.ee.embedded.workflow.execution.config.AppEventDispatchIntTestFixture;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.job.AppEventDispatchJob;
import com.bytechef.ee.embedded.workflow.execution.remote.client.facade.RemoteAppEventDispatchFacadeClient;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.AppEventDispatchProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.AppEventDispatchRemoteServiceGrpcServer;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.util.PostgreSQLLockUtils;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppEventDispatchIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true",
        "spring.liquibase.contexts=configuration,execution,user"
    })
@Import(PostgreSQLContainerConfiguration.class)
class AppEventDispatchFacadeIntTest {

    private static final long APP_EVENT_ID = 1;
    private static final long CONNECTED_USER_ID = 1;
    private static final String KEY = "key-1";
    private static final Map<String, Object> PAYLOAD = Map.of(
        "customer", Map.of("id", 5, "name", "Ada"), "orderId", 17);
    private static final AppEventDispatchResultDTO PAYLOAD_CONFLICT = new AppEventDispatchResultDTO(true, List.of());
    private static final AppEventDispatchResultDTO SUCCESS = new AppEventDispatchResultDTO(false, List.of());

    @Autowired
    private AppEventDispatchFacade appEventDispatchFacade;

    @Autowired
    private AppEventDispatchService appEventDispatchService;

    @Autowired
    private AppEventRequestService appEventRequestService;

    @Autowired
    private CommitResponseLosingBeanPostProcessor commitResponseLosingBeanPostProcessor;

    @Autowired
    private ContextService contextService;

    @Autowired
    private Evaluator evaluator;

    @Autowired
    private AppEventDispatchIntTestFixture fixture;

    @MockitoSpyBean
    private IntegrationJobPrincipalAccessor integrationJobPrincipalAccessor;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private JobService jobService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PrincipalJobFacade principalJobFacade;

    @Autowired
    private RecordingMessageBroker recordingMessageBroker;

    @Autowired
    private TaskExecutionService taskExecutionService;

    @MockitoSpyBean
    private TaskFileStorage taskFileStorage;

    @MockitoSpyBean
    private TriggerExecutionService triggerExecutionService;

    @MockitoSpyBean
    private TriggerFileStorage triggerFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @AfterEach
    void afterEach() {
        fixture.clear();
    }

    @Test
    void testDispatchCreatesAndStartsJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        doReturn(Map.of("projectVersion", 3))
            .when(integrationJobPrincipalAccessor)
            .getMetadataMap(workflowExecutionId.getJobPrincipalId());

        assertThat(AopUtils.isAopProxy(jobService)).isTrue();
        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.getJob(jobId);

        Map<String, Object> expectedInputs = Map.of(
            "region", "eu", "trigger_1", PAYLOAD, JobInputConstants.TRIGGER_NAME_INPUT, "trigger_1");

        assertThat(job.getStatus()).isEqualTo(Job.Status.CREATED);
        assertThat(job.getInputs()).isEqualTo(expectedInputs);
        assertThat(job.getMetadata()).isEqualTo(Map.of("projectVersion", 3));

        FileEntry contextFileEntry = contextService.peek(jobId, Context.Classname.JOB);

        assertThat(taskFileStorage.readContextValue(contextFileEntry)).isEqualTo(expectedInputs);

        TriggerExecution triggerExecution = triggerExecutionService.fetchJobTriggerExecution(jobId)
            .orElseThrow();

        assertThat(triggerExecution.getStatus()).isEqualTo(TriggerExecution.Status.COMPLETED);
        assertThat(triggerExecution.getStartDate()).isNotNull();
        assertThat(triggerExecution.getEndDate()).isNotNull();
        assertThat(triggerExecution.getJobIds()).containsExactly(jobId);
        assertThat(triggerExecution.getName()).isEqualTo("trigger_1");
        assertThat(triggerExecution.getParameters()
            .get("region")).isEqualTo("eu");
        assertThat(triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput())).isEqualTo(PAYLOAD);

        assertThat(recordingMessageBroker.getCreatedStatusJobIds()).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));
    }

    @Test
    void testDispatchAgainIgnoresStartedJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        jobService.setStatusToStarted(jobId);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).hasSize(1);
    }

    @Test
    void testDispatchAgainStartsCreatedJobAgain() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);
        assertThat(recordingMessageBroker.getCreatedStatusJobIds()).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts())
            .containsExactly(new RecordedStart(jobId, true), new RecordedStart(jobId, true));
    }

    @Test
    void testRepeatedStartEventRunsTaskOnce() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriberWithTask();

        dispatch(workflowExecutionId);
        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        List<RecordedStart> recordedStarts = recordingMessageBroker.getRecordedStarts();

        assertThat(recordedStarts)
            .containsExactly(new RecordedStart(jobId, true), new RecordedStart(jobId, true));

        List<TaskExecution> dispatchedTaskExecutions = new ArrayList<>();

        TaskCoordinator taskCoordinator = createTaskCoordinator(dispatchedTaskExecutions);

        for (RecordedStart recordedStart : recordedStarts) {
            taskCoordinator.onStartJobEvent(new StartJobEvent(recordedStart.jobId()));
        }

        assertThat(dispatchedTaskExecutions)
            .singleElement()
            .satisfies(taskExecution -> assertThat(taskExecution.getParameters()).isEqualTo(
                Map.of("customerName", "Ada", "orderId", 17)));
        assertThat(taskExecutionService.getJobTaskExecutions(jobId)).hasSize(1);
    }

    @Test
    void testDispatchAgainKeepsKeyForRetentionAfterItsLastUse() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        jobService.setStatusToStarted(fixture.getOnlyJobId(workflowExecutionId));

        Instant now = Instant.now();
        Timestamp firstUsedTimestamp = Timestamp.from(now.minus(Duration.ofHours(25)));

        jdbcTemplate.update(
            "UPDATE app_event_request SET created_date = ?, last_used_date = ?", firstUsedTimestamp,
            firstUsedTimestamp);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(now.minus(Duration.ofHours(24))))
            .isZero();
        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(1);
    }

    @Test
    void testUpdateLastUsedDateOfDeletedRequest() {
        assertThat(appEventRequestService.updateLastUsedDate(Long.MAX_VALUE, Instant.now())).isFalse();
    }

    @Test
    void testCreateDispatchOutsideTransactionIsRefused() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        assertThatThrownBy(() -> appEventDispatchService.create(1, workflowExecutionId, 1))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void testDispatchAgainIgnoresCancelledJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.setStatusToStopped(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.CANCELLED);
        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).hasSize(1);
    }

    @Test
    void testDispatchAgainIgnoresDeletedJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        triggerExecutionService.deleteJobTriggerExecution(jobId);

        jdbcTemplate.update("DELETE FROM principal_job");

        jobFacade.deleteJob(jobId);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.countRows("job")).isZero();
        assertThat(recordingMessageBroker.getRecordedStarts()).hasSize(1);
    }

    @Test
    void testDispatchAgainStartsJobWhoseStartEventWasLost() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        recordingMessageBroker.setStartJobEventsLost(true);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.getJob(jobId);

        assertThat(job.getStatus()).isEqualTo(Job.Status.CREATED);
        assertThat(recordingMessageBroker.getRecordedStarts()).isEmpty();

        recordingMessageBroker.setStartJobEventsLost(false);

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));
    }

    @Test
    void testDispatchLeavesNothingOfFailedSubscriberAndRetriesOnlyThatOne() {
        WorkflowExecutionId failingWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        List<FileEntry> contextFileEntries = recordContextFileEntries();
        List<FileEntry> outputFileEntries = recordOutputFileEntries();

        doThrow(new IllegalStateException("update failed"))
            .doCallRealMethod()
            .when(triggerExecutionService)
            .update(any());

        assertThat(dispatch(failingWorkflowExecutionId, workflowExecutionId))
            .isEqualTo(new AppEventDispatchResultDTO(false, List.of(failingWorkflowExecutionId)));

        assertThat(fixture.getJobIds(failingWorkflowExecutionId)).isEmpty();

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        for (String tableName : List.of("app_event_dispatch", "context", "job", "trigger_execution")) {
            assertThat(fixture.countRows(tableName)).isEqualTo(1);
        }

        assertThat(contextFileEntries).hasSize(2);
        assertThat(outputFileEntries).hasSize(2);

        verify(taskFileStorage, times(1)).deleteContextValue(any());
        verify(taskFileStorage).deleteContextValue(contextFileEntries.getFirst());
        verify(triggerFileStorage, times(1)).deleteTriggerExecutionOutput(any());
        verify(triggerFileStorage).deleteTriggerExecutionOutput(outputFileEntries.getFirst());

        assertThat(recordingMessageBroker.getCreatedStatusJobIds()).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));

        jobService.setStatusToStarted(jobId);

        assertThat(dispatch(failingWorkflowExecutionId, workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);

        long retriedJobId = fixture.getOnlyJobId(failingWorkflowExecutionId);

        assertThat(recordingMessageBroker.getRecordedStarts())
            .containsExactly(new RecordedStart(jobId, true), new RecordedStart(retriedJobId, true));
    }

    @Test
    void testDispatchKeepsFilesWhenCommitOutcomeIsUnknown() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        doAnswer(invocationOnMock -> {
            commitResponseLosingBeanPostProcessor.loseNextCommitResponse();

            return invocationOnMock.callRealMethod();
        })
            .doCallRealMethod()
            .when(triggerFileStorage)
            .storeTriggerExecutionOutput(anyLong(), any());

        assertThat(dispatch(workflowExecutionId))
            .isEqualTo(new AppEventDispatchResultDTO(false, List.of(workflowExecutionId)));

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        assertThat(platformTransactionManager.getClass()).isEqualTo(JdbcTransactionManager.class);

        verify(taskFileStorage, never()).deleteContextValue(any());
        verify(triggerFileStorage, never()).deleteTriggerExecutionOutput(any());

        assertThat(dispatch(workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).containsExactly(jobId);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));
    }

    @Test
    void testDispatchInsideTransactionIsRefused() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        assertThatThrownBy(() -> transactionTemplate.execute(transactionStatus -> dispatch(workflowExecutionId)))
            .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(fixture.countRows("app_event_request")).isZero();
    }

    @Test
    void testDispatchRefusesOtherPayloadForSameKey() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId otherWorkflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        assertThat(dispatch(KEY, Map.of("orderId", 18), workflowExecutionId, otherWorkflowExecutionId))
            .isEqualTo(PAYLOAD_CONFLICT);

        assertThat(fixture.countRows("job")).isEqualTo(1);
        assertThat(recordingMessageBroker.getRecordedStarts()).hasSize(1);
    }

    @Test
    void testDispatchDistinguishesIntegerFromDecimal() {
        assertThat(dispatch(KEY, Map.of("amount", 1))).isEqualTo(SUCCESS);
        assertThat(dispatch(KEY, Map.of("amount", 1.0))).isEqualTo(PAYLOAD_CONFLICT);
    }

    @Test
    void testDispatchAcceptsSamePayloadWithOtherKeyOrder() {
        Map<String, Object> customer = new LinkedHashMap<>();

        customer.put("id", 5);
        customer.put("name", null);

        Map<String, Object> payload = new LinkedHashMap<>();

        payload.put("customers", List.of(customer));
        payload.put("orderId", 17);

        Map<String, Object> reorderedCustomer = new LinkedHashMap<>();

        reorderedCustomer.put("name", null);
        reorderedCustomer.put("id", 5);

        Map<String, Object> reorderedPayload = new LinkedHashMap<>();

        reorderedPayload.put("orderId", 17);
        reorderedPayload.put("customers", List.of(reorderedCustomer));

        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        assertThat(dispatch(KEY, payload, workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(dispatch(KEY, reorderedPayload, workflowExecutionId)).isEqualTo(SUCCESS);
        assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(1);
    }

    @Test
    void testDispatchOverGrpcAcceptsPayloadOfDirectDispatch() throws Exception {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        String json = """
            {"orderId":17,"customerId":9007199254740993,"reference":123456789012345678901234567890,\
            "total":10.50,"whole":1.0,"small":1e-7,"note":null,"options":{},"items":[{"sku":"b","count":2},null]}""";

        assertThat(dispatch(KEY, JsonUtils.read(json), workflowExecutionId)).isEqualTo(SUCCESS);

        try (InProcessGrpc inProcessGrpc = new InProcessGrpc(
            new AppEventDispatchRemoteServiceGrpcServer(
                appEventDispatchFacade, new AppEventDispatchProtoMapper(objectMapper)),
            List.of(), List.of())) {

            RemoteAppEventDispatchFacadeClient remoteAppEventDispatchFacadeClient =
                new RemoteAppEventDispatchFacadeClient(
                    new ApplicationProperties(), new FixedGrpcChannels(inProcessGrpc.channel()), objectMapper);

            AppEventDispatchRequestDTO appEventDispatchRequestDTO = new AppEventDispatchRequestDTO(
                CONNECTED_USER_ID, APP_EVENT_ID, KEY, JsonUtils.read(json), List.of(workflowExecutionId));

            assertThat(remoteAppEventDispatchFacadeClient.dispatch(appEventDispatchRequestDTO)).isEqualTo(SUCCESS);
            assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(1);

            AppEventDispatchRequestDTO otherAppEventDispatchRequestDTO = new AppEventDispatchRequestDTO(
                CONNECTED_USER_ID, APP_EVENT_ID, KEY, JsonUtils.read(json.replace("1.0", "1")),
                List.of(workflowExecutionId));

            assertThat(remoteAppEventDispatchFacadeClient.dispatch(otherAppEventDispatchRequestDTO))
                .isEqualTo(PAYLOAD_CONFLICT);
        }
    }

    @Test
    void testDispatchRefusesNullPayload() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        assertThatThrownBy(() -> dispatch(KEY, null, workflowExecutionId))
            .isInstanceOf(NullPointerException.class)
            .hasMessage("payload");

        assertThat(fixture.countRows("app_event_request")).isZero();
        assertThat(fixture.countRows("job")).isZero();
    }

    @Test
    void testDispatchSeparatesConnectedUsersAndEvents() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId otherEventWorkflowExecutionId = fixture.createSubscriberOfEvent(2);

        List<WorkflowExecutionId> workflowExecutionIds = List.of(workflowExecutionId);

        for (AppEventDispatchRequestDTO appEventDispatchRequestDTO : List.of(
            new AppEventDispatchRequestDTO(1, 1, KEY, Map.of("orderId", 1), workflowExecutionIds),
            new AppEventDispatchRequestDTO(2, 1, KEY, Map.of("orderId", 2), workflowExecutionIds),
            new AppEventDispatchRequestDTO(1, 2, KEY, Map.of("orderId", 3), List.of(otherEventWorkflowExecutionId)))) {

            assertThat(appEventDispatchFacade.dispatch(appEventDispatchRequestDTO)).isEqualTo(SUCCESS);
        }

        assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(2);
        assertThat(fixture.getJobIds(otherEventWorkflowExecutionId)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{'name': 'trigger_1', 'type': 'appEvent/v1/newEvent', 'parameters': {'appEventId': 2}}",
        "{'name': 'trigger_1', 'type': 'appEvent/v1/newEvent', 'parameters': {'appEventId': 1}, 'disabled': true}",
        "{'name': 'trigger_1', 'type': 'schedule/v1/everyMinute'}",
        "{'name': 'trigger_2', 'type': 'appEvent/v1/newEvent', 'parameters': {'appEventId': 1}}"
    })
    void testDispatchSkipsTriggerThatReleasedVersionDoesNotSubscribe(String trigger) {
        WorkflowExecutionId releasedWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        String definition = "{'label': 'Workflow', 'triggers': [" + trigger + "], 'tasks': []}";

        Workflow releasedWorkflow = workflowService.create(
            definition.replace('\'', '"'), Workflow.Format.JSON, Workflow.SourceType.JDBC);

        doReturn(releasedWorkflow.getId())
            .when(integrationJobPrincipalAccessor)
            .getWorkflowId(
                releasedWorkflowExecutionId.getJobPrincipalId(), releasedWorkflowExecutionId.getWorkflowUuid());

        assertThat(dispatch(releasedWorkflowExecutionId, workflowExecutionId)).isEqualTo(SUCCESS);

        assertThat(fixture.getJobIds(releasedWorkflowExecutionId)).isEmpty();

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        assertThat(fixture.countRows("app_event_dispatch")).isEqualTo(1);
        assertThat(recordingMessageBroker.getRecordedStarts()).containsExactly(new RecordedStart(jobId, true));
    }

    @Test
    void testDispatchWithoutSubscribersRecordsRequest() {
        assertThat(dispatch()).isEqualTo(SUCCESS);
        assertThat(fixture.countRows("app_event_request")).isEqualTo(1);
        assertThat(dispatch(KEY, Map.of("orderId", 18))).isEqualTo(PAYLOAD_CONFLICT);
    }

    @Test
    void testDispatchStartsOneJobForEachTriggerOfWorkflow() {
        List<WorkflowExecutionId> workflowExecutionIds = fixture.createSubscribers("trigger_1", "trigger_2");

        WorkflowExecutionId firstWorkflowExecutionId = workflowExecutionIds.getFirst();

        assertThat(dispatch(firstWorkflowExecutionId, workflowExecutionIds.getLast())).isEqualTo(SUCCESS);

        List<Long> jobIds = fixture.getJobIds(firstWorkflowExecutionId);

        assertThat(jobIds).hasSize(2);
        assertThat(jobService.getJobs(jobIds))
            .extracting(job -> MapUtils.getString(job.getInputs(), JobInputConstants.TRIGGER_NAME_INPUT))
            .containsExactlyInAnyOrder("trigger_1", "trigger_2");
    }

    @Test
    void testDispatchStartsOneJobForArrayPayload() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        List<Map<String, Integer>> payload = List.of(Map.of("orderId", 1), Map.of("orderId", 2));

        assertThat(dispatch(KEY, payload, workflowExecutionId)).isEqualTo(SUCCESS);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.getJob(jobId);

        Map<String, ?> inputs = job.getInputs();

        assertThat(inputs.get("trigger_1")).isEqualTo(payload);

        TriggerExecution triggerExecution = triggerExecutionService.fetchJobTriggerExecution(jobId)
            .orElseThrow();

        assertThat(triggerFileStorage.readTriggerExecutionOutput(triggerExecution.getOutput())).isEqualTo(payload);
    }

    @RepeatedTest(5)
    void testDispatchConcurrentlyStartsOneJobForEachSubscriber() throws Exception {
        List<WorkflowExecutionId> workflowExecutionIds = List.of(
            fixture.createSubscriber(), fixture.createSubscriber(), fixture.createSubscriber());

        List<AppEventDispatchResultDTO> appEventDispatchResultDTOs = fixture.dispatchConcurrently(
            Collections.nCopies(
                8,
                new AppEventDispatchRequestDTO(
                    CONNECTED_USER_ID, APP_EVENT_ID, KEY, PAYLOAD, workflowExecutionIds)));

        assertThat(appEventDispatchResultDTOs).hasSize(8)
            .containsOnly(SUCCESS);

        List<Long> jobIds = new ArrayList<>();

        for (WorkflowExecutionId workflowExecutionId : workflowExecutionIds) {
            jobIds.add(fixture.getOnlyJobId(workflowExecutionId));
        }

        assertThat(fixture.countRows("app_event_request")).isEqualTo(1);

        for (String tableName : List.of("app_event_dispatch", "context", "job", "trigger_execution")) {
            assertThat(fixture.countRows(tableName)).isEqualTo(3);
        }

        assertThat(recordingMessageBroker.getCreatedStatusJobIds()).containsExactlyInAnyOrderElementsOf(jobIds);
        assertThat(recordingMessageBroker.getRecordedStarts())
            .allMatch(RecordedStart::jobCommitted)
            .extracting(RecordedStart::jobId)
            .hasSameElementsAs(jobIds);
    }

    @RepeatedTest(5)
    void testDispatchConcurrentlyWithTwoPayloadsRefusesOneGroup() throws Exception {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        List<AppEventDispatchRequestDTO> appEventDispatchRequestDTOs = new ArrayList<>();

        for (int index = 0; index < 8; index++) {
            appEventDispatchRequestDTOs.add(
                new AppEventDispatchRequestDTO(
                    CONNECTED_USER_ID, APP_EVENT_ID, KEY, Map.of("orderId", index % 2),
                    List.of(workflowExecutionId)));
        }

        List<AppEventDispatchResultDTO> appEventDispatchResultDTOs = fixture.dispatchConcurrently(
            appEventDispatchRequestDTOs);

        AppEventDispatchResultDTO evenResultDTO = appEventDispatchResultDTOs.get(0);
        AppEventDispatchResultDTO oddResultDTO = appEventDispatchResultDTOs.get(1);

        assertThat(List.of(evenResultDTO, oddResultDTO)).containsExactlyInAnyOrder(SUCCESS, PAYLOAD_CONFLICT);

        for (int index = 0; index < 8; index++) {
            assertThat(appEventDispatchResultDTOs.get(index)).isEqualTo(index % 2 == 0 ? evenResultDTO : oddResultDTO);
        }

        assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(1);
    }

    @Test
    void testDispatchThatWaitsForOtherTransactionWritesNoFile() throws Exception {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        CountDownLatch outputStoredCountDownLatch = new CountDownLatch(1);
        CountDownLatch releaseCountDownLatch = new CountDownLatch(1);

        doAnswer(invocationOnMock -> {
            outputStoredCountDownLatch.countDown();

            assertThat(releaseCountDownLatch.await(30, TimeUnit.SECONDS)).isTrue();

            return invocationOnMock.callRealMethod();
        })
            .when(triggerFileStorage)
            .storeTriggerExecutionOutput(anyLong(), any());

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<AppEventDispatchResultDTO> firstFuture = executorService.submit(
                () -> dispatch(workflowExecutionId));

            assertThat(outputStoredCountDownLatch.await(30, TimeUnit.SECONDS)).isTrue();

            Future<AppEventDispatchResultDTO> secondFuture = executorService.submit(
                () -> dispatch(workflowExecutionId));

            try {
                PostgreSQLLockUtils.awaitBlockedTransaction(jdbcTemplate, "app_event_dispatch");
            } finally {
                releaseCountDownLatch.countDown();
            }

            assertThat(firstFuture.get(30, TimeUnit.SECONDS)).isEqualTo(SUCCESS);
            assertThat(secondFuture.get(30, TimeUnit.SECONDS)).isEqualTo(SUCCESS);
        }

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        assertThat(fixture.countRows("job")).isEqualTo(1);
        assertThat(recordingMessageBroker.getCreatedStatusJobIds()).containsExactly(jobId);

        verify(taskFileStorage, times(1)).storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());
        verify(taskFileStorage, never()).deleteContextValue(any());
        verify(triggerFileStorage, times(1)).storeTriggerExecutionOutput(anyLong(), any());
    }

    @Test
    void testUniqueViolationInJobCreatedCallbackReachesCallerAndLeavesNoJob() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        Job job = jobService.getJob(jobId);

        AppEventDispatch appEventDispatch = getAppEventDispatch(workflowExecutionId);

        clearInvocations(taskFileStorage);

        List<DuplicateKeyException> duplicateKeyExceptions = new ArrayList<>();

        assertThatThrownBy(
            () -> principalJobFacade.createJobWithoutStarting(
                new JobParametersDTO(job.getWorkflowId()), workflowExecutionId.getJobPrincipalId(),
                PlatformType.EMBEDDED,
                createdJobId -> {
                    try {
                        appEventDispatchService.create(
                            appEventDispatch.getAppEventRequestId(), workflowExecutionId, createdJobId);
                    } catch (DuplicateKeyException duplicateKeyException) {
                        duplicateKeyExceptions.add(duplicateKeyException);

                        throw duplicateKeyException;
                    }
                }))
                    .isInstanceOf(DuplicateKeyException.class)
                    .satisfies(throwable -> assertThat(duplicateKeyExceptions).containsExactly(
                        (DuplicateKeyException) throwable));

        assertThat(fixture.countRows("job")).isEqualTo(1);
        assertThat(fixture.countRows("principal_job")).isEqualTo(1);

        verify(taskFileStorage, never()).storeContextValue(anyLong(), any(), anyMap());
    }

    @Test
    void testGetDispatchesToStart() {
        WorkflowExecutionId newestWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId oldestWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId recentWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId startedWorkflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId cancelledWorkflowExecutionId = fixture.createSubscriber();

        dispatch(
            newestWorkflowExecutionId, oldestWorkflowExecutionId, recentWorkflowExecutionId, startedWorkflowExecutionId,
            cancelledWorkflowExecutionId);

        jobService.setStatusToStarted(fixture.getOnlyJobId(startedWorkflowExecutionId));
        jobService.setStatusToStopped(fixture.getOnlyJobId(cancelledWorkflowExecutionId));

        Instant now = Instant.now();

        updateStartRequestedDate(newestWorkflowExecutionId, now.minus(Duration.ofMinutes(5)));
        updateStartRequestedDate(oldestWorkflowExecutionId, now.minus(Duration.ofMinutes(10)));
        updateStartRequestedDate(startedWorkflowExecutionId, now.minus(Duration.ofMinutes(20)));
        updateStartRequestedDate(cancelledWorkflowExecutionId, now.minus(Duration.ofMinutes(20)));

        Instant startRequestedBefore = now.minus(Duration.ofMinutes(1));

        assertThat(appEventDispatchService.getDispatchesToStart(startRequestedBefore, 10))
            .extracting(AppEventDispatch::getJobId)
            .containsExactly(
                fixture.getOnlyJobId(oldestWorkflowExecutionId), fixture.getOnlyJobId(newestWorkflowExecutionId));
        assertThat(appEventDispatchService.getDispatchesToStart(startRequestedBefore, 1))
            .extracting(AppEventDispatch::getJobId)
            .containsExactly(fixture.getOnlyJobId(oldestWorkflowExecutionId));
    }

    @Test
    void testGetDispatchesToStartReachesAllStuckJobsInTwoPasses() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        recordingMessageBroker.setStartJobEventsLost(true);

        for (int index = 0; index < 150; index++) {
            dispatch("key-" + index, PAYLOAD, workflowExecutionId);
        }

        jdbcTemplate.update(
            "UPDATE app_event_dispatch SET start_requested_date = ?",
            Timestamp.from(Instant.now()
                .minus(Duration.ofHours(1))));

        List<AppEventDispatch> firstPass = appEventDispatchService.getDispatchesToStart(Instant.now(), 100);

        for (AppEventDispatch appEventDispatch : firstPass) {
            appEventDispatchService.updateStartRequestedDate(
                Objects.requireNonNull(appEventDispatch.getId()), Instant.now());
        }

        List<AppEventDispatch> secondPass = appEventDispatchService.getDispatchesToStart(
            Instant.now()
                .plusSeconds(1),
            100);

        assertThat(firstPass).hasSize(100);
        assertThat(secondPass).hasSize(100);

        Set<Long> jobIds = new HashSet<>();

        for (AppEventDispatch appEventDispatch : firstPass) {
            jobIds.add(appEventDispatch.getJobId());
        }

        for (AppEventDispatch appEventDispatch : secondPass) {
            jobIds.add(appEventDispatch.getJobId());
        }

        assertThat(jobIds).containsExactlyInAnyOrderElementsOf(fixture.getJobIds(workflowExecutionId));
    }

    @Test
    void testDeleteAppEventRequestsLastUsedBefore() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch("expired-key", PAYLOAD, workflowExecutionId);
        dispatch(KEY, PAYLOAD, workflowExecutionId);

        Instant now = Instant.now();

        jdbcTemplate.update(
            "UPDATE app_event_request SET last_used_date = ? WHERE idempotency_key = 'expired-key'",
            Timestamp.from(now.minus(Duration.ofHours(25))));

        for (long jobId : fixture.getJobIds(workflowExecutionId)) {
            jobService.setStatusToStarted(jobId);
        }

        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(now.minus(Duration.ofHours(24))))
            .isEqualTo(1);

        assertThat(appEventRequestService.fetchAppEventRequest(CONNECTED_USER_ID, APP_EVENT_ID, KEY)).isPresent();
        assertThat(fixture.countRows("app_event_request")).isEqualTo(1);
        assertThat(fixture.countRows("app_event_dispatch")).isEqualTo(1);
        assertThat(fixture.getJobIds(workflowExecutionId)).hasSize(2);
    }

    @Test
    void testDeleteAppEventRequestsLastUsedBeforeKeepsRequestUntilItsJobsLeaveCreated() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId otherWorkflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId, otherWorkflowExecutionId);

        Instant lastUsedBefore = Instant.now()
            .plusSeconds(1);

        jobService.setStatusToStarted(fixture.getOnlyJobId(workflowExecutionId));

        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(lastUsedBefore)).isZero();
        assertThat(fixture.countRows("app_event_dispatch")).isEqualTo(2);

        jobService.setStatusToStopped(fixture.getOnlyJobId(otherWorkflowExecutionId));

        assertThat(appEventRequestService.deleteAppEventRequestsLastUsedBefore(lastUsedBefore)).isEqualTo(1);
        assertThat(fixture.countRows("app_event_dispatch")).isZero();
    }

    @Test
    void testDeleteAppEventRequestsLastUsedBeforeDeletesRequestsWithoutJobs() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();

        dispatch(workflowExecutionId);
        dispatch("key-without-subscribers", PAYLOAD);

        long jobId = fixture.getOnlyJobId(workflowExecutionId);

        triggerExecutionService.deleteJobTriggerExecution(jobId);

        jdbcTemplate.update("DELETE FROM principal_job");

        jobFacade.deleteJob(jobId);

        assertThat(
            appEventRequestService.deleteAppEventRequestsLastUsedBefore(
                Instant.now()
                    .plusSeconds(1)))
                        .isEqualTo(2);
        assertThat(fixture.countRows("app_event_request")).isZero();
        assertThat(fixture.countRows("app_event_dispatch")).isZero();
    }

    @Test
    void testStartCreatedJobsStartsRunLeftInCreatedButNotCancelledOne() {
        WorkflowExecutionId workflowExecutionId = fixture.createSubscriber();
        WorkflowExecutionId cancelledWorkflowExecutionId = fixture.createSubscriber();

        recordingMessageBroker.setStartJobEventsLost(true);

        dispatch(workflowExecutionId, cancelledWorkflowExecutionId);

        recordingMessageBroker.setStartJobEventsLost(false);

        jobService.setStatusToStopped(fixture.getOnlyJobId(cancelledWorkflowExecutionId));

        Instant startRequestedDate = Instant.now()
            .minus(Duration.ofMinutes(5));

        updateStartRequestedDate(workflowExecutionId, startRequestedDate);
        updateStartRequestedDate(cancelledWorkflowExecutionId, startRequestedDate);

        createAppEventDispatchJob().startCreatedJobs();

        assertThat(recordingMessageBroker.getRecordedStarts())
            .containsExactly(new RecordedStart(fixture.getOnlyJobId(workflowExecutionId), true));
    }

    private AppEventDispatchJob createAppEventDispatchJob() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getEmbedded()
            .getAppEvent()
            .setIdempotencyKeyRetention(Duration.ofHours(24));

        return new AppEventDispatchJob(
            appEventDispatchService, appEventRequestService, applicationProperties, jobFacade,
            mock(TenantService.class));
    }

    private TaskCoordinator createTaskCoordinator(List<TaskExecution> dispatchedTaskExecutions) {
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

        TaskDispatcher<Task> taskDispatcher = task -> dispatchedTaskExecutions.add((TaskExecution) task);

        JobExecutor jobExecutor = new JobExecutor(
            contextService, evaluator, eventPublisher, jobService, taskDispatcher, taskExecutionService,
            taskFileStorage, workflowService);

        return new TaskCoordinator(
            List.of(), List.of(), eventPublisher, jobExecutor, jobService, mock(TaskCompletionHandler.class),
            taskDispatcher, taskExecutionService);
    }

    private AppEventDispatchResultDTO dispatch(WorkflowExecutionId... workflowExecutionIds) {
        return dispatch(KEY, PAYLOAD, workflowExecutionIds);
    }

    private AppEventDispatchResultDTO dispatch(
        String idempotencyKey, Object payload, WorkflowExecutionId... workflowExecutionIds) {

        return appEventDispatchFacade.dispatch(
            new AppEventDispatchRequestDTO(
                CONNECTED_USER_ID, APP_EVENT_ID, idempotencyKey, payload, List.of(workflowExecutionIds)));
    }

    private AppEventDispatch getAppEventDispatch(WorkflowExecutionId workflowExecutionId) {
        AppEventRequest appEventRequest = appEventRequestService
            .fetchAppEventRequest(CONNECTED_USER_ID, APP_EVENT_ID, KEY)
            .orElseThrow();

        return appEventDispatchService
            .fetchAppEventDispatch(Objects.requireNonNull(appEventRequest.getId()), workflowExecutionId)
            .orElseThrow();
    }

    private List<FileEntry> recordContextFileEntries() {
        List<FileEntry> fileEntries = new ArrayList<>();

        doAnswer(invocationOnMock -> {
            FileEntry fileEntry = (FileEntry) invocationOnMock.callRealMethod();

            fileEntries.add(fileEntry);

            return fileEntry;
        })
            .when(taskFileStorage)
            .storeContextValue(anyLong(), eq(Context.Classname.JOB), anyMap());

        return fileEntries;
    }

    private List<FileEntry> recordOutputFileEntries() {
        List<FileEntry> fileEntries = new ArrayList<>();

        doAnswer(invocationOnMock -> {
            FileEntry fileEntry = (FileEntry) invocationOnMock.callRealMethod();

            fileEntries.add(fileEntry);

            return fileEntry;
        })
            .when(triggerFileStorage)
            .storeTriggerExecutionOutput(anyLong(), any());

        return fileEntries;
    }

    private void updateStartRequestedDate(WorkflowExecutionId workflowExecutionId, Instant startRequestedDate) {
        AppEventDispatch appEventDispatch = getAppEventDispatch(workflowExecutionId);

        appEventDispatchService.updateStartRequestedDate(
            Objects.requireNonNull(appEventDispatch.getId()), startRequestedDate);
    }
}
