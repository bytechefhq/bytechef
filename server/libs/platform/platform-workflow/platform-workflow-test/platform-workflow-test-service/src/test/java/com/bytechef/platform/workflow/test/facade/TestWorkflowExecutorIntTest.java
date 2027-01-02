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

package com.bytechef.platform.workflow.test.facade;

import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.COMPONENT_NAME;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.COMPONENT_TITLE;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.FAILED_TASK_MESSAGE;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.STREAMED_CHUNK;
import static com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.createAwaitGatedJobSyncExecutor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.error.ExecutionError;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.repository.WorkflowNodeTestOutputRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationRepository;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.EvaluationProbe;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.SuspendTestCalls;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TaskGate;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.TaskGates;
import com.bytechef.platform.workflow.test.config.TestWorkflowExecutorIntTestConfiguration.WorkflowScopeDataStorage;
import com.bytechef.platform.workflow.test.dto.TriggerDataSource;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.exception.WorkflowTestErrorType;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = TestWorkflowExecutorIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.execution.agent.max-subflow-depth=3", "bytechef.workflow.repository.jdbc.enabled=true"
    })
class TestWorkflowExecutorIntTest {

    private static final long ENVIRONMENT_ID = 10L;
    private static final long TIMEOUT_SECONDS = 10;

    private final List<Long> pausedJobIds = new CopyOnWriteArrayList<>();

    @MockitoSpyBean
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private EditorTempFileStorage editorTempFileStorage;

    @Autowired
    private EvaluationProbe evaluationProbe;

    @Autowired
    private SuspendTestCalls suspendTestCalls;

    @Autowired
    private TaskGates taskGates;

    @Autowired
    private TestWorkflowExecutor testWorkflowExecutor;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowNodeTestOutputRepository workflowNodeTestOutputRepository;

    @Autowired
    private WorkflowNodeTestOutputService workflowNodeTestOutputService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowScopeDataStorage workflowScopeDataStorage;

    @Autowired
    private WorkflowTestConfigurationRepository workflowTestConfigurationRepository;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @MockitoBean
    private WorkflowVariablesResolver workflowVariablesResolver;

    @AfterEach
    void afterEach() {
        for (long pausedJobId : pausedJobIds) {
            getPausedTestRuns().discard(pausedJobId);
        }

        pausedJobIds.clear();

        SecurityContextHolder.clearContext();

        evaluationProbe.reset();
        suspendTestCalls.reset();
        taskGates.reset();
        workflowScopeDataStorage.reset();

        workflowNodeTestOutputRepository.deleteAll();
        workflowTestConfigurationRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(Objects.requireNonNull(workflow.getId()));
        }
    }

    @Test
    void executeSyncNoTriggersMergesInputsAndExecutesJob() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "echo",
                            "type": "testComponent/v1/echo",
                            "parameters": {"inValue": "${inKey}", "configurationValue": "${configurationKey}"}
                        }
                    ]
                }
                """);

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(
                ENVIRONMENT_ID, Map.of("configurationKey", "configurationValue"), workflowId,
                List.of(new WorkflowTestConfigurationConnection(42L, "connectionKey", "nodeA"))));

        Map<String, Object> inputs = new HashMap<>();

        inputs.put("inKey", "inValue");

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(workflowId, inputs, null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.workflowId()).isEqualTo(workflowId);
        assertThat(toObjectMap(jobDTO.inputs()))
            .containsEntry("inKey", "inValue")
            .containsEntry("configurationKey", "configurationValue");

        Map<String, ?> metadata = jobDTO.metadata();

        assertThat(metadata.get(MetadataConstants.CONNECTION_IDS))
            .isInstanceOfSatisfying(
                Map.class, connectionIds -> assertThat(connectionIds.get("nodeA"))
                    .isInstanceOfSatisfying(
                        Map.class, nodeConnectionIds -> assertThat(nodeConnectionIds.get("connectionKey"))
                            .isInstanceOfSatisfying(
                                Number.class, connectionId -> assertThat(connectionId.longValue()).isEqualTo(42L))));

        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> {
                assertThat(taskExecutionDTO.status()).isEqualTo(TaskExecution.Status.COMPLETED);
                assertThat(taskExecutionDTO.title()).isEqualTo(COMPONENT_TITLE);
                assertThat(taskExecutionDTO.output()).isEqualTo(
                    Map.of("inValue", "inValue", "configurationValue", "configurationValue"));
            });

        assertThat(result.triggerExecution()).isNull();
    }

    @Test
    void executeSyncSeedsWorkflowVariablesUnderVarsInput() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "echo",
                            "type": "testComponent/v1/echo",
                            "parameters": {"inValue": "${vars.region}"}
                        }
                    ]
                }
                """);

        when(workflowVariablesResolver.resolveForWorkflow(workflowId, ENVIRONMENT_ID))
            .thenReturn(Map.of("region", "eu-west-1"));

        WorkflowTestExecutionDTO result =
            testWorkflowExecutor.executeSync(workflowId, new HashMap<>(), null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(toObjectMap(jobDTO.inputs()))
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("region", "eu-west-1"));
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> assertThat(taskExecutionDTO.output())
                .isEqualTo(Map.of("inValue", "eu-west-1")));
    }

    @Test
    void executeSyncFailsWhenTheWorkflowVariablesCannotBeResolved() {
        String workflowId = createWorkflow("{\"tasks\": []}");

        when(workflowVariablesResolver.resolveForWorkflow(workflowId, ENVIRONMENT_ID))
            .thenThrow(new IllegalStateException("unreadable"));

        assertThatThrownBy(() -> testWorkflowExecutor.executeSync(workflowId, new HashMap<>(), null, ENVIRONMENT_ID))
            .hasMessage("unreadable");
    }

    @Test
    void executeSyncWithTriggerEmptyInputsBuildsTriggerDTOAndFlattensSampleForNonBatch() {
        String workflowId = createWorkflow(
            """
                {
                    "triggers": [{"name": "myTrigger", "type": "testComponent/v1/start"}],
                    "tasks": [
                        {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"x": "=myTrigger.x"}}
                    ]
                }
                """);

        workflowNodeTestOutputService.save(
            workflowId, "myTrigger", WorkflowNodeType.ofType(COMPONENT_NAME + "/v1/start"),
            new OutputResponse(
                new StringProperty(ComponentDsl.string("sample")), List.of(Map.of("x", 1), Map.of("y", 2))),
            false, ENVIRONMENT_ID);

        workflowTestConfigurationService.saveWorkflowTestConfiguration(
            new WorkflowTestConfiguration(ENVIRONMENT_ID, Map.of("foo", "bar"), workflowId, List.of()));

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(workflowId, Map.of(), null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(toObjectMap(jobDTO.inputs())).containsEntry("foo", "bar");
        assertThat(jobDTO.inputs()
            .get("myTrigger")).isEqualTo(Map.of("x", 1));
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> assertThat(taskExecutionDTO.output()).isEqualTo(Map.of("x", 1)));

        TriggerExecutionDTO triggerExecutionDTO = result.triggerExecution();

        assertThat(triggerExecutionDTO).isNotNull();
        assertThat(triggerExecutionDTO.title()).isEqualTo(COMPONENT_TITLE);
        assertThat(triggerExecutionDTO.input()).isEqualTo(Map.of("foo", "bar"));
    }

    @Test
    void executeSyncWithTriggerNameUsesSampleOutputOfNamedTrigger() {
        String workflowId = createWorkflow(getTwoTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "firstTrigger", Map.of("x", "first"));
        saveTriggerSampleOutput(workflowId, "secondTrigger", Map.of("x", "second"));

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(
            workflowId, Map.of(), "secondTrigger", ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(toObjectMap(jobDTO.inputs()))
            .containsEntry("secondTrigger", Map.of("x", "second"))
            .doesNotContainKey("firstTrigger");

        TriggerExecutionDTO triggerExecutionDTO = result.triggerExecution();

        assertThat(triggerExecutionDTO).isNotNull();

        WorkflowTrigger workflowTrigger = triggerExecutionDTO.workflowTrigger();

        assertThat(workflowTrigger.getName()).isEqualTo("secondTrigger");
    }

    @Test
    void executeSyncWithoutTriggerNameUsesFirstTrigger() {
        String workflowId = createWorkflow(getTwoTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "firstTrigger", Map.of("x", "first"));
        saveTriggerSampleOutput(workflowId, "secondTrigger", Map.of("x", "second"));

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(workflowId, Map.of(), null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(toObjectMap(jobDTO.inputs()))
            .containsEntry("firstTrigger", Map.of("x", "first"))
            .doesNotContainKey("secondTrigger");
    }

    @Test
    void executeSyncWithUnknownTriggerNameThrows() {
        String workflowId = createWorkflow(getTwoTriggerWorkflowDefinition());

        assertThatThrownBy(
            () -> testWorkflowExecutor.executeSync(workflowId, Map.of(), "missingTrigger", ENVIRONMENT_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missingTrigger");
    }

    @Test
    void executeAsyncWithTriggerNameSendsTriggerNameInStartEvent() {
        String workflowId = createWorkflow(getTwoTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "secondTrigger", Map.of("x", "second"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), "secondTrigger", ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(), key -> {});

        List<Map<String, Object>> startEvents = sseStreamBridge.getEvents("start");

        assertThat(startEvents).hasSize(1);

        Map<String, Object> startEvent = startEvents.getFirst();

        assertThat(startEvent.get("payload"))
            .isInstanceOfSatisfying(Map.class, payload -> assertThat(payload.get("triggerName")).isEqualTo(
                "secondTrigger"));
    }

    @Test
    void testDefaultTestRunSkipsDisabledTrigger() {
        String workflowId = createWorkflow(getDisabledFirstTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "secondTrigger", Map.of("x", "second"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(), key -> {});

        List<Map<String, Object>> startEvents = sseStreamBridge.getEvents("start");

        assertThat(startEvents).hasSize(1);

        assertThat(startEvents.getFirst()
            .get("payload"))
                .isInstanceOfSatisfying(Map.class, payload -> assertThat(payload.get("triggerName")).isEqualTo(
                    "secondTrigger"));
    }

    @Test
    void testExplicitTestRunOfDisabledTriggerAllowed() {
        String workflowId = createWorkflow(getDisabledFirstTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "firstTrigger", Map.of("x", "first"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), "firstTrigger", ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(), key -> {});

        List<Map<String, Object>> startEvents = sseStreamBridge.getEvents("start");

        assertThat(startEvents).hasSize(1);

        assertThat(startEvents.getFirst()
            .get("payload"))
                .isInstanceOfSatisfying(Map.class, payload -> assertThat(payload.get("triggerName")).isEqualTo(
                    "firstTrigger"));
    }

    @Test
    void executeAsyncSuccessfulExecutionFlow() {
        String workflowId = createWorkflow(getEchoWorkflowDefinition());

        AtomicReference<String> afterStartKey = new AtomicReference<>();
        AtomicReference<String> afterFutureKey = new AtomicReference<>();
        AtomicReference<String> whenCompleteKey = new AtomicReference<>();
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of("key", "value"), null, ENVIRONMENT_ID, afterStartKey::set, key -> sseStreamBridge,
            (key, future) -> {
                afterFutureKey.set(key);

                future.join();
            },
            whenCompleteKey::set);

        assertThat(afterStartKey.get())
            .isNotNull()
            .isEqualTo(afterFutureKey.get())
            .isEqualTo(whenCompleteKey.get());

        long jobId = getStartedJobId(sseStreamBridge);

        assertThat(afterStartKey.get()).isEqualTo(TenantCacheKeyUtils.getKey(jobId));

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames)
            .filteredOn(eventName -> eventName.equals("start") || eventName.equals("result"))
            .containsExactly("start", "result");

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.id()).isEqualTo(jobId);
        assertThat(toObjectMap(jobDTO.inputs())).containsEntry("key", "value");
        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void executeAsyncGenericExceptionSendsErrorEvent() throws InterruptedException {
        String workflowId = createWorkflow(getProbedBlockingWorkflowDefinition());

        AtomicReference<String> whenCompleteKey = new AtomicReference<>();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {}, key -> {
                whenCompleteKey.set(key);

                whenCompleteLatch.countDown();
            });

        TaskGate taskGate = taskGates.get("first");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        doThrow(new IllegalStateException("Execution failed"))
            .when(componentDefinitionService)
            .hasComponentDefinition(anyString(), any());

        taskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertThat(sseStreamBridge.getEventNames()).contains("start", "error")
            .doesNotContain("result");
        assertThat(sseStreamBridge.getEvents("error"))
            .singleElement()
            .satisfies(errorEvent -> assertThat(errorEvent.get("payload")).asString()
                .contains("Execution failed"));
        assertThat(whenCompleteKey.get()).isNotNull();
        assertThat(getJobStatuses(sseStreamBridge))
            .contains(Job.Status.COMPLETED.name())
            .doesNotContain(Job.Status.STOPPED.name());
        assertThat(taskGate.isInterrupted()).isFalse();
    }

    @Test
    void executeAsyncCallbackExecutionOrder() {
        String workflowId = createWorkflow(getEchoWorkflowDefinition());

        List<String> callbackOrder = new CopyOnWriteArrayList<>();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> callbackOrder.add("afterStart"),
            key -> {
                callbackOrder.add("sseStreamBridgeFactory");

                return new RecordingSseStreamBridge();
            },
            (key, future) -> {
                callbackOrder.add("afterFuture");

                future.join();

                callbackOrder.add("afterFutureComplete");
            },
            key -> callbackOrder.add("whenComplete"));

        assertThat(callbackOrder).containsExactly(
            "afterStart", "sseStreamBridgeFactory", "afterFuture", "afterFutureComplete", "whenComplete");
    }

    @Test
    void executeAsyncListenerRegistrationAndUnregistration() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/echo", "parameters": {"value": "first"}},
                        {"name": "streamer", "type": "testComponent/v1/stream"},
                        {"name": "failing", "type": "testComponent/v1/fail"}
                    ]
                }
                """);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(),
            key -> whenCompleteLatch.countDown());

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        assertThat(getTaskEventPayloads(sseStreamBridge, "task_started"))
            .extracting(payload -> payload.get("name"))
            .containsExactly("first", "streamer", "failing");
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_completed"))
            .extracting(payload -> payload.get("name"), payload -> payload.get("status"))
            .containsExactly(
                tuple("first", TaskExecution.Status.COMPLETED.name()),
                tuple("streamer", TaskExecution.Status.COMPLETED.name()));
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_failed"))
            .singleElement()
            .satisfies(payload -> {
                assertThat(payload.get("name")).isEqualTo("failing");
                assertThat(payload.get("status")).isEqualTo(TaskExecution.Status.FAILED.name());
                assertThat(payload.get("error")).asString()
                    .contains(FAILED_TASK_MESSAGE);
                assertThat(payload).containsKeys("taskExecutionId", "startDate", "endDate");
            });
        assertThat(sseStreamBridge.getPayloads())
            .contains(Map.of("chunk", STREAMED_CHUNK));
        assertThat(sseStreamBridge.getEvents("job_status"))
            .extracting(event -> event.get("payload"))
            .contains(Map.of("jobId", String.valueOf(jobId), "status", Job.Status.FAILED.name()));

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.getLast()).isEqualTo("result");

        List<Object> payloads = sseStreamBridge.getPayloads();

        int eventCount = payloads.size();

        assertThat(sseStreamBridge.awaitPayloadCount(eventCount + 1, 1500, TimeUnit.MILLISECONDS)).isFalse();
    }

    @Test
    void executeAsyncCreatesTheStreamBridgeBeforeTheFirstTaskStarts() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/block", "parameters": {"gate": "first"}}
                    ]
                }
                """);

        AtomicBoolean taskEnteredBeforeStreamBridge = new AtomicBoolean();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();
        TaskGate taskGate = taskGates.get("first");

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> {
                taskEnteredBeforeStreamBridge.set(awaitEntered(taskGate));

                return sseStreamBridge;
            }, (key, future) -> {}, key -> whenCompleteLatch.countDown());

        taskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(taskEnteredBeforeStreamBridge.get()).isFalse();
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_started"))
            .extracting(payload -> payload.get("name"))
            .containsExactly("first");
    }

    @Test
    void executeAsyncForwardsClusterElementCallEvents() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "agent", "type": "testComponent/v1/block", "parameters": {"gate": "agent"}}
                    ]
                }
                """);

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        CompletableFuture<Void> executeAsyncFuture = CompletableFuture.runAsync(
            () -> testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> future.join(), key -> {}));

        TaskGate taskGate = taskGates.get("agent");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("task_started"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        List<Map<String, Object>> taskStartedPayloads = getTaskEventPayloads(sseStreamBridge, "task_started");

        Map<String, Object> taskStartedPayload = taskStartedPayloads.getFirst();

        long taskExecutionId = Long.parseLong((String) taskStartedPayload.get("taskExecutionId"));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        try {
            ClusterElementCallRef clusterElementCallRef = clusterElementCallRecorder.callStarted(
                jobId, taskExecutionId, "httpClient_1", "httpClient", null, null, null);

            clusterElementCallRecorder.callFailed(jobId, taskExecutionId, clusterElementCallRef, "boom");

            assertThat(
                sseStreamBridge.awaitEvent(isEvent("cluster_element_failed"), TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .isTrue();

            taskGate.release();

            executeAsyncFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            clusterElementCallRecorder.callStarted(jobId, taskExecutionId, "slack_1", "slack", null, null, null);
        } finally {
            clusterElementCallRecorder.drain(taskExecutionId);
        }

        List<String> clusterElementEventNames = sseStreamBridge.getEventNames()
            .stream()
            .filter(eventName -> eventName.startsWith("cluster_element_"))
            .toList();

        assertThat(clusterElementEventNames).containsExactly("cluster_element_started", "cluster_element_failed");

        List<Map<String, Object>> startedPayloads = getTaskEventPayloads(sseStreamBridge, "cluster_element_started");

        Map<String, Object> startedPayload = startedPayloads.getFirst();

        assertThat(startedPayload).containsEntry("status", "STARTED")
            .doesNotContainKey("endDate")
            .doesNotContainKey("error");

        List<Map<String, Object>> failedPayloads = getTaskEventPayloads(sseStreamBridge, "cluster_element_failed");

        Map<String, Object> failedPayload = failedPayloads.getFirst();

        assertThat(failedPayload).containsEntry("name", "httpClient_1")
            .containsEntry("status", "FAILED")
            .containsEntry("error", "boom")
            .containsEntry("taskExecutionId", String.valueOf(taskExecutionId))
            .containsKey("startDate")
            .containsKey("endDate");
    }

    @Test
    void executeAsyncForwardsEachCallRecordWithCappedValues() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "agent", "type": "testComponent/v1/block", "parameters": {"gate": "agent"}}
                    ]
                }
                """);

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        CompletableFuture<Void> executeAsyncFuture = CompletableFuture.runAsync(
            () -> testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> future.join(), key -> {}));

        TaskGate taskGate = taskGates.get("agent");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("task_started"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        List<Map<String, Object>> taskStartedPayloads = getTaskEventPayloads(sseStreamBridge, "task_started");

        Map<String, Object> taskStartedPayload = taskStartedPayloads.getFirst();

        long taskExecutionId = Long.parseLong((String) taskStartedPayload.get("taskExecutionId"));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        try {
            ClusterElementCallRef clusterElementCallRef = clusterElementCallRecorder.callStarted(
                jobId, taskExecutionId, "agent_1", "tool", "search", "parent-1", "{\"q\":\"x\"}");

            clusterElementCallRecorder.callCompleted(jobId, taskExecutionId, clusterElementCallRef, "y".repeat(70_000));

            assertThat(
                sseStreamBridge.awaitEvent(isEvent("cluster_element_completed"), TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .isTrue();

            taskGate.release();

            executeAsyncFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            clusterElementCallRecorder.drain(taskExecutionId);
        }

        List<Map<String, Object>> startedPayloads = getTaskEventPayloads(sseStreamBridge, "cluster_element_started");
        List<Map<String, Object>> completedPayloads = getTaskEventPayloads(
            sseStreamBridge, "cluster_element_completed");

        Map<String, Object> startedPayload = startedPayloads.getFirst();
        Map<String, Object> completedPayload = completedPayloads.getFirst();

        assertThat(startedPayload).containsEntry("parentCallId", "parent-1")
            .containsEntry("componentName", "tool")
            .containsEntry("toolName", "search")
            .containsEntry("callStatus", "STARTED")
            .containsEntry("input", "{\"q\":\"x\"}")
            .doesNotContainKey("output");
        assertThat(completedPayload).containsEntry("callStatus", "COMPLETED")
            .containsEntry("callId", startedPayload.get("callId"));
        assertThat((String) completedPayload.get("output")).hasSize(
            ClusterElementCallRecord.MAX_VALUE_LENGTH + "\n... [truncated, 70000 characters]".length());
    }

    @Test
    void executeAsyncForwardsEachCallsOwnDatesAndError() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "agent", "type": "testComponent/v1/block", "parameters": {"gate": "agent"}}
                    ]
                }
                """);

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        CompletableFuture<Void> executeAsyncFuture = CompletableFuture.runAsync(
            () -> testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> future.join(), key -> {}));

        TaskGate taskGate = taskGates.get("agent");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("task_started"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        List<Map<String, Object>> taskStartedPayloads = getTaskEventPayloads(sseStreamBridge, "task_started");

        Map<String, Object> taskStartedPayload = taskStartedPayloads.getFirst();

        long taskExecutionId = Long.parseLong((String) taskStartedPayload.get("taskExecutionId"));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        try {
            ClusterElementCallRef firstClusterElementCallRef = clusterElementCallRecorder.callStarted(
                jobId, taskExecutionId, "agent_1", "tool", "search", null, "{\"q\":\"first\"}");

            clusterElementCallRecorder.callFailed(jobId, taskExecutionId, firstClusterElementCallRef, "first failed");

            TimeUnit.MILLISECONDS.sleep(20);

            ClusterElementCallRef secondClusterElementCallRef = clusterElementCallRecorder.callStarted(
                jobId, taskExecutionId, "agent_1", "tool", "search", null, "{\"q\":\"second\"}");

            clusterElementCallRecorder.callCompleted(jobId, taskExecutionId, secondClusterElementCallRef, "done");

            assertThat(
                sseStreamBridge.awaitEventCount(isClusterElementEvent(), 4, TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .isTrue();

            taskGate.release();

            executeAsyncFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            clusterElementCallRecorder.drain(taskExecutionId);
        }

        List<Map<String, Object>> clusterElementPayloads = getClusterElementEventPayloads(sseStreamBridge);

        assertThat(clusterElementPayloads).hasSize(4);

        Map<String, Object> firstStartedPayload = clusterElementPayloads.get(0);
        Map<String, Object> firstFailedPayload = clusterElementPayloads.get(1);
        Map<String, Object> secondStartedPayload = clusterElementPayloads.get(2);
        Map<String, Object> secondCompletedPayload = clusterElementPayloads.get(3);

        assertThat(firstFailedPayload).containsEntry("callError", "first failed")
            .containsKey("callEndDate")
            .doesNotContainKey("input");
        assertThat(secondStartedPayload.get("callStartDate"))
            .isNotEqualTo(firstStartedPayload.get("callStartDate"));
        assertThat(secondStartedPayload).doesNotContainKey("callEndDate")
            .doesNotContainKey("callError")
            .containsEntry("input", "{\"q\":\"second\"}");
        assertThat(secondCompletedPayload).containsEntry("callStartDate", secondStartedPayload.get("callStartDate"))
            .containsKey("callEndDate")
            .containsEntry("output", "done")
            .doesNotContainKey("callError")
            .doesNotContainKey("input");
    }

    @Test
    void executeAsyncForwardsOutcomeEventsUnderTheirOwnNames() throws Exception {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "agent", "type": "testComponent/v1/block", "parameters": {"gate": "agent"}}
                    ]
                }
                """);

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        CompletableFuture<Void> executeAsyncFuture = CompletableFuture.runAsync(
            () -> testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> future.join(), key -> {}));

        TaskGate taskGate = taskGates.get("agent");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("task_started"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        List<Map<String, Object>> taskStartedPayloads = getTaskEventPayloads(sseStreamBridge, "task_started");

        Map<String, Object> taskStartedPayload = taskStartedPayloads.getFirst();

        long taskExecutionId = Long.parseLong((String) taskStartedPayload.get("taskExecutionId"));

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();

        try {
            clusterElementCallRecorder.recordOutcome(
                jobId, taskExecutionId, "guardrails_1", "guardrails", null, ClusterElementCallRecord.Status.BLOCKED,
                "{\"side\":\"INPUT\",\"matchCount\":2}", null);
            clusterElementCallRecorder.recordOutcome(
                jobId, taskExecutionId, "guardrails_2", "guardrails", null, ClusterElementCallRecord.Status.REDACTED,
                "{\"side\":\"OUTPUT\",\"maskCount\":3}", null);
            clusterElementCallRecorder.recordOutcome(
                jobId, taskExecutionId, "guardrails_3", "guardrails", null, ClusterElementCallRecord.Status.WITHHELD,
                "{\"side\":\"OUTPUT\",\"reason\":\"unsafe\"}", null);

            assertThat(
                sseStreamBridge.awaitEvent(isEvent("cluster_element_withheld"), TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .isTrue();

            taskGate.release();

            executeAsyncFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            clusterElementCallRecorder.drain(taskExecutionId);
        }

        List<String> clusterElementEventNames = sseStreamBridge.getEventNames()
            .stream()
            .filter(eventName -> eventName.startsWith("cluster_element_"))
            .toList();

        assertThat(clusterElementEventNames)
            .containsExactly("cluster_element_blocked", "cluster_element_redacted", "cluster_element_withheld");

        List<Map<String, Object>> blockedPayloads = getTaskEventPayloads(sseStreamBridge, "cluster_element_blocked");
        List<Map<String, Object>> redactedPayloads = getTaskEventPayloads(
            sseStreamBridge, "cluster_element_redacted");
        List<Map<String, Object>> withheldPayloads = getTaskEventPayloads(
            sseStreamBridge, "cluster_element_withheld");

        assertThat(blockedPayloads.getFirst()).containsEntry("callStatus", "BLOCKED")
            .containsEntry("output", "{\"side\":\"INPUT\",\"matchCount\":2}");
        assertThat(redactedPayloads.getFirst()).containsEntry("callStatus", "REDACTED")
            .containsEntry("output", "{\"side\":\"OUTPUT\",\"maskCount\":3}");
        assertThat(withheldPayloads.getFirst()).containsEntry("callStatus", "WITHHELD")
            .containsEntry("output", "{\"side\":\"OUTPUT\",\"reason\":\"unsafe\"}");
    }

    @Test
    void executeAsyncSendsStartAndResultEvents() {
        String workflowId = createWorkflow(getEchoWorkflowDefinition());

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(),
            key -> {});

        List<Map<String, Object>> startEvents = sseStreamBridge.getEvents("start");

        assertThat(startEvents).hasSize(1);

        Map<String, Object> startEvent = startEvents.getFirst();

        Object startPayload = startEvent.get("payload");

        assertThat(startPayload).isInstanceOf(Map.class);

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(((Map<?, ?>) startPayload).get("jobId")).isEqualTo(String.valueOf(jobDTO.id()));

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.indexOf("start")).isLessThan(eventNames.indexOf("result"));
    }

    @Test
    void executeAsyncStreamsProgressSnapshotsBeforeResult() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/echo"},
                        {"name": "second", "type": "testComponent/v1/block", "parameters": {"gate": "second"}}
                    ]
                }
                """);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        TaskGate taskGate = taskGates.get("second");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("progress"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        assertThat(sseStreamBridge.getEvents("progress"))
            .first()
            .satisfies(progressEvent -> assertThat(progressEvent.get("payload"))
                .isInstanceOfSatisfying(
                    WorkflowTestExecutionDTO.class, snapshot -> {
                        JobDTO snapshotJobDTO = snapshot.job();

                        assertThat(snapshotJobDTO.id()).isEqualTo(jobId);
                        assertThat(snapshotJobDTO.status()).isEqualTo(Job.Status.STARTED);
                        assertThat(snapshotJobDTO.taskExecutions())
                            .extracting(TaskExecutionDTO::workflowTask)
                            .extracting(WorkflowTask::getName)
                            .containsExactly("first", "second");
                    }));

        taskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.getLast()).isEqualTo("result");
        assertThat(eventNames.stream()
            .filter(eventName -> eventName.equals("progress"))
            .count()).isEqualTo(1);
    }

    @Test
    void executeAsyncBuildsOneProgressSnapshotAtATime() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "first",
                            "type": "testComponent/v1/block",
                            "parameters": {"gate": "first", "probe": "=evaluationProbe()"}
                        },
                        {"name": "second", "type": "testComponent/v1/block", "parameters": {"gate": "second"}}
                    ]
                }
                """);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        TaskGate firstTaskGate = taskGates.get("first");

        assertThat(firstTaskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        evaluationProbe.armBlockingFirstCall();

        assertThat(evaluationProbe.awaitFirstCallEntered(5, TimeUnit.SECONDS)).isTrue();

        firstTaskGate.release();

        TaskGate secondTaskGate = taskGates.get("second");

        assertThat(secondTaskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(evaluationProbe.awaitOverlappingCall(1500, TimeUnit.MILLISECONDS)).isFalse();

        evaluationProbe.releaseFirstCall();

        assertThat(sseStreamBridge.awaitEventCount(isEvent("progress"), 2, 5, TimeUnit.SECONDS)).isTrue();
        assertThat(evaluationProbe.getArmedCalls()).isEqualTo(2);

        evaluationProbe.reset();

        secondTaskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void testRunKeepsTheTenantAndTheUserOfItsCaller() throws InterruptedException {
        setCurrentUser("caller");

        String workflowId = createWorkflow(getEchoWorkflowDefinition());
        AtomicReference<RunContext> runContextReference = new AtomicReference<>();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        JobSyncExecutor jobSyncExecutor = getJobSyncExecutor();

        ReflectionTestUtils.setField(
            testWorkflowExecutor, "jobSyncExecutor",
            createAwaitGatedJobSyncExecutor(
                jobSyncExecutor,
                () -> {
                    Thread thread = Thread.currentThread();

                    runContextReference.set(
                        new RunContext(
                            thread.getName(), TenantContext.getCurrentTenantId(),
                            SecurityUtils.fetchCurrentUserLogin()
                                .orElse(null)));
                }));

        try {
            TenantContext.runWithTenantId(
                "callerTenant",
                () -> testWorkflowExecutor.executeAsync(
                    workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                    (key, future) -> {}, key -> whenCompleteLatch.countDown()));

            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } finally {
            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }

        RunContext runContext = runContextReference.get();

        assertThat(runContext.threadName()).startsWith("test-run-");
        assertThat(runContext.tenantId()).isEqualTo("callerTenant");
        assertThat(runContext.userLogin()).isEqualTo("caller");

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testRunCompletesWhileMoreRunsWaitThanTheCommonPoolHasThreads() throws InterruptedException {
        String blockingWorkflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/block", "parameters": {"gate": "first"}}
                    ]
                }
                """);

        int waitingRunCount = ForkJoinPool.getCommonPoolParallelism() + 1;

        CountDownLatch waitingRunsLatch = new CountDownLatch(waitingRunCount);

        for (int index = 0; index < waitingRunCount; index++) {
            testWorkflowExecutor.executeAsync(
                blockingWorkflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> new RecordingSseStreamBridge(),
                (key, future) -> {}, key -> waitingRunsLatch.countDown());
        }

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            createWorkflow(getEchoWorkflowDefinition()), Map.of(), null, ENVIRONMENT_ID, key -> {},
            key -> sseStreamBridge, (key, future) -> {}, key -> whenCompleteLatch.countDown());

        boolean completed = whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        long waitingRuns = waitingRunsLatch.getCount();

        TaskGate taskGate = taskGates.get("first");

        taskGate.release();

        assertThat(waitingRunsLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitingRuns).isEqualTo(waitingRunCount);
        assertThat(completed).isTrue();

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testStop() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/block", "parameters": {"gate": "first"}}
                    ]
                }
                """);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        TaskGate taskGate = taskGates.get("first");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("start"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        testWorkflowExecutor.stop(jobId);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.id()).isEqualTo(jobId);
        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatuses(sseStreamBridge)).contains(Job.Status.STOPPED.name());
    }

    @Test
    void testRunReachingTheTimeLimitIsInterrupted() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"value": "echoed"}},
                        {"name": "first", "type": "testComponent/v1/block", "parameters": {"gate": "first"}}
                    ]
                }
                """);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();
        TaskGate taskGate = taskGates.get("first");

        JobSyncExecutor jobSyncExecutor = getJobSyncExecutor();

        JobSyncExecutor awaitGatedJobSyncExecutor = createAwaitGatedJobSyncExecutor(
            jobSyncExecutor, () -> await().until(taskGate::isEntered));

        ReflectionTestUtils.setField(awaitGatedJobSyncExecutor, "timeout", 1L);
        ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", awaitGatedJobSyncExecutor);

        try {
            testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> {}, key -> whenCompleteLatch.countDown());

            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } finally {
            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }

        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();

        WorkflowTestExecutionDTO result = getResult(sseStreamBridge);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.FAILED);

        ExecutionError executionError = jobDTO.error();

        assertThat(executionError.getMessage()).startsWith("The test run was stopped after");
        assertThat(jobDTO.taskExecutions()).hasSize(2);
        assertThat(getJobService().fetchJob(getStartedJobId(sseStreamBridge))).isEmpty();
    }

    @Test
    void executeAsyncCancelledFutureStopsJob() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "first", "type": "testComponent/v1/block", "parameters": {"gate": "first"}}
                    ]
                }
                """);

        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference = new AtomicReference<>();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> futureReference.set(future), key -> whenCompleteLatch.countDown());

        TaskGate taskGate = taskGates.get("first");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<WorkflowTestExecutionDTO> future = futureReference.get();

        future.cancel(true);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.getEventNames()).contains("error")
            .doesNotContain("result");
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
    }

    @Test
    void executeSyncReturnsConditionInputWhenFormulaInUntakenBranchFailsToEvaluate() {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "condition_1",
                            "type": "condition/v1",
                            "parameters": {
                                "rawExpression": true,
                                "expression": "=length(${dateOfInvoice}) eq 10",
                                "caseTrue": [
                                    {
                                        "name": "monthFolder",
                                        "type": "testComponent/v1/echo",
                                        "parameters": {"folderName": "=substring(${dateOfInvoice}, 5, 7)"}
                                    }
                                ],
                                "caseFalse": [
                                    {
                                        "name": "notRecognized",
                                        "type": "testComponent/v1/echo",
                                        "parameters": {"dateOfInvoice": "${dateOfInvoice}"}
                                    }
                                ]
                            }
                        }
                    ]
                }
                """);

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(
            workflowId, Map.of("dateOfInvoice", ""), null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.taskExecutions())
            .filteredOn(taskExecutionDTO -> "condition/v1".equals(taskExecutionDTO.type()))
            .singleElement()
            .satisfies(taskExecutionDTO -> {
                Map<String, ?> input = taskExecutionDTO.input();

                assertThat(input.get("expression")).isEqualTo(false);
                assertThat(input.get("caseTrue"))
                    .asString()
                    .contains("=substring(${dateOfInvoice}, 5, 7)");
            });
    }

    @Test
    @Timeout(120)
    void executeSyncRepeatedlyOverLoopedRecordsReleasesTaskContextsOfDeletedJobs() {
        String workflowId = createWorkflow(getRecordFilteringWorkflowDefinition());

        Map<String, Object> inputs = new HashMap<>();

        inputs.put("records", getDepositRecords(150));
        inputs.put("targetBank", "Podravska");

        for (int run = 1; run <= 4; run++) {
            WorkflowTestExecutionDTO result =
                testWorkflowExecutor.executeSync(workflowId, inputs, null, ENVIRONMENT_ID);

            JobDTO jobDTO = result.job();

            assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
            assertThat((List<?>) workflowScopeDataStorage.get("targetBank")).hasSize(run * 75);
        }
    }

    @Test
    @Timeout(120)
    void executeSyncOverLoopedRecordsSharesUnchangedContextValuesBetweenIterations() {
        String workflowId = createWorkflow(getRecordFilteringWorkflowDefinition());

        Map<String, Object> inputs = new HashMap<>();

        inputs.put("records", getDepositRecords(400));
        inputs.put("targetBank", "Podravska");

        WorkflowTestExecutionDTO result = testWorkflowExecutor.executeSync(workflowId, inputs, null, ENVIRONMENT_ID);

        JobDTO jobDTO = result.job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat((List<?>) workflowScopeDataStorage.get("targetBank")).hasSize(200);
    }

    private static List<Map<String, Object>> getDepositRecords(int count) {
        List<Map<String, Object>> records = new ArrayList<>();

        for (int index = 0; index < count; index++) {
            String institutionName = index % 2 == 0 ? "Podravska banka d.d." : "Zagrebacka banka d.d.";

            records.add(
                Map.ofEntries(
                    Map.entry("additionalFees", true),
                    Map.entry("currency", "CHF"),
                    Map.entry("externalReferenceCode", "a501fa1a-b0fe-f0c9-71ad-63dac018a9b" + index),
                    Map.entry("fees", List.of(Map.of("amount", 10, "name", "Account fee"))),
                    Map.entry("fixedInterestRate", 0.01),
                    Map.entry("id", 93615 + index),
                    Map.entry("institutionErc", "I-015"),
                    Map.entry("institutionName", institutionName),
                    Map.entry("name", ""),
                    Map.entry("settlementPeriod", 3),
                    Map.entry("typeErc", "DT-001"),
                    Map.entry("typeName", "Orocena stednja s jednokratnom uplatom")));
        }

        return records;
    }

    @Test
    void testExecuteSyncTimeLimitedReturnsCompletedRun() {
        String workflowId = createWorkflow(getEchoWorkflowDefinition());

        WorkflowTestRunDTO workflowTestRunDTO = testWorkflowExecutor.executeSync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(workflowTestRunDTO.timedOut()).isFalse();
        assertThat(workflowTestRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.NONE);

        WorkflowTestExecutionDTO workflowTestExecutionDTO = workflowTestRunDTO.workflowTestExecution();

        JobDTO jobDTO = workflowTestExecutionDTO.job();

        assertThat(jobDTO.id()).isEqualTo(workflowTestRunDTO.jobId());
        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.taskExecutions())
            .singleElement()
            .satisfies(taskExecutionDTO -> {
                assertThat(taskExecutionDTO.status()).isEqualTo(TaskExecution.Status.COMPLETED);
                assertThat(taskExecutionDTO.output()).isEqualTo(Map.of("value", "echoed"));
            });
    }

    @Test
    void testExecuteSyncTimeLimitedReportsTriggerDataSource() {
        String workflowId = createWorkflow(getSingleTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "myTrigger", Map.of("x", "sample"));

        WorkflowTestRunDTO sampleOutputRunDTO = testWorkflowExecutor.executeSync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(sampleOutputRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.SAMPLE_OUTPUT);
        assertThat(sampleOutputRunDTO.triggerOutput()).isEqualTo(Map.of("x", "sample"));
        assertThat(toObjectMap(getJobDTO(sampleOutputRunDTO).inputs())).containsEntry("myTrigger",
            Map.of("x", "sample"));

        WorkflowTestRunDTO inputsRunDTO = testWorkflowExecutor.executeSync(
            workflowId, Map.of("myTrigger", Map.of("x", "input")), null, ENVIRONMENT_ID, true);

        assertThat(inputsRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.INPUTS);
        assertThat(inputsRunDTO.triggerOutput()).isEqualTo(Map.of("x", "input"));
        assertThat(toObjectMap(getJobDTO(inputsRunDTO).inputs())).containsEntry("myTrigger", Map.of("x", "input"));

        String workflowWithoutSampleOutputId = createWorkflow(getSingleTriggerWorkflowDefinition());

        WorkflowTestRunDTO noneRunDTO = testWorkflowExecutor.executeSync(
            workflowWithoutSampleOutputId, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(noneRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.NONE);
        assertThat(noneRunDTO.triggerOutput()).isNull();
        assertThat(getJobDTO(noneRunDTO).status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testExecuteSyncTimeLimitedReportsTheFirstItemOfAListSampleOutputOfANonBatchTrigger() {
        String workflowId = createWorkflow(getSingleTriggerWorkflowDefinition());

        saveTriggerSampleOutput(workflowId, "myTrigger", List.of(Map.of("x", "first"), Map.of("x", "second")));

        WorkflowTestRunDTO workflowTestRunDTO = testWorkflowExecutor.executeSync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(workflowTestRunDTO.triggerDataSource()).isEqualTo(TriggerDataSource.SAMPLE_OUTPUT);
        assertThat(workflowTestRunDTO.triggerOutput()).isEqualTo(Map.of("x", "first"));
        assertThat(toObjectMap(getJobDTO(workflowTestRunDTO).inputs())).containsEntry("myTrigger",
            Map.of("x", "first"));
    }

    @Test
    void testExecuteSyncTimeLimitedRefusesNestedPausingStepWithoutSampleOutput() {
        String workflowId = createWorkflow(getNestedApprovalWorkflowDefinition());

        assertThatThrownBy(() -> testWorkflowExecutor.executeSync(workflowId, Map.of(), null, ENVIRONMENT_ID, true))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(WorkflowTestErrorType.PAUSING_STEP_WITHOUT_SAMPLE_OUTPUT.getErrorKey()))
            .hasMessageContaining("'approve' (approval/v1/requestApproval)");
    }

    @Test
    void testExecuteSyncTimeLimitedRunsPausingStepWithResumedSampleOutput() {
        String workflowId = createWorkflow(getNestedApprovalWorkflowDefinition());

        workflowNodeTestOutputService.save(
            workflowId, "approve", WorkflowNodeType.ofType("approval/v1/requestApproval"),
            new OutputResponse(
                new StringProperty(ComponentDsl.string("sample")),
                Map.of("resumed", true, "data", Map.of("approved", true))),
            false, ENVIRONMENT_ID);

        WorkflowTestRunDTO workflowTestRunDTO = testWorkflowExecutor.executeSync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, true);

        assertThat(workflowTestRunDTO.timedOut()).isFalse();
        assertThat(getJobDTO(workflowTestRunDTO).status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testPausableRunPausesAndForwardsTheInteraction() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.subList(eventNames.size() - 2, eventNames.size()))
            .containsExactly("approval_request", "suspended");
        assertThat(eventNames).doesNotContain("result", "error");

        Map<String, Object> approvalRequestPayload = getApprovalRequestPayloads(sseStreamBridge).getFirst();

        assertThat(approvalRequestPayload)
            .containsEntry("toolName", "sendEmail")
            .containsEntry("jobId", String.valueOf(jobId));
        assertThat(approvalRequestPayload.get("resumeId"))
            .isInstanceOfSatisfying(String.class, resumeId -> assertThat(resumeId).isNotBlank());

        Optional<Job> jobOptional = getJobService().fetchJob(jobId);

        assertThat(jobOptional).hasValueSatisfying(job -> assertThat(SuspendedJobs.isSuspended(job)).isTrue());
    }

    @Test
    void testPausableRunContinuesPastASuspendWithoutAnInteraction() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(false));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.getLast()).isEqualTo("result");
        assertThat(eventNames).doesNotContain("approval_request", "suspended", "error");

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("echo", Map.of("value", "echoed"));
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "callAiAgent", "subflow"
    })
    void testApprovalInACalledWorkflowPausesAndResumesTheRun(String taskDispatcherName) throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition(taskDispatcherName, childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        Map<String, Object> approvalRequestPayload = getApprovalRequestPayloads(sseStreamBridge).getFirst();

        assertThat(approvalRequestPayload)
            .containsEntry("jobId", String.valueOf(jobId))
            .containsEntry("toolName", "child")
            .containsEntry("workflowLabel", "Child workflow");

        JobResumeId jobResumeId = JobResumeId.parse(getResumeId(sseStreamBridge));

        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isPresent();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.id()).isEqualTo(jobId);
        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("call", Map.of("decision", Map.of("approved", true)))
            .containsEntry("echo", Map.of("value", "echoed"));
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isEmpty();
    }

    @Test
    void testApprovalInAWorkflowCalledByACalledWorkflowPausesAndResumesTheRun() throws InterruptedException {
        String grandchildWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Grandchild", "grandchild"));
        String childWorkflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", grandchildWorkflowId));
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst())
            .containsEntry("jobId", String.valueOf(jobId))
            .containsEntry("workflowLabel", "Grandchild");

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("echo", Map.of("value", "echoed"));
    }

    @Test
    void testTwoCalledWorkflowsInParallelPauseOneAfterTheOther() throws InterruptedException {
        String workflowId = createWorkflow(
            getParallelWorkflowDefinition(
                getCallTaskDefinition(
                    "callLeft", createWorkflow(getApprovalChildWorkflowDefinition("Left", "left"))),
                getCallTaskDefinition(
                    "callRight", createWorkflow(getApprovalChildWorkflowDefinition("Right", "right")))));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        String firstToolName = (String) getApprovalRequestPayloads(sseStreamBridge).getFirst()
            .get("toolName");

        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", firstToolName), firstResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(firstResumeSseStreamBridge);

        String secondToolName = (String) getApprovalRequestPayloads(firstResumeSseStreamBridge).getFirst()
            .get("toolName");

        assertThat(List.of(firstToolName, secondToolName)).containsExactlyInAnyOrder("left", "right");

        RecordingSseStreamBridge secondResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", secondToolName), secondResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(secondResumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("callLeft", Map.of("decision", Map.of("answered", "left")))
            .containsEntry("callRight", Map.of("decision", Map.of("answered", "right")));
    }

    @Test
    void testApprovalsInTheRunAndInACalledWorkflowPauseOneAfterTheOther() throws InterruptedException {
        String workflowId = createWorkflow(
            getParallelWorkflowDefinition(
                """
                    {
                        "name": "own",
                        "type": "suspendTest/v1/suspend",
                        "parameters": {"testRunInteraction": {"type": "approval_request", "toolName": "own"}}
                    }
                    """,
                getCallTaskDefinition(
                    "call", createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child")))));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        String firstToolName = (String) getApprovalRequestPayloads(sseStreamBridge).getFirst()
            .get("toolName");

        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", firstToolName), firstResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(firstResumeSseStreamBridge);

        String secondToolName = (String) getApprovalRequestPayloads(firstResumeSseStreamBridge).getFirst()
            .get("toolName");

        assertThat(List.of(firstToolName, secondToolName)).containsExactlyInAnyOrder("own", "child");

        RecordingSseStreamBridge secondResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", secondToolName), secondResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(secondResumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("own", Map.of("answered", "own"))
            .containsEntry("call", Map.of("decision", Map.of("answered", "child")));
    }

    @Test
    void testCalledWorkflowThatFailsAfterAResumeFailsTheRun() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "approve",
                            "type": "suspendTest/v1/suspend",
                            "parameters": {"testRunInteraction": {"type": "approval_request"}}
                        },
                        {"name": "fail", "type": "testComponent/v1/fail"}
                    ]
                }
                """);
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.FAILED);
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @Test
    void testStopWhileACalledWorkflowIsPausedEndsTheOtherBranchAndDeletesTheRun() throws InterruptedException {
        String workflowId = createWorkflow(
            getParallelWorkflowDefinition(
                """
                    {"name": "block", "type": "testComponent/v1/block", "parameters": {"gate": "branch"}}
                    """,
                getCallTaskDefinition(
                    "call", createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child")))));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("branch");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        JobService jobService = getJobService();

        List<Long> childJobIds = jobService.getChildJobIds(jobId);

        assertThat(childJobIds).hasSize(1);

        JobResumeId jobResumeId = JobResumeId.parse(getResumeId(sseStreamBridge));

        testWorkflowExecutor.stop(jobId);

        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(jobService.fetchJob(childJobIds.getFirst())).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isEmpty();
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
        assertThat(resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()))
            .isEqualTo(TestRunResumeOutcome.GONE);
    }

    @Test
    void testStopWhileACalledWorkflowIsPausedInterruptsTheWorkflowItCalls() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalNextToAWorkingCallWorkflowDefinition());

        assertStopInterruptsTheWorkingCalledWorkflow(
            createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId)));
    }

    @Test
    void testStopWhileTheRunIsPausedInterruptsAWorkingCalledWorkflow() throws InterruptedException {
        assertStopInterruptsTheWorkingCalledWorkflow(
            createWorkflow(getApprovalNextToAWorkingCallWorkflowDefinition()));
    }

    @Test
    void testStopInterruptsEveryWorkingBranchAndCalledWorkflow() throws InterruptedException {
        for (int run = 0; run < 5; run++) {
            String firstGate = "first" + run;
            String secondGate = "second" + run;
            String ownGate = "own" + run;

            String workflowId = createWorkflow(
                getForkJoinWorkflowDefinition(
                    getCallTaskDefinition("callFirst", createWorkflow(getBlockWorkflowDefinition(firstGate))),
                    getCallTaskDefinition("callSecond", createWorkflow(getBlockWorkflowDefinition(secondGate))),
                    getBlockTaskDefinition(ownGate)));

            CountDownLatch whenCompleteLatch = new CountDownLatch(1);
            RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

            testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
                key -> whenCompleteLatch.countDown());

            for (String gate : List.of(firstGate, secondGate, ownGate)) {
                TaskGate taskGate = taskGates.get(gate);

                assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            }

            testWorkflowExecutor.stop(getStartedJobId(sseStreamBridge));

            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            JobDTO jobDTO = getResult(sseStreamBridge).job();

            assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);

            for (String gate : List.of(firstGate, secondGate, ownGate)) {
                TaskGate taskGate = taskGates.get(gate);

                assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
            }
        }
    }

    @Test
    void testStopWhileACalledWorkflowIsPausedInterruptsItsOtherBranch() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getForkJoinWorkflowDefinition(getApprovalTaskDefinition("child"), getBlockTaskDefinition("working")));

        assertStopInterruptsTheWorkingCalledWorkflow(
            createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId)));
    }

    @Test
    void testStopWhileTheRunIsPausedInterruptsItsOtherBranch() throws InterruptedException {
        assertStopInterruptsTheWorkingCalledWorkflow(
            createWorkflow(
                getForkJoinWorkflowDefinition(getApprovalTaskDefinition("own"), getBlockTaskDefinition("working"))));
    }

    @Test
    void testStepStartedWhileACalledWorkflowPausesTheRunSendsNoLateEvent() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getApprovalTaskDefinition("own"),
                getBlockTaskDefinition("beforeCall") + ", " + getCallTaskDefinition("call", childWorkflowId)));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        TaskGate taskGate = taskGates.get("beforeCall");

        taskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> !jobService.getChildJobIds(jobId)
            .isEmpty())).isTrue();

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        CountDownLatch taskStartedLatch = new CountDownLatch(1);
        CountDownLatch taskStartedReleasedLatch = new CountDownLatch(1);
        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.resumeAsync(
            jobId, Map.of("answered", "own"),
            key -> {
                getJobSyncExecutor().addTaskStartedListener(
                    jobId,
                    event -> {
                        taskStartedLatch.countDown();

                        awaitLatch(whenCompleteLatch);

                        taskStartedReleasedLatch.countDown();
                    });

                return payload -> {
                    if (isEvent("approval_request").test(payload)) {
                        awaitLatch(taskStartedLatch);
                    }

                    firstResumeSseStreamBridge.onEvent(payload);
                };
            },
            (key, future) -> {}, key -> whenCompleteLatch.countDown());

        assertThat(taskStartedReleasedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        JobDTO jobDTO = resumeToResult(jobId, Map.of("answered", "child"));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertPaused(firstResumeSseStreamBridge);
    }

    @Test
    void testWorkflowCalledWhileTheRunIsPausedPausesAfterTheResume() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getApprovalTaskDefinition("own"),
                getBlockTaskDefinition("beforeCall") + ", " + getCallTaskDefinition("call", childWorkflowId)));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst()).containsEntry("toolName", "own");

        TaskGate taskGate = taskGates.get("beforeCall");

        taskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> !jobService.getChildJobIds(jobId)
            .isEmpty())).isTrue();

        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", "own"), firstResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(firstResumeSseStreamBridge);
        assertThat(getApprovalRequestPayloads(firstResumeSseStreamBridge).getFirst())
            .containsEntry("toolName", "child");

        RecordingSseStreamBridge secondResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", "child"), secondResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(secondResumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("own", Map.of("answered", "own"))
            .containsEntry("call", Map.of("decision", Map.of("answered", "child")));
    }

    @Test
    void testStopAfterTheRunFailedInterruptsAWorkingCalledWorkflow() throws InterruptedException {
        String approvalWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String innerWorkflowId = createWorkflow(getBlockWorkflowDefinition("working"));
        String workingWorkflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", innerWorkflowId));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getCallTaskDefinition("callApproval", approvalWorkflowId),
                getCallTaskDefinition("callWorking", workingWorkflowId),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate workingTaskGate = taskGates.get("working");

        assertThat(workingTaskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        TaskGate beforeFailTaskGate = taskGates.get("beforeFail");

        beforeFailTaskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> {
            Job job = jobService.getJob(jobId);

            return job.getStatus() == Job.Status.FAILED;
        })).isTrue();

        testWorkflowExecutor.stop(jobId);

        assertThat(waitUntil(workingTaskGate::isInterrupted)).isTrue();
        assertThat(jobService.fetchJob(jobId)).isEmpty();
    }

    @Test
    void testResumeOfACalledWorkflowIsGoneAfterTheRunFailed() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getCallTaskDefinition("call", childWorkflowId),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("beforeFail");

        taskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> {
            Job job = jobService.getJob(jobId);

            return job.getStatus() == Job.Status.FAILED;
        })).isTrue();

        assertThat(resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()))
            .isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(jobService.fetchJob(jobId)).isEmpty();
    }

    @Test
    void testQuestionInACalledWorkflowPausesTheRun() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getApprovalChildWorkflowDefinition("Child workflow", "child").replace(
                "approval_request", "ask_user_question"));
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("callAiAgent", childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertThat(sseStreamBridge.getEventNames()).endsWith("ask_user_question", "suspended");
        assertThat(getTaskEventPayloads(sseStreamBridge, "ask_user_question").getFirst())
            .containsEntry("jobId", String.valueOf(jobId))
            .containsEntry("workflowLabel", "Child workflow");
    }

    @Test
    void testRunThatCannotPauseFinishesWhenACalledWorkflowRequestsApproval() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            """
                {
                    "outputs": [{"name": "decision", "value": "${approve}"}],
                    "tasks": [{"name": "approve", "type": "suspendTest/v1/requestApproval"}]
                }
                """);
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry(
                "call", Map.of("decision", TestWorkflowExecutorIntTestConfiguration.APPROVAL_UNAVAILABLE_RESULT));
    }

    @Test
    void testStopInterruptsAWorkingCalledWorkflow() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "block", "type": "testComponent/v1/block", "parameters": {"gate": "child"}}
                    ]
                }
                """);
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        TaskGate taskGate = taskGates.get("child");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        testWorkflowExecutor.stop(getStartedJobId(sseStreamBridge));

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testApprovalInAWorkflowCalledByAnAgentPausesAndResumesTheRun(boolean single) throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(getAgentThenEchoWorkflowDefinition(single, childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst())
            .containsEntry("jobId", String.valueOf(jobId))
            .containsEntry("toolName", "child")
            .containsEntry("workflowLabel", "Child workflow");

        JobService jobService = getJobService();

        List<Long> childJobIds = jobService.getChildJobIds(jobId);

        assertThat(childJobIds).hasSize(1);

        JobResumeId jobResumeId = JobResumeId.parse(getResumeId(sseStreamBridge));

        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isPresent();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.id()).isEqualTo(jobId);
        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(jobDTO.taskExecutions())
            .extracting(taskExecutionDTO -> taskExecutionDTO.workflowTask()
                .getName())
            .containsExactly("agent", "echo");
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("agent", getCompletedOutcome(Map.of("approved", true)))
            .containsEntry("echo", Map.of("value", "echoed"));
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(jobService.fetchJob(childJobIds.getFirst())).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isEmpty();
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @Test
    void testDiscardInAWorkflowCalledByAnAgentReachesTheAgent() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getTaskOutputs(resumeToResult(jobId, Map.of("approved", false))))
            .containsEntry("agent", getCompletedOutcome(Map.of("approved", false)));
    }

    @Test
    void testQuestionInAWorkflowCalledByAnAgentPausesTheRun() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getApprovalChildWorkflowDefinition("Child workflow", "child").replace(
                "approval_request", "ask_user_question"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertThat(sseStreamBridge.getEventNames()).endsWith("ask_user_question", "suspended");
        assertThat(getTaskOutputs(resumeToResult(jobId, Map.of("answers", List.of("blue")))))
            .containsEntry("agent", getCompletedOutcome(Map.of("answers", List.of("blue"))));
    }

    @Test
    void testAgentCallingAnAgentPausesAndResumesTheRun() throws InterruptedException {
        String grandchildWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Grandchild", "grandchild"));
        String childWorkflowId = createWorkflow(getAgentThenEchoWorkflowDefinition(false, grandchildWorkflowId));

        assertNestedApprovalPausesAndResumesTheRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)));
    }

    @Test
    void testAgentCallingAWorkflowThatCallsAWorkflowPausesAndResumesTheRun() throws InterruptedException {
        String grandchildWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Grandchild", "grandchild"));
        String childWorkflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", grandchildWorkflowId));

        assertNestedApprovalPausesAndResumesTheRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)));
    }

    @Test
    void testWorkflowsCalledByAnAgentGetTheVariablesOfTheRun() throws InterruptedException {
        String grandchildWorkflowId = createWorkflow(
            getApprovalChildWorkflowDefinition("Grandchild", "${vars.region}"));
        String childWorkflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", grandchildWorkflowId));
        String workflowId = createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId));

        when(workflowVariablesResolver.resolveForWorkflow(workflowId, ENVIRONMENT_ID))
            .thenReturn(Map.of("region", "eu-west-1"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getToolName(sseStreamBridge)).isEqualTo("eu-west-1");

        JobDTO jobDTO = resumeToResult(jobId, Map.of("approved", true));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testAgentInACalledWorkflowPausesAndResumesTheRun() throws InterruptedException {
        String grandchildWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Grandchild", "grandchild"));
        String childWorkflowId = createWorkflow(getAgentThenEchoWorkflowDefinition(false, grandchildWorkflowId));

        assertNestedApprovalPausesAndResumesTheRun(
            createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId)));
    }

    @Test
    void testTwoWorkflowsCalledByAnAgentPauseOneAfterTheOther() throws InterruptedException {
        String workflowId = createWorkflow(
            getAgentThenEchoWorkflowDefinition(
                false, createWorkflow(getApprovalChildWorkflowDefinition("Left", "left")),
                createWorkflow(getApprovalChildWorkflowDefinition("Right", "right"))));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        String firstToolName = getToolName(sseStreamBridge);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", firstToolName), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(resumeSseStreamBridge);

        String secondToolName = getToolName(resumeSseStreamBridge);

        assertThat(List.of(firstToolName, secondToolName)).containsExactlyInAnyOrder("left", "right");

        JobDTO jobDTO = resumeToResult(jobId, Map.of("answered", secondToolName));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getAgentOutcomes(jobDTO)).containsExactlyInAnyOrder(
            getCompletedOutcomeEntry(Map.of("answered", "left")),
            getCompletedOutcomeEntry(Map.of("answered", "right")));
    }

    @Test
    void testAgentCallingWorkflowsInTwoRoundsPausesTwice() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            "{\"tasks\": [" + getAgentTaskDefinition("agent", false, 2, childWorkflowId) + "]}");

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("round", 1), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(resumeSseStreamBridge);
        assertThat(getResumeId(resumeSseStreamBridge)).isNotEqualTo(getResumeId(sseStreamBridge));

        JobDTO jobDTO = resumeToResult(jobId, Map.of("round", 2));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("agent", getCompletedOutcome(Map.of("round", 2)));
    }

    @Test
    void testParallelBranchGoesOnWhileAWorkflowCalledByAnAgentIsPaused() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getAgentTaskDefinition("agent", false, 1, childWorkflowId),
                getBlockTaskDefinition("branch") + ", " + getBlockTaskDefinition("afterBranch")));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("branch");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        taskGate.release();

        TaskGate afterTaskGate = taskGates.get("afterBranch");

        assertThat(afterTaskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        afterTaskGate.release();

        JobDTO jobDTO = resumeToResult(jobId, Map.of("approved", true));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("agent", getCompletedOutcome(Map.of("approved", true)))
            .containsKey("branch");
    }

    @Test
    void testApprovalOfTheRunNextToAWaitingAgentShowsAfterTheAgentResumes() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getAgentTaskDefinition("agent", false, 1, childWorkflowId),
                getBlockTaskDefinition("beforeOwn") + ", " + getApprovalTaskDefinition("own")));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getToolName(sseStreamBridge)).isEqualTo("child");

        TaskGate taskGate = taskGates.get("beforeOwn");

        taskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> {
            Job job = jobService.getJob(jobId);

            return job.getMetadata(MetadataConstants.QUEUED_SUSPENDS) != null;
        })).isTrue();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("answered", "child"), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        assertPaused(resumeSseStreamBridge);
        assertThat(getToolName(resumeSseStreamBridge)).isEqualTo("own");

        JobDTO jobDTO = resumeToResult(jobId, Map.of("answered", "own"));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("agent", getCompletedOutcome(Map.of("answered", "child")))
            .containsEntry("own", Map.of("answered", "own"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testAgentGetsTheFailureOfAWorkflowItCalls(boolean single) throws InterruptedException {
        String childWorkflowId = createWorkflow(
            "{\"tasks\": [{\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}]}");

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        startPausableRun(createWorkflow(getAgentThenEchoWorkflowDefinition(single, childWorkflowId)), sseStreamBridge);

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getAgentOutcomes(jobDTO).getFirst()).containsEntry("status", "failed");
        assertThat(getTaskOutputs(jobDTO)).containsEntry("echo", Map.of("value", "echoed"));
    }

    @Test
    void testAgentGetsTheFailureOfAWorkflowThatFailsAfterItsApproval() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            "{\"tasks\": [" + getApprovalTaskDefinition("approve") +
                ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}]}");

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);

        JobDTO jobDTO = resumeToResult(jobId, Map.of("approved", true));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getAgentOutcomes(jobDTO).getFirst()).containsEntry("status", "failed");
    }

    @Test
    void testRunEndsWhenAPausedWorkflowCalledByAnAgentFails() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getApprovalTaskDefinition("child"),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);

        JobService jobService = getJobService();

        long childJobId = jobService.getChildJobIds(jobId)
            .getFirst();

        TaskGate taskGate = taskGates.get("beforeFail");

        taskGate.release();

        assertThat(waitUntil(() -> {
            Job childJob = jobService.getJob(childJobId);

            return childJob.getStatus() == Job.Status.FAILED;
        })).isTrue();
        assertThat(waitUntil(() -> {
            Job job = jobService.getJob(jobId);

            return job.getStatus() == Job.Status.STOPPED;
        })).isTrue();

        assertThat(resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()))
            .isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testProgressShowsAnAgentThatWaitsForAWorkflowAsRunning(boolean single) throws InterruptedException {
        String workflowId = createWorkflow(
            getAgentThenEchoWorkflowDefinition(single, createWorkflow(getBlockWorkflowDefinition("child"))));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown(), true);

        TaskGate taskGate = taskGates.get("child");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(sseStreamBridge.awaitEvent(isEvent("progress"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertThat(sseStreamBridge.getEvents("progress"))
            .extracting(event -> ((WorkflowTestExecutionDTO) event.get("payload")).job())
            .allSatisfy(jobDTO -> {
                assertThat(jobDTO.status()).isEqualTo(Job.Status.STARTED);
                assertThat(jobDTO.taskExecutions())
                    .singleElement()
                    .satisfies(taskExecutionDTO -> {
                        assertThat(taskExecutionDTO.status()).isEqualTo(TaskExecution.Status.STARTED);
                        assertThat(taskExecutionDTO.endDate()).isNull();
                        assertThat(taskExecutionDTO.output()).isNull();
                    });
            });
        assertThat(sseStreamBridge.getEventNames()).contains("task_started")
            .doesNotContain("task_completed");

        taskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(getResult(sseStreamBridge).job()
            .status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_completed"))
            .extracting(payload -> payload.get("name"))
            .containsExactly("agent", "echo");
    }

    @Test
    void testPausedStepIsReportedAsCompletedOnlyAfterTheResume() throws InterruptedException {
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(createWorkflow(getSuspendThenEchoWorkflowDefinition(true)), sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(sseStreamBridge.getEventNames()).contains("task_started")
            .doesNotContain("task_completed");

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);
        assertThat(getTaskEventPayloads(resumeSseStreamBridge, "task_completed")).hasSize(2);
    }

    @Test
    void testStepThatCannotPauseTheRunIsReportedAsCompleted() throws InterruptedException {
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        startPausableRun(createWorkflow(getSuspendThenEchoWorkflowDefinition(false)), sseStreamBridge);

        assertThat(getTaskEventPayloads(sseStreamBridge, "task_completed")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testStopWhileAWorkflowCalledByAnAgentWorksEndsTheRun(boolean single) throws InterruptedException {
        String workflowId = createWorkflow(
            getAgentThenEchoWorkflowDefinition(single, createWorkflow(getBlockWorkflowDefinition("child"))));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown(), true);

        TaskGate taskGate = taskGates.get("child");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        testWorkflowExecutor.stop(jobId);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
        assertThat(getTaskOutputs(jobDTO)).containsOnlyKeys("agent")
            .containsEntry("agent", null);
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testStopWhileAWorkflowCalledByAnAgentIsPausedDeletesTheRun(boolean single) throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getForkJoinWorkflowDefinition(getApprovalTaskDefinition("child"), getBlockTaskDefinition("working")));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(single, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("working");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        JobService jobService = getJobService();

        long childJobId = jobService.getChildJobIds(jobId)
            .getFirst();

        testWorkflowExecutor.stop(jobId);

        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(jobService.fetchJob(childJobId)).isEmpty();
        assertThat(resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()))
            .isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @Test
    void testStopAfterTheResumeOfAWorkflowCalledByAnAgentEndsTheRun() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            "{\"tasks\": [" + getApprovalTaskDefinition("approve") + ", " + getBlockTaskDefinition("afterApproval") +
                "]}");

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        TestRunResumeOutcome testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
            jobId, Map.of("approved", true), key -> resumeSseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown());

        assertThat(testRunResumeOutcome).isEqualTo(TestRunResumeOutcome.RESUMED);

        TaskGate taskGate = taskGates.get("afterApproval");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        testWorkflowExecutor.stop(jobId);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testLaterTaskEventsAreSentAfterAnAgentWaitedForAWorkflow(boolean single) throws InterruptedException {
        String childWorkflowId = createWorkflow(
            "{\"tasks\": [{\"name\": \"childEcho\", \"type\": \"testComponent/v1/echo\"}]}");

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        startPausableRun(createWorkflow(getAgentThenEchoWorkflowDefinition(single, childWorkflowId)), sseStreamBridge);

        assertThat(getResult(sseStreamBridge).job()
            .status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_started"))
            .extracting(payload -> payload.get("name"))
            .contains("agent", "echo");
        assertThat(getTaskEventPayloads(sseStreamBridge, "task_completed"))
            .extracting(payload -> payload.get("name"))
            .contains("echo");
    }

    @Test
    void testAgentGetsTheFailureOfAPausedWorkflowWhoseCardWasNotShown() throws InterruptedException {
        String childWorkflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getApprovalTaskDefinition("child"),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));
        String workflowId = createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId));

        CountDownLatch awaitReleaseLatch = new CountDownLatch(1);
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        JobService jobService = getJobService();
        JobSyncExecutor jobSyncExecutor = getJobSyncExecutor();
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        ReflectionTestUtils.setField(
            testWorkflowExecutor, "jobSyncExecutor",
            createAwaitGatedJobSyncExecutor(jobSyncExecutor, () -> awaitLatch(awaitReleaseLatch)));

        try {
            testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
                key -> whenCompleteLatch.countDown(), true);

            assertThat(sseStreamBridge.awaitEvent(isEvent("start"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            long jobId = getStartedJobId(sseStreamBridge);

            assertThat(waitUntil(() -> {
                List<Long> childJobIds = jobService.getChildJobIds(jobId);

                return !childJobIds.isEmpty() && SuspendedJobs.isSuspended(jobService.getJob(childJobIds.getFirst()));
            })).isTrue();

            long childJobId = jobService.getChildJobIds(jobId)
                .getFirst();

            TaskGate taskGate = taskGates.get("beforeFail");

            taskGate.release();

            assertThat(waitUntil(() -> {
                Job childJob = jobService.getJob(childJobId);

                return childJob.getStatus() == Job.Status.FAILED;
            })).isTrue();

            awaitReleaseLatch.countDown();

            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } finally {
            awaitReleaseLatch.countDown();

            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getAgentOutcomes(jobDTO).getFirst()).containsEntry("status", "failed");
        assertThat(sseStreamBridge.getEventNames()).doesNotContain("approval_request", "suspended");
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @Test
    void testFailureOfTheRunStopsTheWorkflowItsAgentWaitsFor() throws InterruptedException {
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getAgentTaskDefinition("agent", false, 1, createWorkflow(getBlockWorkflowDefinition("child"))),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown(), true);

        TaskGate childTaskGate = taskGates.get("child");

        assertThat(childTaskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        TaskGate taskGate = taskGates.get("beforeFail");

        taskGate.release();

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitUntil(childTaskGate::isInterrupted)).isTrue();
        assertThat(getResult(sseStreamBridge).job()
            .status()).isEqualTo(Job.Status.FAILED);
        assertThat(getJobService().fetchJob(getStartedJobId(sseStreamBridge))).isEmpty();
    }

    @Test
    void testFailureOfTheRunClosesTheCardOfAWorkflowItsAgentCalls() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));
        String workflowId = createWorkflow(
            getForkJoinWorkflowDefinition(
                getAgentTaskDefinition("agent", false, 1, childWorkflowId),
                getBlockTaskDefinition("beforeFail") + ", {\"name\": \"fail\", \"type\": \"testComponent/v1/fail\"}"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("beforeFail");

        taskGate.release();

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> {
            Job job = jobService.getJob(jobId);

            return job.getStatus() == Job.Status.FAILED;
        })).isTrue();

        assertThat(resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()))
            .isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @Test
    void testStopOfAnAgentClaimedForItsResumeEndsTheRun() throws InterruptedException {
        String workflowId = createWorkflow(
            getAgentThenEchoWorkflowDefinition(false, createWorkflow(getBlockWorkflowDefinition("child"))));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown(), true);

        TaskGate taskGate = taskGates.get("child");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        JobService jobService = getJobService();

        assertThat(jobService.tryClaimResume(jobService.getJob(jobId))).isTrue();

        testWorkflowExecutor.stop(jobId);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
        assertThat(getResult(sseStreamBridge).job()
            .status()).isEqualTo(Job.Status.STOPPED);
        assertThat(getJobStatuses(sseStreamBridge)).contains(Job.Status.STOPPED.name());
        assertThat(jobService.fetchJob(jobId)).isEmpty();
    }

    @Test
    void testDiscardWhileAWorkflowCalledByAnAgentIsPausedDeletesTheRun() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalChildWorkflowDefinition("Child workflow", "child"));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(
            createWorkflow(getAgentThenEchoWorkflowDefinition(false, childWorkflowId)), sseStreamBridge);

        assertPaused(sseStreamBridge);

        JobService jobService = getJobService();

        long childJobId = jobService.getChildJobIds(jobId)
            .getFirst();

        JobResumeId jobResumeId = JobResumeId.parse(getResumeId(sseStreamBridge));

        getPausedTestRuns().discard(jobId);

        assertThat(waitUntil(() -> {
            Optional<Job> jobOptional = jobService.fetchJob(jobId);

            return jobOptional.isEmpty();
        })).isTrue();
        assertThat(jobService.fetchJob(childJobId)).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(jobResumeId)).isEmpty();
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    @Test
    void testTimeLimitEndsARunWhoseAgentWaitsForAWorkflow() throws InterruptedException {
        String workflowId = createWorkflow(
            getAgentThenEchoWorkflowDefinition(false, createWorkflow(getBlockWorkflowDefinition("child"))));

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();
        TaskGate taskGate = taskGates.get("child");

        JobSyncExecutor jobSyncExecutor = getJobSyncExecutor();

        JobSyncExecutor awaitGatedJobSyncExecutor = createAwaitGatedJobSyncExecutor(
            jobSyncExecutor, () -> await().until(taskGate::isEntered));

        ReflectionTestUtils.setField(awaitGatedJobSyncExecutor, "timeout", 1L);
        ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", awaitGatedJobSyncExecutor);

        try {
            testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
                key -> whenCompleteLatch.countDown(), true);

            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } finally {
            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }

        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.FAILED);
        assertThat(jobDTO.error()
            .getMessage()).contains("The test run was stopped after");
        assertThat(getJobService().fetchJob(getStartedJobId(sseStreamBridge))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testTooDeepChainOfAgentsReportsTheLimitToTheAgent(boolean single) throws InterruptedException {
        String workflowId = createWorkflow(getApprovalChildWorkflowDefinition("Too deep", "tooDeep"));

        for (int depth = 0; depth < 4; depth++) {
            workflowId = createWorkflow(
                """
                    {"outputs": [{"name": "answer", "value": "${agent}"}], "tasks": [AGENT]}
                    """.replace("AGENT", getAgentTaskDefinition("agent", single, 1, workflowId)));
        }

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        startPausableRun(workflowId, sseStreamBridge);

        assertThat(sseStreamBridge.getEventNames()).doesNotContain("approval_request", "suspended");

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(String.valueOf(getTaskOutputs(jobDTO))).contains("exceeded the maximum nesting depth of 3");
    }

    @Test
    void testResumeContinuesTheSameJob() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        String resumeId = getResumeId(sseStreamBridge);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        List<Object> resumePayloads = resumeSseStreamBridge.getPayloads();

        assertThat(resumePayloads.getFirst())
            .isEqualTo(Map.of("event", "start", "payload", Map.of("jobId", String.valueOf(jobId), "resumed", true)));
        assertThat(resumeSseStreamBridge.getEvents("start")).hasSize(1);
        assertThat(resumeSseStreamBridge.getEventNames()
            .getLast()).isEqualTo("result");

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.id()).isEqualTo(jobId);
        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("approve", Map.of("approved", true))
            .containsEntry("echo", Map.of("value", "echoed"));
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(JobResumeId.parse(resumeId))).isEmpty();
    }

    @Test
    void testApprovalWithoutARequiredInputKeepsTheRunPaused() throws InterruptedException {
        String workflowId = createWorkflow(getApprovalFormWorkflowDefinition());

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        RecordingSseStreamBridge refusedSseStreamBridge = new RecordingSseStreamBridge();

        assertThatExceptionOfType(ApprovalInputException.class)
            .isThrownBy(() -> resumeRun(jobId, Map.of("approved", true, "reason", " "), refusedSseStreamBridge))
            .satisfies(exception -> assertThat(exception.getErrors()).containsExactly("'Reason' is required"));

        assertThat(refusedSseStreamBridge.getPayloads()).isEmpty();
        assertThat(getPausedTestRuns().peek(jobId)).isPresent();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true, "reason", "Budget"), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("approve", Map.of("approved", true, "reason", "Budget"));
    }

    @Test
    void testFormIsAnsweredWithoutADecision() throws InterruptedException {
        String workflowId = createWorkflow(
            getApprovalFormWorkflowDefinition().replace(
                "\"type\": \"approval_request\",", "\"type\": \"approval_request\", \"requestKind\": \"FORM\","));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst()).containsEntry("requestKind", "FORM");

        RecordingSseStreamBridge refusedSseStreamBridge = new RecordingSseStreamBridge();

        assertThatExceptionOfType(ApprovalInputException.class)
            .isThrownBy(() -> resumeRun(jobId, Map.of("approved", true), refusedSseStreamBridge))
            .satisfies(exception -> assertThat(exception.getErrors()).containsExactly("'Reason' is required"));

        assertThat(getPausedTestRuns().peek(jobId)).isPresent();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(
            resumeRun(
                jobId, Map.of("approved", true, "answeredBy", "someone", "reason", "Snow"), resumeSseStreamBridge))
                    .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("approve", Map.of("answered", true, "reason", "Snow"));
    }

    @Test
    void testDecisionDoesNotAnswerAFormWithOptionalFields() throws InterruptedException {
        String workflowId = createWorkflow(
            getApprovalFormWorkflowDefinition()
                .replace(
                    "\"type\": \"approval_request\",", "\"type\": \"approval_request\", \"requestKind\": \"FORM\",")
                .replace("\"required\": true", "\"required\": false"));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        assertThatExceptionOfType(ApprovalInputException.class)
            .isThrownBy(() -> resumeRun(jobId, Map.of("approved", false), new RecordingSseStreamBridge()))
            .satisfies(exception -> assertThat(exception.getErrors()).containsExactly("Send the form to answer it"));

        assertThat(getPausedTestRuns().peek(jobId)).isPresent();

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of(), resumeSseStreamBridge)).isEqualTo(TestRunResumeOutcome.RESUMED);
        assertThat(getResult(resumeSseStreamBridge).job()
            .status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testApprovalStoresAnUploadedFile() throws InterruptedException {
        FileEntry fileEntry = new FileEntry("invoice.pdf", "file://invoice");

        when(editorTempFileStorage.storeFileContent(eq("invoice.pdf"), any(InputStream.class))).thenReturn(fileEntry);

        String workflowId = createWorkflow(
            getApprovalFormWorkflowDefinition().replace("\"fieldType\": 6", "\"fieldType\": 4"));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        Map<String, Object> uploadedFile = Map.of("name", "invoice.pdf", "content", "aGVsbG8=");

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true, "reason", uploadedFile), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);

        Map<?, ?> output = (Map<?, ?>) getTaskOutputs(jobDTO).get("approve");

        Map<?, ?> storedFile = ConvertUtils.convertValue(output.get("reason"), Map.class);

        assertThat(storedFile.get("name")).isEqualTo("invoice.pdf");
        assertThat(storedFile.get("url")).isEqualTo("file://invoice");
    }

    @Test
    void testDiscardNeedsNoRequiredInput() throws InterruptedException {
        String workflowId = createWorkflow(getApprovalFormWorkflowDefinition());

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", false), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("approve", Map.of("approved", false, "reason", ""));
    }

    @Test
    void testApprovalWithoutARequiredInputInACalledWorkflowKeepsTheRunPaused() throws InterruptedException {
        String childWorkflowId = createWorkflow(getApprovalFormWorkflowDefinition());
        String workflowId = createWorkflow(getCallThenEchoWorkflowDefinition("subflow", childWorkflowId));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertThatExceptionOfType(ApprovalInputException.class)
            .isThrownBy(() -> resumeRun(jobId, Map.of("approved", true), new RecordingSseStreamBridge()));

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true, "reason", "Budget"), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(resumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testTwoSuspendsInSequencePauseTwice() throws InterruptedException {
        String workflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {
                            "name": "first",
                            "type": "suspendTest/v1/suspend",
                            "parameters": {"testRunInteraction": {"type": "approval_request", "toolName": "first"}}
                        },
                        {
                            "name": "second",
                            "type": "suspendTest/v1/suspend",
                            "parameters": {"testRunInteraction": {"type": "approval_request", "toolName": "second"}}
                        }
                    ]
                }
                """);

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst()).containsEntry("toolName", "first");

        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", 1), firstResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        List<String> firstResumeEventNames = firstResumeSseStreamBridge.getEventNames();

        assertThat(firstResumeEventNames.subList(firstResumeEventNames.size() - 2, firstResumeEventNames.size()))
            .containsExactly("approval_request", "suspended");
        assertThat(getApprovalRequestPayloads(firstResumeSseStreamBridge).getFirst())
            .containsEntry("toolName", "second");

        RecordingSseStreamBridge secondResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", 2), secondResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(secondResumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("first", Map.of("approved", 1))
            .containsEntry("second", Map.of("approved", 2));
    }

    @Test
    void testConcurrentResumesResumeOnce() throws Exception {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch firstWhenCompleteLatch = new CountDownLatch(1);
        CountDownLatch secondWhenCompleteLatch = new CountDownLatch(1);

        CompletableFuture<TestRunResumeOutcome> firstResume = CompletableFuture.supplyAsync(
            () -> awaitAndResume(startLatch, jobId, firstWhenCompleteLatch));
        CompletableFuture<TestRunResumeOutcome> secondResume = CompletableFuture.supplyAsync(
            () -> awaitAndResume(startLatch, jobId, secondWhenCompleteLatch));

        startLatch.countDown();

        TestRunResumeOutcome firstOutcome = firstResume.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        TestRunResumeOutcome secondOutcome = secondResume.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(List.of(firstOutcome, secondOutcome))
            .containsExactlyInAnyOrder(TestRunResumeOutcome.RESUMED, TestRunResumeOutcome.GONE);

        CountDownLatch resumedWhenCompleteLatch = firstOutcome == TestRunResumeOutcome.RESUMED
            ? firstWhenCompleteLatch : secondWhenCompleteLatch;

        assertThat(resumedWhenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(suspendTestCalls.get()).isEqualTo(2);
    }

    @Test
    void testResumeByAnotherUserIsForbidden() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        setCurrentUser("owner");

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        setCurrentUser("intruder");

        RecordingSseStreamBridge intruderSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(
            testWorkflowExecutor.resumeAsync(
                jobId, Map.of("approved", true), key -> intruderSseStreamBridge, (key, future) -> {}, key -> {}))
                    .isEqualTo(TestRunResumeOutcome.FORBIDDEN);
        assertThat(intruderSseStreamBridge.getPayloads()).isEmpty();
        assertThat(suspendTestCalls.get()).isEqualTo(1);

        setCurrentUser("owner");

        RecordingSseStreamBridge ownerSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), ownerSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);
        assertThat(getResult(ownerSseStreamBridge).job()
            .status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testResumeFromAnotherTenantIsGone() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        TestRunResumeOutcome otherTenantOutcome = TenantContext.callWithTenantId(
            "otherTenant",
            () -> testWorkflowExecutor.resumeAsync(
                jobId, Map.of("approved", true), key -> new RecordingSseStreamBridge(), (key, future) -> {},
                key -> {}));

        assertThat(otherTenantOutcome).isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(suspendTestCalls.get()).isEqualTo(1);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("approved", true), resumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);
        assertThat(getResult(resumeSseStreamBridge).job()
            .status()).isEqualTo(Job.Status.COMPLETED);
    }

    @Test
    void testStopDeletesAPausedRun() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        String resumeId = getResumeId(sseStreamBridge);

        testWorkflowExecutor.stop(jobId);

        assertThat(getJobService().fetchJob(jobId)).isEmpty();
        assertThat(getTaskStateFacade().fetchValue(JobResumeId.parse(resumeId))).isEmpty();
        assertThat(
            testWorkflowExecutor.resumeAsync(
                jobId, Map.of("approved", true), key -> new RecordingSseStreamBridge(), (key, future) -> {},
                key -> {}))
                    .isEqualTo(TestRunResumeOutcome.GONE);
    }

    @Test
    void testStopRightAfterTheStartEventOfAResumeEndsTheRun() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        SseStreamBridge stoppingSseStreamBridge = payload -> {
            if (isEvent("start").test(payload)) {
                testWorkflowExecutor.stop(jobId);
            }
        };

        assertThat(
            testWorkflowExecutor.resumeAsync(
                jobId, Map.of("approved", true), key -> stoppingSseStreamBridge, (key, future) -> {}, key -> {}))
                    .isEqualTo(TestRunResumeOutcome.GONE);

        assertThat(suspendTestCalls.get()).isEqualTo(1);
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @Test
    void testStopOfAResumeThatEndsBeforeItsStreamOpensSendsNoResult() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();
        CountDownLatch whenCompleteLatch = new CountDownLatch(1);

        testWorkflowExecutor.resumeAsync(
            jobId, Map.of("approved", true), key -> resumeSseStreamBridge,
            (key, future) -> {
                future.join();

                testWorkflowExecutor.stop(jobId);
            },
            key -> whenCompleteLatch.countDown());

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        assertThat(resumeSseStreamBridge.getEventNames()).endsWith("error")
            .doesNotContain("result", "suspended");
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    @Test
    void testStopRightAfterTheJobWasClaimedForAResumeEndsTheRun() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.resumeAsync(
            jobId, Map.of("approved", true), key -> resumeSseStreamBridge,
            (key, future) -> testWorkflowExecutor.stop(jobId), key -> {});

        JobService jobService = getJobService();

        assertThat(waitUntil(() -> jobService.fetchJob(jobId)
            .isEmpty())).isTrue();
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(resumeSseStreamBridge.getEventNames()).contains("start")
            .doesNotContain("result", "suspended");
    }

    @Test
    void testResumeOfAStoppedRunIsGone() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        JobService jobService = getJobService();

        jobService.setStatusToStopped(jobId);

        RecordingSseStreamBridge resumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(
            testWorkflowExecutor.resumeAsync(
                jobId, Map.of("approved", true), key -> resumeSseStreamBridge, (key, future) -> {}, key -> {}))
                    .isEqualTo(TestRunResumeOutcome.GONE);
        assertThat(resumeSseStreamBridge.getPayloads()).isEmpty();
        assertThat(suspendTestCalls.get()).isEqualTo(1);
        assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        assertThat(jobService.fetchJob(jobId)).isEmpty();
    }

    @Test
    void testRunWithoutPausableContinuesPastTheSuspend() {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
            (key, future) -> future.join(), key -> {});

        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames.getLast()).isEqualTo("result");
        assertThat(eventNames).doesNotContain("approval_request", "suspended");

        JobDTO jobDTO = getResult(sseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("echo", Map.of("value", "echoed"));
    }

    @Test
    void testQueuedSuspendPausesAgainAfterResume() throws InterruptedException {
        String workflowId = createWorkflow(getParallelSuspendsWorkflowDefinition());

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        String firstToolName = (String) getApprovalRequestPayloads(sseStreamBridge).getFirst()
            .get("toolName");

        RecordingSseStreamBridge firstResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("decision", firstToolName), firstResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        List<String> firstResumeEventNames = firstResumeSseStreamBridge.getEventNames();

        assertThat(firstResumeEventNames.subList(firstResumeEventNames.size() - 2, firstResumeEventNames.size()))
            .containsExactly("approval_request", "suspended");

        String secondToolName = (String) getApprovalRequestPayloads(firstResumeSseStreamBridge).getFirst()
            .get("toolName");

        assertThat(List.of(firstToolName, secondToolName)).containsExactlyInAnyOrder("left", "right");

        RecordingSseStreamBridge secondResumeSseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, Map.of("decision", secondToolName), secondResumeSseStreamBridge))
            .isEqualTo(TestRunResumeOutcome.RESUMED);

        JobDTO jobDTO = getResult(secondResumeSseStreamBridge).job();

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO))
            .containsEntry("left", Map.of("decision", "left"))
            .containsEntry("right", Map.of("decision", "right"));
    }

    @Test
    void testStopDeletesTheStateOfAQueuedSuspend() throws InterruptedException {
        String workflowId = createWorkflow(getParallelSuspendsWorkflowDefinition());

        long jobId = startPausableRun(workflowId, new RecordingSseStreamBridge());

        JobService jobService = getJobService();

        assertThat(
            waitUntil(() -> jobService.getJob(jobId)
                .getMetadata(MetadataConstants.QUEUED_SUSPENDS) != null)).isTrue();

        Job job = jobService.getJob(jobId);

        List<?> queuedSuspends = (List<?>) job.getMetadata(MetadataConstants.QUEUED_SUSPENDS);

        assertThat(queuedSuspends).hasSize(1);

        Map<?, ?> queuedSuspend = (Map<?, ?>) queuedSuspends.getFirst();

        JobResumeId activeJobResumeId = JobResumeId.parse(
            (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID));
        JobResumeId queuedJobResumeId = JobResumeId.parse(
            (String) queuedSuspend.get(MetadataConstants.JOB_RESUME_ID));

        TaskStateFacade taskStateFacade = getTaskStateFacade();

        assertThat(taskStateFacade.fetchValue(activeJobResumeId)).isPresent();
        assertThat(taskStateFacade.fetchValue(queuedJobResumeId)).isPresent();

        testWorkflowExecutor.stop(jobId);

        assertThat(jobService.fetchJob(jobId)).isEmpty();
        assertThat(taskStateFacade.fetchValue(activeJobResumeId)).isEmpty();
        assertThat(taskStateFacade.fetchValue(queuedJobResumeId)).isEmpty();
    }

    @Test
    void testRunCancelledWhilePausingIsDeleted() throws InterruptedException {
        String workflowId = createWorkflow(getSuspendThenEchoWorkflowDefinition(true));

        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();
        CountDownLatch awaitReleaseLatch = new CountDownLatch(1);
        AtomicReference<CompletableFuture<WorkflowTestExecutionDTO>> futureReference = new AtomicReference<>();
        JobSyncExecutor jobSyncExecutor = getJobSyncExecutor();

        ReflectionTestUtils.setField(
            testWorkflowExecutor, "jobSyncExecutor",
            createAwaitGatedJobSyncExecutor(jobSyncExecutor, () -> awaitLatch(awaitReleaseLatch)));

        try {
            testWorkflowExecutor.executeAsync(
                workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge,
                (key, future) -> futureReference.set(future), key -> {}, true);

            assertThat(sseStreamBridge.awaitEvent(isEvent("start"), TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

            long jobId = getStartedJobId(sseStreamBridge);

            pausedJobIds.add(jobId);

            JobService jobService = getJobService();

            assertThat(waitUntil(() -> SuspendedJobs.isSuspended(jobService.getJob(jobId)))).isTrue();

            CompletableFuture<WorkflowTestExecutionDTO> future = futureReference.get();

            future.cancel(true);

            awaitReleaseLatch.countDown();

            assertThat(waitUntil(() -> jobService.fetchJob(jobId)
                .isEmpty())).isTrue();
            assertThat(getPausedTestRuns().peek(jobId)).isEmpty();
        } finally {
            awaitReleaseLatch.countDown();

            ReflectionTestUtils.setField(testWorkflowExecutor, "jobSyncExecutor", jobSyncExecutor);
        }
    }

    private static void awaitLatch(CountDownLatch countDownLatch) {
        try {
            if (!countDownLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The latch was not released in time");
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private void assertStopInterruptsTheWorkingCalledWorkflow(String workflowId) throws InterruptedException {
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);

        TaskGate taskGate = taskGates.get("working");

        assertThat(taskGate.awaitEntered(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        testWorkflowExecutor.stop(jobId);

        assertThat(waitUntil(taskGate::isInterrupted)).isTrue();
        assertThat(getJobService().fetchJob(jobId)).isEmpty();
    }

    private String getApprovalNextToAWorkingCallWorkflowDefinition() {
        String workingWorkflowId = createWorkflow(
            """
                {
                    "tasks": [
                        {"name": "block", "type": "testComponent/v1/block", "parameters": {"gate": "working"}}
                    ]
                }
                """);

        return getParallelWorkflowDefinition(
            """
                {
                    "name": "approve",
                    "type": "suspendTest/v1/suspend",
                    "parameters": {"testRunInteraction": {"type": "approval_request"}}
                }
                """,
            getCallTaskDefinition("callWorking", workingWorkflowId));
    }

    private void assertNestedApprovalPausesAndResumesTheRun(String workflowId) throws InterruptedException {
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        long jobId = startPausableRun(workflowId, sseStreamBridge);

        assertPaused(sseStreamBridge);
        assertThat(getApprovalRequestPayloads(sseStreamBridge).getFirst())
            .containsEntry("jobId", String.valueOf(jobId))
            .containsEntry("workflowLabel", "Grandchild");

        JobDTO jobDTO = resumeToResult(jobId, Map.of("approved", true));

        assertThat(jobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(getTaskOutputs(jobDTO)).containsEntry("echo", Map.of("value", "echoed"));
        assertThat(getPausedChildJobIds()).isEmpty();
    }

    private static String getAgentTaskDefinition(
        String name, boolean single, int rounds, String... childWorkflowIds) {

        return """
            {
                "name": "NAME",
                "type": "suspendTest/v1/callWorkflows",
                "parameters": {"rounds": ROUNDS, "single": SINGLE, "workflowUuids": ["CHILDREN"]}
            }
            """.replace("NAME", name)
            .replace("ROUNDS", String.valueOf(rounds))
            .replace("SINGLE", String.valueOf(single))
            .replace("CHILDREN", String.join("\", \"", childWorkflowIds));
    }

    private static String getAgentThenEchoWorkflowDefinition(boolean single, String... childWorkflowIds) {
        return """
            {
                "tasks": [
                    AGENT,
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"value": "echoed"}}
                ]
            }
            """.replace("AGENT", getAgentTaskDefinition("agent", single, 1, childWorkflowIds));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getAgentOutcomes(JobDTO jobDTO) {
        Map<String, Object> output = (Map<String, Object>) getTaskOutputs(jobDTO).get("agent");

        return (List<Map<String, Object>>) output.get("outcomes");
    }

    private static Map<String, Object> getCompletedOutcome(Map<String, Object> decision) {
        return Map.of("outcomes", List.of(getCompletedOutcomeEntry(decision)));
    }

    private static Map<String, Object> getCompletedOutcomeEntry(Map<String, Object> decision) {
        return Map.of("status", "completed", "result", Map.of("decision", decision));
    }

    private Map<?, ?> getPausedChildJobIds() {
        return (Map<?, ?>) Objects.requireNonNull(
            ReflectionTestUtils.getField(getJobSyncExecutor(), "pausedChildJobIds"));
    }

    private static String getToolName(RecordingSseStreamBridge sseStreamBridge) {
        return (String) getApprovalRequestPayloads(sseStreamBridge).getFirst()
            .get("toolName");
    }

    private JobDTO resumeToResult(long jobId, Map<String, Object> resumeData) throws InterruptedException {
        RecordingSseStreamBridge sseStreamBridge = new RecordingSseStreamBridge();

        assertThat(resumeRun(jobId, resumeData, sseStreamBridge)).isEqualTo(TestRunResumeOutcome.RESUMED);

        return getResult(sseStreamBridge).job();
    }

    private static void assertPaused(RecordingSseStreamBridge sseStreamBridge) {
        List<String> eventNames = sseStreamBridge.getEventNames();

        assertThat(eventNames).endsWith("approval_request", "suspended");
        assertThat(eventNames).doesNotContain("result", "error");
    }

    private static String getApprovalChildWorkflowDefinition(String label, String toolName) {
        return """
            {
                "label": "LABEL",
                "outputs": [{"name": "decision", "value": "${approve}"}],
                "tasks": [
                    {
                        "name": "approve",
                        "type": "suspendTest/v1/suspend",
                        "parameters": {"testRunInteraction": {"type": "approval_request", "toolName": "TOOL_NAME"}}
                    }
                ]
            }
            """.replace("LABEL", label)
            .replace("TOOL_NAME", toolName);
    }

    private static String getApprovalTaskDefinition(String name) {
        return """
            {
                "name": "NAME",
                "type": "suspendTest/v1/suspend",
                "parameters": {"testRunInteraction": {"type": "approval_request", "toolName": "NAME"}}
            }
            """.replace("NAME", name);
    }

    private static String getBlockTaskDefinition(String gate) {
        return """
            {"name": "GATE", "type": "testComponent/v1/block", "parameters": {"gate": "GATE"}}
            """.replace("GATE", gate);
    }

    private static String getBlockWorkflowDefinition(String gate) {
        return "{\"tasks\": [" + getBlockTaskDefinition(gate) + "]}";
    }

    private static String getForkJoinWorkflowDefinition(String... branches) {
        return """
            {
                "tasks": [
                    {"name": "forkJoin_1", "type": "fork-join/v1", "parameters": {"branches": [BRANCHES]}}
                ]
            }
            """.replace("BRANCHES", "[" + String.join("], [", branches) + "]");
    }

    private static String getCallTaskDefinition(String name, String childWorkflowId) {
        return """
            {"name": "NAME", "type": "subflow/v1", "parameters": {"workflowUuid": "CHILD"}}
            """.replace("NAME", name)
            .replace("CHILD", childWorkflowId);
    }

    private static String getCallThenEchoWorkflowDefinition(String taskDispatcherName, String childWorkflowId) {
        return """
            {
                "tasks": [
                    {
                        "name": "call",
                        "type": "TASK_DISPATCHER/v1",
                        "parameters": {"agentUuid": "CHILD", "message": "hello", "workflowUuid": "CHILD"}
                    },
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"value": "echoed"}}
                ]
            }
            """.replace("TASK_DISPATCHER", taskDispatcherName)
            .replace("CHILD", childWorkflowId);
    }

    private static String getParallelWorkflowDefinition(String leftTaskDefinition, String rightTaskDefinition) {
        return """
            {
                "tasks": [
                    {"name": "parallel_1", "type": "parallel/v1", "parameters": {"tasks": [LEFT, RIGHT]}}
                ]
            }
            """.replace("LEFT", leftTaskDefinition)
            .replace("RIGHT", rightTaskDefinition);
    }

    private static String getParallelSuspendsWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {
                        "name": "parallel_1",
                        "type": "parallel/v1",
                        "parameters": {
                            "tasks": [
                                {
                                    "name": "left",
                                    "type": "suspendTest/v1/suspend",
                                    "parameters": {
                                        "testRunInteraction": {"type": "approval_request", "toolName": "left"}
                                    }
                                },
                                {
                                    "name": "right",
                                    "type": "suspendTest/v1/suspend",
                                    "parameters": {
                                        "testRunInteraction": {"type": "approval_request", "toolName": "right"}
                                    }
                                }
                            ]
                        }
                    }
                ]
            }
            """;
    }

    private String createWorkflow(String definition) {
        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return Objects.requireNonNull(workflow.getId());
    }

    private static String getRecordFilteringWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {
                        "name": "loop_1",
                        "type": "loop/v1",
                        "parameters": {
                            "loopForever": false,
                            "items": "${records}",
                            "iteratee": [
                                {
                                    "name": "condition_1",
                                    "type": "condition/v1",
                                    "parameters": {
                                        "rawExpression": true,
                                        "expression": "=contains(${loop_1.item.institutionName},${targetBank})",
                                        "caseTrue": [
                                            {
                                                "name": "dataStorage_1",
                                                "type": "dataStorage/v1/appendValueToList",
                                                "parameters": {
                                                    "scope": "WORKFLOW",
                                                    "key": "targetBank",
                                                    "type": "OBJECT",
                                                    "value": "${loop_1.item}"
                                                }
                                            }
                                        ]
                                    }
                                }
                            ]
                        }
                    },
                    {
                        "name": "dataStorage_2",
                        "type": "dataStorage/v1/getValue",
                        "parameters": {"key": "targetBank", "scope": "WORKFLOW", "type": "ARRAY"}
                    },
                    {
                        "name": "loop_2",
                        "type": "loop/v1",
                        "parameters": {
                            "loopForever": false,
                            "items": "${dataStorage_2}",
                            "iteratee": [
                                {
                                    "name": "logger_1",
                                    "type": "logger/v1/info",
                                    "parameters": {"text": "${loop_2.item}"}
                                }
                            ]
                        }
                    }
                ]
            }
            """;
    }

    private static JobDTO getJobDTO(WorkflowTestRunDTO workflowTestRunDTO) {
        WorkflowTestExecutionDTO workflowTestExecutionDTO = workflowTestRunDTO.workflowTestExecution();

        return workflowTestExecutionDTO.job();
    }

    private static String getNestedApprovalWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {
                        "name": "loop_1",
                        "type": "loop/v1",
                        "parameters": {
                            "loopForever": false,
                            "items": [1],
                            "iteratee": [
                                {"name": "approve", "type": "approval/v1/requestApproval", "parameters": {}}
                            ]
                        }
                    }
                ]
            }
            """;
    }

    private TestRunResumeOutcome
        awaitAndResume(CountDownLatch startLatch, long jobId, CountDownLatch whenCompleteLatch) {
        try {
            if (!startLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The start latch was not released");
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }

        return testWorkflowExecutor.resumeAsync(
            jobId, Map.of("approved", true), key -> new RecordingSseStreamBridge(), (key, future) -> {},
            key -> whenCompleteLatch.countDown());
    }

    private JobService getJobService() {
        return (JobService) Objects.requireNonNull(ReflectionTestUtils.getField(testWorkflowExecutor, "jobService"));
    }

    private JobSyncExecutor getJobSyncExecutor() {
        return (JobSyncExecutor) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "jobSyncExecutor"));
    }

    private PausedTestRuns getPausedTestRuns() {
        return (PausedTestRuns) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "pausedTestRuns"));
    }

    private TaskStateFacade getTaskStateFacade() {
        return (TaskStateFacade) Objects.requireNonNull(
            ReflectionTestUtils.getField(testWorkflowExecutor, "taskStateFacade"));
    }

    private TestRunResumeOutcome resumeRun(
        long jobId, Map<String, Object> resumeData, RecordingSseStreamBridge sseStreamBridge)
        throws InterruptedException {

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);

        TestRunResumeOutcome testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
            jobId, resumeData, key -> sseStreamBridge, (key, future) -> {}, key -> whenCompleteLatch.countDown());

        if (testRunResumeOutcome == TestRunResumeOutcome.RESUMED) {
            assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        }

        return testRunResumeOutcome;
    }

    private long startPausableRun(String workflowId, RecordingSseStreamBridge sseStreamBridge)
        throws InterruptedException {

        CountDownLatch whenCompleteLatch = new CountDownLatch(1);

        testWorkflowExecutor.executeAsync(
            workflowId, Map.of(), null, ENVIRONMENT_ID, key -> {}, key -> sseStreamBridge, (key, future) -> {},
            key -> whenCompleteLatch.countDown(), true);

        assertThat(whenCompleteLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        long jobId = getStartedJobId(sseStreamBridge);

        pausedJobIds.add(jobId);

        return jobId;
    }

    private static List<Map<String, Object>> getApprovalRequestPayloads(RecordingSseStreamBridge sseStreamBridge) {
        List<Map<String, Object>> approvalRequestPayloads = getTaskEventPayloads(sseStreamBridge, "approval_request");

        assertThat(approvalRequestPayloads).hasSize(1);

        return approvalRequestPayloads;
    }

    private static String getResumeId(RecordingSseStreamBridge sseStreamBridge) {
        return (String) getApprovalRequestPayloads(sseStreamBridge).getFirst()
            .get("resumeId");
    }

    private static String getApprovalFormWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {
                        "name": "approve",
                        "type": "suspendTest/v1/suspend",
                        "parameters": {
                            "testRunInteraction": {
                                "type": "approval_request",
                                "inputs": [
                                    {
                                        "fieldLabel": "Reason",
                                        "fieldName": "reason",
                                        "fieldType": 6,
                                        "required": true
                                    }
                                ]
                            }
                        }
                    }
                ]
            }
            """;
    }

    private static String getSuspendThenEchoWorkflowDefinition(boolean withInteraction) {
        String parameters = withInteraction
            ? "{\"testRunInteraction\": {\"type\": \"approval_request\", \"toolName\": \"sendEmail\"}}" : "{}";

        return """
            {
                "tasks": [
                    {"name": "approve", "type": "suspendTest/v1/suspend", "parameters": PARAMETERS},
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"value": "echoed"}}
                ]
            }
            """.replace("PARAMETERS", parameters);
    }

    private static Map<String, Object> getTaskOutputs(JobDTO jobDTO) {
        Map<String, Object> taskOutputs = new HashMap<>();

        collectTaskOutputs(jobDTO.taskExecutions(), taskOutputs);

        return taskOutputs;
    }

    private static void collectTaskOutputs(List<TaskExecutionDTO> taskExecutionDTOs, Map<String, Object> taskOutputs) {
        for (TaskExecutionDTO taskExecutionDTO : taskExecutionDTOs) {
            WorkflowTask workflowTask = taskExecutionDTO.workflowTask();

            taskOutputs.put(workflowTask.getName(), taskExecutionDTO.output());

            if (taskExecutionDTO.children() != null) {
                collectTaskOutputs(taskExecutionDTO.children(), taskOutputs);
            }
        }
    }

    private static void setCurrentUser(String login) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(login, null));

        SecurityContextHolder.setContext(securityContext);
    }

    private static String getSingleTriggerWorkflowDefinition() {
        return """
            {
                "triggers": [{"name": "myTrigger", "type": "testComponent/v1/start"}],
                "tasks": [
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"x": "value"}}
                ]
            }
            """;
    }

    private static boolean awaitEntered(TaskGate taskGate) {
        try {
            return taskGate.awaitEntered(1, TimeUnit.SECONDS);
        } catch (InterruptedException _) {
            Thread.currentThread()
                .interrupt();

            return false;
        }
    }

    private static String getEchoWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"value": "echoed"}}
                ]
            }
            """;
    }

    private static List<String> getJobStatuses(RecordingSseStreamBridge sseStreamBridge) {
        List<String> jobStatuses = new ArrayList<>();

        for (Map<String, Object> event : sseStreamBridge.getEvents("job_status")) {
            Map<?, ?> payload = (Map<?, ?>) event.get("payload");

            jobStatuses.add((String) payload.get("status"));
        }

        return jobStatuses;
    }

    private static String getProbedBlockingWorkflowDefinition() {
        return """
            {
                "tasks": [
                    {
                        "name": "first",
                        "type": "testComponent/v1/block",
                        "parameters": {"gate": "first", "probe": "=evaluationProbe()"}
                    }
                ]
            }
            """;
    }

    private static WorkflowTestExecutionDTO getResult(RecordingSseStreamBridge sseStreamBridge) {
        List<Map<String, Object>> resultEvents = sseStreamBridge.getEvents("result");

        assertThat(resultEvents).hasSize(1);

        Map<String, Object> resultEvent = resultEvents.getFirst();

        Object payload = resultEvent.get("payload");

        assertThat(payload).isInstanceOf(WorkflowTestExecutionDTO.class);

        return (WorkflowTestExecutionDTO) payload;
    }

    private static String getTwoTriggerWorkflowDefinition() {
        return """
            {
                "triggers": [
                    {"name": "firstTrigger", "type": "testComponent/v1/start"},
                    {"name": "secondTrigger", "type": "testComponent/v1/start"}
                ],
                "tasks": [
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"x": "value"}}
                ]
            }
            """;
    }

    private static String getDisabledFirstTriggerWorkflowDefinition() {
        return """
            {
                "triggers": [
                    {"name": "firstTrigger", "type": "testComponent/v1/start", "disabled": true},
                    {"name": "secondTrigger", "type": "testComponent/v1/start"}
                ],
                "tasks": [
                    {"name": "echo", "type": "testComponent/v1/echo", "parameters": {"x": "value"}}
                ]
            }
            """;
    }

    private void saveTriggerSampleOutput(String workflowId, String triggerName, Object sampleOutput) {
        workflowNodeTestOutputService.save(
            workflowId, triggerName, WorkflowNodeType.ofType(COMPONENT_NAME + "/v1/start"),
            new OutputResponse(new StringProperty(ComponentDsl.string("sample")), sampleOutput), false,
            ENVIRONMENT_ID);
    }

    private static long getStartedJobId(RecordingSseStreamBridge sseStreamBridge) {
        List<Map<String, Object>> startEvents = sseStreamBridge.getEvents("start");

        assertThat(startEvents).hasSize(1);

        Map<String, Object> startEvent = startEvents.getFirst();

        Map<?, ?> payload = (Map<?, ?>) startEvent.get("payload");

        return Long.parseLong((String) payload.get("jobId"));
    }

    private static List<Map<String, Object>> getClusterElementEventPayloads(RecordingSseStreamBridge sseStreamBridge) {
        List<Map<String, Object>> payloads = new ArrayList<>();

        for (Object payload : sseStreamBridge.getPayloads()) {
            if (isClusterElementEvent().test(payload)) {
                Map<?, ?> event = (Map<?, ?>) payload;

                payloads.add(toObjectMap((Map<?, ?>) event.get("payload")));
            }
        }

        return payloads;
    }

    private static List<Map<String, Object>> getTaskEventPayloads(
        RecordingSseStreamBridge sseStreamBridge, String eventName) {

        List<Map<String, Object>> payloads = new ArrayList<>();

        for (Map<String, Object> event : sseStreamBridge.getEvents(eventName)) {
            payloads.add(toObjectMap((Map<?, ?>) event.get("payload")));
        }

        return payloads;
    }

    private static Map<String, Object> toObjectMap(Map<?, ?> map) {
        Map<String, Object> objectMap = new HashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            objectMap.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        return objectMap;
    }

    private static Predicate<Object> isClusterElementEvent() {
        return payload -> payload instanceof Map<?, ?> map && map.get("event") instanceof String eventName &&
            eventName.startsWith("cluster_element_");
    }

    private static Predicate<Object> isEvent(String eventName) {
        return payload -> payload instanceof Map<?, ?> map && eventName.equals(map.get("event"));
    }

    private static boolean waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);

        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }

            TimeUnit.MILLISECONDS.sleep(10);
        }

        return condition.getAsBoolean();
    }

    private record RunContext(String threadName, String tenantId, @Nullable String userLogin) {
    }

    private static final class RecordingSseStreamBridge implements SseStreamBridge {

        private final List<Object> payloads = new ArrayList<>();

        @Override
        public synchronized void onEvent(Object payload) {
            payloads.add(payload);

            notifyAll();
        }

        synchronized boolean awaitEvent(Predicate<Object> predicate, long timeout, TimeUnit timeUnit)
            throws InterruptedException {

            return awaitEventCount(predicate, 1, timeout, timeUnit);
        }

        synchronized boolean awaitEventCount(Predicate<Object> predicate, int count, long timeout, TimeUnit timeUnit)
            throws InterruptedException {

            long deadline = System.nanoTime() + timeUnit.toNanos(timeout);

            while (countPayloads(predicate) < count) {
                long remainingNanos = deadline - System.nanoTime();

                if (remainingNanos <= 0) {
                    return false;
                }

                TimeUnit.NANOSECONDS.timedWait(this, remainingNanos);
            }

            return true;
        }

        synchronized boolean awaitPayloadCount(int count, long timeout, TimeUnit timeUnit)
            throws InterruptedException {

            return awaitEventCount(payload -> true, count, timeout, timeUnit);
        }

        synchronized List<String> getEventNames() {
            List<String> eventNames = new ArrayList<>();

            for (Object payload : payloads) {
                if (payload instanceof Map<?, ?> map && map.get("event") instanceof String eventName) {
                    eventNames.add(eventName);
                }
            }

            return eventNames;
        }

        synchronized List<Map<String, Object>> getEvents(String eventName) {
            List<Map<String, Object>> events = new ArrayList<>();

            for (Object payload : payloads) {
                if (payload instanceof Map<?, ?> map && eventName.equals(map.get("event"))) {
                    events.add(toObjectMap(map));
                }
            }

            return events;
        }

        synchronized List<Object> getPayloads() {
            return new ArrayList<>(payloads);
        }

        private int countPayloads(Predicate<Object> predicate) {
            int count = 0;

            for (Object payload : payloads) {
                if (predicate.test(payload)) {
                    count++;
                }
            }

            return count;
        }
    }
}
