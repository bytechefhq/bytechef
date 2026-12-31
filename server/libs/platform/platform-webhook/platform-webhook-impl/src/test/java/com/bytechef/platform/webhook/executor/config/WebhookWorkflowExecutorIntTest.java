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

package com.bytechef.platform.webhook.executor.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactoryImpl;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutorImpl;
import com.bytechef.platform.webhook.executor.WebhookWorkflowSyncExecutor;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory.ChildJobTarget;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WebhookWorkflowExecutorIntTest {

    private static final long CALLED_PROJECT_DEPLOYMENT_ID = 42L;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();
    private static final long PROJECT_DEPLOYMENT_ID = 7L;

    private static final String CALL_TASK =
        """
            {"name": "subflow_1", "type": "subflow/v1", "parameters": {"workflowUuid": "called-uuid", "inputs": {"text": "hi"}}}
            """;
    private static final String CALLED_ECHO_TASK = """
        {"name": "echo_1", "type": "test/v1/echo", "parameters": {"value": "${trigger_1.text}"}}
        """;
    private static final String CALLED_OUTPUT = """
        {"name": "answer", "value": "${echo_1}"}
        """;
    private static final String CALLER_OUTPUT = """
        {"name": "result", "value": "${subflow_1.answer}"}
        """;

    private static final WorkflowExecutionId WORKFLOW_EXECUTION_ID = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, PROJECT_DEPLOYMENT_ID, "caller-uuid", "trigger_1");

    private final ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);
    private final Map<Long, Long> jobPrincipalIds = new ConcurrentHashMap<>();
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);
    private final SubflowResolver subflowResolver = mock(SubflowResolver.class);
    private final WebhookWorkflowSyncExecutor webhookWorkflowSyncExecutor = mock(WebhookWorkflowSyncExecutor.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private JobService jobService;
    private WebhookWorkflowExecutor webhookWorkflowExecutor;

    @BeforeEach
    void beforeEach() {
        TenantContext.setCurrentTenantId("public");

        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        jobService = new JobServiceImpl(
            new InMemoryJobRepository(taskExecutionRepository, JSON_MAPPER));

        when(principalJobFacade.createSyncJob(any(), anyLong(), eq(PlatformType.AUTOMATION)))
            .thenAnswer(this::createJob);
        when(principalJobFacade.createSyncJob(any(), anyLong(), eq(PlatformType.AUTOMATION), any()))
            .thenAnswer(this::createJob);
        when(childJobPrincipalFactory.createChildJob(anyLong(), any())).thenAnswer(invocation -> {
            JobParametersDTO jobParametersDTO = invocation.getArgument(1);

            Job job = jobService.create(jobParametersDTO, workflowService.getWorkflow("called-deployed"));

            return job.getId();
        });
        when(subflowResolver.resolveSubflow("called-uuid", "newWorkflowCall", false))
            .thenReturn(new Subflow("called-latest", "trigger_1"));
        when(childJobPrincipalFactory.fetchPrincipalLinkedTarget(anyLong(), eq("called-latest")))
            .thenReturn(Optional.of(new ChildJobTarget(CALLED_PROJECT_DEPLOYMENT_ID, "called-deployed")));

        Map<String, TaskHandler<?>> taskHandlers = Map.of(
            "test/v1/echo", taskExecution -> taskExecution.getParameters()
                .get("value"),
            "test/v1/fail", taskExecution -> {
                throw new IllegalStateException("The called step failed.");
            });

        JobPrincipalAccessor jobPrincipalAccessor = mock(JobPrincipalAccessor.class);

        when(jobPrincipalAccessor.getWorkflowId(PROJECT_DEPLOYMENT_ID, "caller-uuid")).thenReturn("caller");

        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = mock(JobPrincipalAccessorRegistry.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION))
            .thenReturn(jobPrincipalAccessor);

        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(new TriggerOutput(Map.of(), null, false));

        WebhookConfiguration webhookConfiguration = new WebhookConfiguration();

        webhookWorkflowExecutor = webhookConfiguration.webhookExecutor(
            new ConcurrentMapCacheManager(), mock(SubflowAiAgentDataSource.class), childJobPrincipalFactory,
            new ContextServiceImpl(new InMemoryContextRepository()), mock(CounterService.class),
            new TaskFileStorageImpl(new Base64FileStorageService()), new MockEnvironment(), SpelEvaluator.create(),
            mock(ApplicationEventPublisher.class), jobPrincipalAccessorRegistry, principalJobFacade,
            new ExecutionServiceFactoryImpl(), new JobFacadeFactoryImpl(), emptyObjectProvider(), jobService, List.of(),
            mock(SseStreamBridgeRegistry.class), emptyObjectProvider(), subflowResolver,
            new TaskExecutionServiceImpl(taskExecutionRepository), new SyncTaskExecutor(), taskHandlers::get,
            mock(TriggerDefinitionService.class), webhookWorkflowSyncExecutor, workflowService);
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testExecuteSyncReturnsTheResultOfACalledWorkflow() {
        addWorkflow("caller", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        Object outputs = executeSync();

        assertThat(outputs).isEqualTo(Map.of("result", "hi"));
        assertThat(jobPrincipalIds).containsValues(PROJECT_DEPLOYMENT_ID, CALLED_PROJECT_DEPLOYMENT_ID)
            .hasSize(2);
    }

    @Test
    void testExecuteSyncFailsWhenACalledWorkflowFails() {
        addWorkflow("caller", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", """
            {"name": "fail_1", "type": "test/v1/fail", "parameters": {}}
            """, "");

        assertThatThrownBy(this::executeSync).hasMessageContaining("The called step failed.");
    }

    @Test
    void testExecuteSyncFailsWhenACalledWorkflowWouldPause() {
        addWorkflow("caller", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", """
            {"name": "approval_1", "type": "approval/v1/requestApproval", "parameters": {}}
            """, "");

        assertThatThrownBy(this::executeSync).hasMessageContaining(
            WebhookWorkflowExecutorImpl.suspendingTaskMessage("approval_1", "approval/v1/requestApproval"));
    }

    @Test
    void testExecuteSyncKeepsTheExceptionOfARefusedRun() {
        addWorkflow("caller", CALL_TASK, CALLER_OUTPUT);

        when(principalJobFacade.createSyncJob(any(), anyLong(), any(), any()))
            .thenThrow(RunLimitExceededException.ofConcurrentRuns());

        assertThatThrownBy(this::executeSync).isInstanceOf(RunLimitExceededException.class);
    }

    @Test
    void testOnlyTheFirstItemOfASyncRequestCanBeRefused() {
        addWorkflow("caller", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(
            new TriggerOutput(List.of(Map.of("item", 1), Map.of("item", 2), Map.of("item", 3)), null, false));

        assertThat(executeSync()).isEqualTo(
            List.of(Map.of("result", "hi"), Map.of("result", "hi"), Map.of("result", "hi")));

        verify(principalJobFacade).createSyncJob(
            any(), eq(PROJECT_DEPLOYMENT_ID), eq(PlatformType.AUTOMATION), eq(JobStartSource.REQUEST));
        verify(principalJobFacade, times(2)).createSyncJob(
            any(), eq(PROJECT_DEPLOYMENT_ID), eq(PlatformType.AUTOMATION), eq(JobStartSource.REQUEST_ITEM));
    }

    private Object executeSync() {
        return webhookWorkflowExecutor.executeSync(
            WORKFLOW_EXECUTION_ID, new WebhookRequest(Map.of(), Map.of(), null, WebhookMethod.POST));
    }

    private Job createJob(InvocationOnMock invocation) {
        JobParametersDTO jobParametersDTO = invocation.getArgument(0);

        Job job = jobService.create(jobParametersDTO, workflowService.getWorkflow(jobParametersDTO.getWorkflowId()));

        jobPrincipalIds.put(Objects.requireNonNull(job.getId()), invocation.getArgument(1));

        return job;
    }

    private void addWorkflow(String workflowId, String tasks, String outputs) {
        Workflow workflow = new Workflow(
            workflowId,
            """
                {"label": "%s", "triggers": [{"name": "trigger_1", "type": "test/v1/trigger", "parameters": {"timeout": 5000}}], "tasks": [%s], "outputs": [%s]}\
                """
                .formatted(workflowId, tasks, outputs),
            Workflow.Format.JSON);

        when(workflowService.getWorkflow(workflowId)).thenReturn(workflow);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyObjectProvider() {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.orderedStream()).thenReturn(Stream.empty());

        return objectProvider;
    }
}
