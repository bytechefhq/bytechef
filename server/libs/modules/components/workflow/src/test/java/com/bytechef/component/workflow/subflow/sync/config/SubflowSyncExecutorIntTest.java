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

package com.bytechef.component.workflow.subflow.sync.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory.ChildJobTarget;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SubflowSyncExecutorIntTest {

    private static final long CALLED_PROJECT_DEPLOYMENT_ID = 42L;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();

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

    private static final long MISSING_JOB_ID = 987654321L;

    private final ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);
    private final List<Long> createdJobIds = new CopyOnWriteArrayList<>();
    private final Map<Long, Long> jobPrincipalIds = new ConcurrentHashMap<>();
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);
    private final SubflowResolver subflowResolver = mock(SubflowResolver.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private JobService jobService;
    private SubflowSyncExecutor subflowSyncExecutor;

    @BeforeEach
    void beforeEach() {
        TenantContext.setCurrentTenantId("public");

        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, JSON_MAPPER)) {

            @Override
            public Job create(JobParametersDTO jobParametersDTO, Workflow workflow) {
                Job job = super.create(jobParametersDTO, workflow);

                createdJobIds.add(job.getId());

                return job;
            }
        };

        when(principalJobFacade.createSyncJob(any(), anyLong(), eq(PlatformType.AUTOMATION))).thenAnswer(invocation -> {
            JobParametersDTO jobParametersDTO = invocation.getArgument(0);

            Job job =
                jobService.create(jobParametersDTO, workflowService.getWorkflow(jobParametersDTO.getWorkflowId()));

            jobPrincipalIds.put(Objects.requireNonNull(job.getId()), invocation.getArgument(1));

            return job;
        });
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

        when(subflowResolver.resolveSubflow("tool-uuid", "newWorkflowCall", false))
            .thenReturn(new Subflow("tool", "trigger_1"));

        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider = emptyObjectProvider();

        when(principalJobFacadeProvider.getObject()).thenReturn(principalJobFacade);

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
        ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

        agent.setMaxSubflowDepth(3);

        WorkflowSubflowSyncExecutorConfiguration workflowSubflowSyncExecutorConfiguration =
            new WorkflowSubflowSyncExecutorConfiguration();

        subflowSyncExecutor = workflowSubflowSyncExecutorConfiguration.subflowSyncExecutor(
            applicationProperties, childJobPrincipalFactory,
            new ContextServiceImpl(new InMemoryContextRepository()), mock(CounterService.class),
            new TaskFileStorageImpl(new Base64FileStorageService()), new MockEnvironment(), SpelEvaluator.create(),
            mock(ApplicationEventPublisher.class), new ExecutionServiceFactoryImpl(), new JobFacadeFactoryImpl(),
            jobService, principalJobFacadeProvider, emptyObjectProvider(), mock(SubflowAiAgentDataSource.class),
            subflowResolver, List.of(), new TaskExecutionServiceImpl(taskExecutionRepository), taskHandlers::get,
            workflowService, mock(WorkflowTestConfigurationService.class));
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testExecuteReturnsTheResultOfAWorkflowThatTheCalledWorkflowCalls() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        assertThat(execute()).isEqualTo(Map.of("result", "hi"));
        assertThat(jobPrincipalIds).containsValue(CALLED_PROJECT_DEPLOYMENT_ID);
    }

    @Test
    void testExecuteFailsWhenAWorkflowThatTheCalledWorkflowCallsFails() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", """
            {"name": "fail_1", "type": "test/v1/fail", "parameters": {}}
            """, "");

        assertThatThrownBy(this::execute).hasMessageContaining("The called step failed.");
    }

    @Test
    void testAWorkflowCalledByAnAppRunIsMarkedAtEveryDepth() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        long callerJobId = saveCallerJob(Map.of("startedFromApp", true, "startedBy", "ada"));

        assertThat(execute(callerJobId)).isEqualTo(Map.of("result", "hi"));

        List<Job> calledJobs = getCalledJobs(callerJobId);

        assertThat(calledJobs).hasSize(2);
        assertThat(calledJobs)
            .allSatisfy(calledJob -> {
                assertThat(calledJob.getMetadata("startedFromApp")).isEqualTo(true);
                assertThat(calledJob.getMetadata("startedBy")).isNull();
            });
    }

    @Test
    void testAWorkflowCalledByAnotherRunIsNotMarked() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        long callerJobId = saveCallerJob(Map.of());

        execute(callerJobId);

        assertThat(getCalledJobs(callerJobId))
            .hasSize(2)
            .allSatisfy(calledJob -> assertThat(calledJob.getMetadata("startedFromApp")).isNull());
    }

    @Test
    void testAWorkflowCalledWithoutARunIsNotMarked() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        execute();

        assertThat(getCalledJobs(null))
            .hasSize(2)
            .allSatisfy(calledJob -> assertThat(calledJob.getMetadata("startedFromApp")).isNull());
    }

    @Test
    void testACallOfARunThatCannotBeFoundIsRefused() {
        addWorkflow("tool", CALL_TASK, CALLER_OUTPUT);
        addWorkflow("called-deployed", CALLED_ECHO_TASK, CALLED_OUTPUT);

        assertThatThrownBy(() -> execute(MISSING_JOB_ID))
            .hasMessageContaining("The workflow can't be called because the calling run could not be read.");
        assertThat(createdJobIds).isEmpty();
    }

    @Test
    void testAnEditorRunThatCannotBeFoundCallsAWorkflow() {
        addWorkflow("tool", CALLED_ECHO_TASK, CALLED_OUTPUT);

        when(subflowResolver.resolveSubflow("tool-uuid", "newWorkflowCall", true))
            .thenReturn(new Subflow("tool", "trigger_1"));

        Object result = execute(Map.of("text", "hi"), true, MISSING_JOB_ID);

        assertThat(result).isEqualTo(Map.of("answer", "hi"));
        assertThat(getCalledJobs(null))
            .singleElement()
            .satisfies(calledJob -> assertThat(calledJob.getMetadata("startedFromApp")).isNull());
    }

    private Object execute() {
        return execute(null);
    }

    private Object execute(@Nullable Long callerJobId) {
        return execute(Map.of(), false, callerJobId);
    }

    private Object execute(Map<String, ?> inputs, boolean editorEnvironment, @Nullable Long callerJobId) {
        return assertTimeoutPreemptively(
            Duration.ofSeconds(10), () -> TenantContext.callWithTenantId(
                "public",
                () -> subflowSyncExecutor.execute(
                    "tool-uuid", "newWorkflowCall", inputs, editorEnvironment, callerJobId, null)));
    }

    private List<Job> getCalledJobs(@Nullable Long callerJobId) {
        return createdJobIds.stream()
            .filter(jobId -> !Objects.equals(jobId, callerJobId))
            .map(jobService::getJob)
            .toList();
    }

    private long saveCallerJob(Map<String, ?> metadata) {
        Job job = jobService.create(
            new JobParametersDTO("tool", Map.of(), metadata), workflowService.getWorkflow("tool"));

        return Objects.requireNonNull(job.getId());
    }

    private void addWorkflow(String workflowId, String tasks, String outputs) {
        Workflow workflow = new Workflow(
            workflowId, """
                {"label": "%s", "triggers": [], "tasks": [%s], "outputs": [%s]}\
                """.formatted(workflowId, tasks, outputs),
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
