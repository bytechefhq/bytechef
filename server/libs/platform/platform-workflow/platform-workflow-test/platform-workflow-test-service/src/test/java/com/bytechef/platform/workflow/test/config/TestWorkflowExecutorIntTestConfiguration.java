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

package com.bytechef.platform.workflow.test.config;

import static com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants.CASE_FALSE;
import static com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants.CASE_TRUE;
import static com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants.CONDITION;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.domain.DeferredEvaluationParameterKeys;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.repository.WorkflowRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactoryImpl;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRef;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ActionDefinitionServiceImpl;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionServiceImpl;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionServiceImpl;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionServiceImpl;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.cache.WorkflowCacheManagerImpl;
import com.bytechef.platform.configuration.facade.WorkflowEvaluationInputsFacade;
import com.bytechef.platform.configuration.facade.WorkflowEvaluationInputsFacadeImpl;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacadeImpl;
import com.bytechef.platform.configuration.repository.WorkflowNodeTestOutputRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationConnectionRepository;
import com.bytechef.platform.configuration.repository.WorkflowTestConfigurationRepository;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputServiceImpl;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationServiceImpl;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.task.dispatcher.TaskDispatcherDefinitionFactory;
import com.bytechef.platform.workflow.task.dispatcher.TaskDispatcherDefinitionRegistry;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionServiceImpl;
import com.bytechef.platform.workflow.task.dispatcher.subflow.PendingSubflowRequest;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.task.dispatcher.callaiagent.CallAiAgentTaskDispatcherDefinitionFactory;
import com.bytechef.task.dispatcher.condition.ConditionTaskDispatcherDefinitionFactory;
import com.bytechef.task.dispatcher.fork.join.ForkJoinTaskDispatcherDefinitionFactory;
import com.bytechef.task.dispatcher.loop.LoopTaskDispatcherDefinitionFactory;
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcherDefinitionFactory;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcherDefinitionFactory;
import com.bytechef.tenant.concurrent.TenantTaskDecorator;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.MethodExecutor;
import org.springframework.expression.TypedValue;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@Configuration
@EnableAutoConfiguration
@EnableCaching
@EnableConfigurationProperties(ApplicationProperties.class)
@Import({
    CallAiAgentTaskDispatcherDefinitionFactory.class, ConditionTaskDispatcherDefinitionFactory.class,
    ExecutionServiceFactoryImpl.class, JobFacadeFactoryImpl.class,
    ForkJoinTaskDispatcherDefinitionFactory.class, LoopTaskDispatcherDefinitionFactory.class,
    JacksonConfiguration.class, LiquibaseConfiguration.class,
    ParallelTaskDispatcherDefinitionFactory.class, PostgreSQLContainerConfiguration.class,
    SubflowTaskDispatcherDefinitionFactory.class,
    TestWorkflowExecutorIntTestConfiguration.TestWorkflowExecutorIntTestJdbcConfiguration.class,
    WorkflowTestConfiguration.class
})
public class TestWorkflowExecutorIntTestConfiguration {

    public static final String AI_AGENT_RESPONSE = "AI agent response";
    public static final String APPROVAL_UNAVAILABLE_RESULT = "Approval is not available in this test run";
    public static final String COMPONENT_NAME = "testComponent";
    public static final String COMPONENT_TITLE = "Test Component";
    public static final String DISABLED_COMPONENT_NAME = "disabledComponent";
    public static final String EVALUATION_PROBE = "evaluationProbe";
    public static final String EVALUATION_PROBE_EXPRESSION = "=" + EVALUATION_PROBE + "()";
    public static final String FAILED_TASK_MESSAGE = "Task failed on purpose";
    public static final String GATE = "gate";
    public static final String PROVIDER_ERROR_MESSAGE = "The model is overloaded";
    public static final String STREAMED_CHUNK = "streamed";
    public static final String SUSPEND_TEST_COMPONENT_NAME = "suspendTest";
    public static final String TOOL_INPUT = "{\"query\": \"weather\"}";
    public static final String TOOL_NAME = "search";
    public static final String TOOL_OUTPUT = "Sunny";

    static {
        DeferredEvaluationParameterKeys.register(CONDITION + "/", CASE_TRUE, CASE_FALSE);
    }

    private static final ComponentDefinition COMPONENT_DEFINITION = ComponentDsl.component(COMPONENT_NAME)
        .title(COMPONENT_TITLE)
        .actions(
            ComponentDsl.action("block")
                .title("Block"),
            ComponentDsl.action("echo")
                .title("Echo"),
            ComponentDsl.action("fail")
                .title("Fail"),
            ComponentDsl.action("stream")
                .title("Stream"))
        .triggers(
            ComponentDsl.trigger("start")
                .title("Start")
                .type(TriggerType.STATIC_WEBHOOK));

    @Bean
    ActionDefinitionFacade actionDefinitionFacade() {
        return mock(ActionDefinitionFacade.class);
    }

    @Bean
    ActionDefinitionService actionDefinitionService(
        ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory) {

        return new ActionDefinitionServiceImpl(componentDefinitionRegistry, contextFactory, List.of());
    }

    @Bean
    AiAgentCalls aiAgentCalls() {
        return new AiAgentCalls();
    }

    @Bean
    ClusterElementDefinitionFacade clusterElementDefinitionFacade() {
        return mock(ClusterElementDefinitionFacade.class);
    }

    @Bean
    ClusterElementDefinitionService clusterElementDefinitionService(
        ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory) {

        return new ClusterElementDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, List.of(), mock());
    }

    @Bean
    ComponentDefinitionRegistry componentDefinitionRegistry(
        ApplicationProperties applicationProperties, List<ComponentHandler> componentHandlers) {

        return new ComponentDefinitionRegistry(applicationProperties, componentHandlers, List::of, List.of());
    }

    @Bean
    ComponentDefinitionService componentDefinitionService(
        ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory) {

        return new ComponentDefinitionServiceImpl(List.of(), componentDefinitionRegistry, contextFactory, List.of());
    }

    @Bean
    ContextFactory contextFactory() {
        return mock(ContextFactory.class);
    }

    @Bean
    EvaluationProbe evaluationProbe() {
        return new EvaluationProbe();
    }

    @Bean
    Evaluator evaluator(EvaluationProbe evaluationProbe) {
        return SpelEvaluator.builder()
            .methodExecutor(EVALUATION_PROBE, evaluationProbe)
            .build();
    }

    @Bean(name = "syncWorkerExecutor")
    TaskExecutor syncWorkerExecutor() {
        SimpleAsyncTaskExecutor syncWorkerExecutor = new SimpleAsyncTaskExecutor("sync-worker-");

        syncWorkerExecutor.setTaskDecorator(new TenantTaskDecorator());

        return syncWorkerExecutor;
    }

    @Bean(name = "testRunExecutor")
    TaskExecutor testRunExecutor() {
        SimpleAsyncTaskExecutor testRunExecutor = new SimpleAsyncTaskExecutor("test-run-");

        ContextPropagatingTaskDecorator contextPropagatingTaskDecorator = new ContextPropagatingTaskDecorator();
        TenantTaskDecorator tenantTaskDecorator = new TenantTaskDecorator();

        testRunExecutor.setTaskDecorator(
            runnable -> tenantTaskDecorator.decorate(contextPropagatingTaskDecorator.decorate(runnable)));

        return testRunExecutor;
    }

    @Bean
    SubflowAiAgentDataSource subflowAiAgentDataSource() {
        SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);

        when(subflowAiAgentDataSource.resolveAgent(anyString(), any(), anyBoolean())).thenAnswer(
            invocation -> new ResolvedAiAgent(invocation.getArgument(0), "Agent", "Agent"));

        return subflowAiAgentDataSource;
    }

    @Bean
    SubflowDataSource subflowDataSource() {
        return mock(SubflowDataSource.class);
    }

    @Bean
    SubflowResolver subflowResolver() {
        return (workflowUuid, triggerName, editorEnvironment) -> new Subflow(workflowUuid, triggerName);
    }

    @Bean
    TaskDispatcherDefinitionService taskDispatcherDefinitionService(
        ObjectProvider<TaskDispatcherDefinitionFactory> taskDispatcherDefinitionFactories) {

        return new TaskDispatcherDefinitionServiceImpl(
            new TaskDispatcherDefinitionRegistry(
                taskDispatcherDefinitionFactories.orderedStream()
                    .toList()));
    }

    @Bean
    SuspendTestCalls suspendTestCalls() {
        return new SuspendTestCalls();
    }

    @Bean
    TaskGates taskGates() {
        return new TaskGates();
    }

    @Bean
    WorkflowScopeDataStorage workflowScopeDataStorage() {
        return new WorkflowScopeDataStorage();
    }

    @Bean
    TaskHandlerRegistry taskHandlerRegistry(
        AiAgentCalls aiAgentCalls, ComponentDefinitionRegistry componentDefinitionRegistry,
        ContextFactory contextFactory, SuspendTestCalls suspendTestCalls, TaskGates taskGates,
        WorkflowScopeDataStorage workflowScopeDataStorage) {

        Map<String, TaskHandler<?>> taskHandlers = new HashMap<>(getAiAgentTaskHandlers(aiAgentCalls, taskGates));

        taskHandlers.put(
            SUSPEND_TEST_COMPONENT_NAME + "/v1/callWorkflows",
            taskExecution -> callWorkflows(taskExecution, suspendTestCalls));
        taskHandlers.put(
            COMPONENT_NAME + "/v1/disabledModel", taskExecution -> {
                ActionDefinitionService actionDefinitionService = new ActionDefinitionServiceImpl(
                    componentDefinitionRegistry, contextFactory,
                    List.of(componentName -> !componentName.equals(DISABLED_COMPONENT_NAME)));

                WorkflowTask workflowTask = taskExecution.getWorkflowTask();

                return actionDefinitionService.executePerform(
                    "unknownComponent", 1, "chat", null, null, null, null, null, Map.of(), Map.of(),
                    workflowTask.getExtensions(), null, true, null, null, null, null);
            });
        taskHandlers.putAll(Map.of(
            "approval/v1/requestApproval", TestWorkflowExecutorIntTestConfiguration::getParameters,
            "dataStorage/v1/appendValueToList", taskExecution -> {
                workflowScopeDataStorage.append(
                    MapUtils.getRequiredString(taskExecution.getParameters(), "key"),
                    MapUtils.get(taskExecution.getParameters(), "value"));

                return null;
            },
            "dataStorage/v1/getValue", taskExecution -> workflowScopeDataStorage.get(
                MapUtils.getRequiredString(taskExecution.getParameters(), "key")),
            "logger/v1/info", taskExecution -> null,
            COMPONENT_NAME + "/v1/block", taskExecution -> {
                TaskGate taskGate = taskGates.get(MapUtils.getRequiredString(taskExecution.getParameters(), GATE));

                taskGate.pass();

                return getParameters(taskExecution);
            },
            COMPONENT_NAME + "/v1/echo", TestWorkflowExecutorIntTestConfiguration::getParameters,
            COMPONENT_NAME + "/v1/fail", taskExecution -> {
                throw new IllegalStateException(FAILED_TASK_MESSAGE);
            },
            COMPONENT_NAME + "/v1/stream", taskExecution -> (SseEmitterHandler) sseEmitter -> {
                sseEmitter.send(Map.of("chunk", STREAMED_CHUNK));
                sseEmitter.complete();
            },
            SUSPEND_TEST_COMPONENT_NAME + "/v1/requestApproval", taskExecution -> {
                Map<String, ?> metadata = taskExecution.getMetadata();

                if (!metadata.containsKey(MetadataConstants.PAUSABLE_TEST_RUN)) {
                    return APPROVAL_UNAVAILABLE_RESULT;
                }

                return new Suspend(
                    Map.of(MetadataConstants.TEST_RUN_INTERACTION, Map.of("type", "approval_request")), null);
            },
            SUSPEND_TEST_COMPONENT_NAME + "/v1/suspend", taskExecution -> {
                suspendTestCalls.increment();

                Map<String, ?> metadata = taskExecution.getMetadata();

                if (metadata.containsKey(MetadataConstants.RESUME_DATA)) {
                    return metadata.get(MetadataConstants.RESUME_DATA);
                }

                return new Suspend(new HashMap<>(taskExecution.getParameters()), null);
            }));

        return type -> {
            TaskHandler<?> taskHandler = taskHandlers.get(type);

            if (taskHandler == null) {
                throw new IllegalArgumentException("No task handler registered for type " + type);
            }

            return taskHandler;
        };
    }

    @Bean
    EditorTempFileStorage editorTempFileStorage() {
        return mock(EditorTempFileStorage.class);
    }

    @Bean
    TempFileStorage tempFileStorage() {
        return mock(TempFileStorage.class);
    }

    @Bean
    ComponentHandler aiAgentComponentHandler() {
        return () -> ComponentDsl.component("aiAgent")
            .title("AI Agent")
            .actions(
                ComponentDsl.action("chat")
                    .title("Chat"),
                ComponentDsl.action("streamChat")
                    .title("Chat (stream)"));
    }

    @Bean
    ComponentHandler approvalComponentHandler() {
        return () -> ComponentDsl.component("approval")
            .title("Approval")
            .actions(
                ComponentDsl.action("requestApproval")
                    .title("Request Approval"));
    }

    @Bean
    ComponentHandler dataStorageComponentHandler() {
        return () -> ComponentDsl.component("dataStorage")
            .title("Data Storage")
            .actions(
                ComponentDsl.action("appendValueToList")
                    .title("Append Value to List"),
                ComponentDsl.action("getValue")
                    .title("Get Value"));
    }

    @Bean
    ComponentHandler loggerComponentHandler() {
        return () -> ComponentDsl.component("logger")
            .title("Logger")
            .actions(
                ComponentDsl.action("info")
                    .title("Info"));
    }

    @Bean
    ComponentHandler suspendTestComponentHandler() {
        return () -> ComponentDsl.component(SUSPEND_TEST_COMPONENT_NAME)
            .title("Suspend Test")
            .actions(
                ComponentDsl.action("callWorkflows")
                    .title("Call Workflows"),
                ComponentDsl.action("requestApproval")
                    .title("Request Approval"),
                ComponentDsl.action("suspend")
                    .title("Suspend"));
    }

    @Bean
    ComponentHandler testComponentHandler() {
        return () -> COMPONENT_DEFINITION;
    }

    @Bean
    TriggerDefinitionFacade triggerDefinitionFacade() {
        return mock(TriggerDefinitionFacade.class);
    }

    @Bean
    TriggerDefinitionService triggerDefinitionService(
        ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory,
        ApplicationEventPublisher applicationEventPublisher) {

        return new TriggerDefinitionServiceImpl(
            componentDefinitionRegistry, contextFactory, applicationEventPublisher, List.of());
    }

    @Bean
    WorkflowCacheManager workflowCacheManager(CacheManager cacheManager, WorkflowService workflowService) {
        return new WorkflowCacheManagerImpl(cacheManager, workflowService);
    }

    @Bean
    WorkflowNodeOutputFacade workflowNodeOutputFacade(
        ActionDefinitionFacade actionDefinitionFacade, ActionDefinitionService actionDefinitionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService, Evaluator evaluator,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TriggerDefinitionFacade triggerDefinitionFacade, TriggerDefinitionService triggerDefinitionService,
        WorkflowCacheManager workflowCacheManager, WorkflowEvaluationInputsFacade workflowEvaluationInputsFacade,
        WorkflowService workflowService, WorkflowNodeTestOutputService workflowNodeTestOutputService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        return new WorkflowNodeOutputFacadeImpl(
            actionDefinitionFacade, actionDefinitionService, clusterElementDefinitionFacade,
            clusterElementDefinitionService, evaluator, taskDispatcherDefinitionService, triggerDefinitionFacade,
            triggerDefinitionService, workflowCacheManager, workflowEvaluationInputsFacade, workflowService,
            workflowNodeTestOutputService, workflowTestConfigurationService);
    }

    @Bean
    WorkflowEvaluationInputsFacade workflowEvaluationInputsFacade(
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        return new WorkflowEvaluationInputsFacadeImpl(
            workflowVariablesResolverObjectProvider, workflowTestConfigurationService);
    }

    @Bean
    WorkflowNodeTestOutputService workflowNodeTestOutputService(
        CacheManager cacheManager, WorkflowNodeTestOutputRepository workflowNodeTestOutputRepository) {

        return new WorkflowNodeTestOutputServiceImpl(cacheManager, workflowNodeTestOutputRepository);
    }

    @Bean
    WorkflowService workflowService(
        CacheManager cacheManager, List<WorkflowCrudRepository> workflowCrudRepositories,
        List<WorkflowRepository> workflowRepositories) {

        return new WorkflowServiceImpl(cacheManager, workflowCrudRepositories, workflowRepositories);
    }

    @Bean
    WorkflowTestConfigurationService workflowTestConfigurationService(
        WorkflowTestConfigurationRepository workflowTestConfigurationRepository,
        WorkflowTestConfigurationConnectionRepository workflowTestConfigurationConnectionRepository) {

        return new WorkflowTestConfigurationServiceImpl(
            workflowTestConfigurationRepository, workflowTestConfigurationConnectionRepository);
    }

    public static JobSyncExecutor createAwaitGatedJobSyncExecutor(JobSyncExecutor jobSyncExecutor, Runnable awaitGate) {
        JobSyncExecutor awaitGatedJobSyncExecutor = spy(jobSyncExecutor);

        doAnswer(invocation -> {
            awaitGate.run();

            return invocation.callRealMethod();
        }).when(awaitGatedJobSyncExecutor)
            .awaitJobStoppingOnTimeout(anyLong(), any(), any());

        return awaitGatedJobSyncExecutor;
    }

    private static Object callWorkflows(TaskExecution taskExecution, SuspendTestCalls suspendTestCalls) {
        Map<String, ?> metadata = taskExecution.getMetadata();
        Map<String, ?> parameters = taskExecution.getParameters();

        int round = suspendTestCalls.nextRound(Objects.requireNonNull(taskExecution.getId()));

        if (round > MapUtils.getInteger(parameters, "rounds", 1)) {
            Map<?, ?> resumeData = (Map<?, ?>) metadata.get(MetadataConstants.RESUME_DATA);

            if (resumeData.get(MetadataConstants.SUBFLOW_OUTCOMES) instanceof Map<?, ?> subflowOutcomes) {
                return Map.of("outcomes", List.copyOf(subflowOutcomes.values()));
            }

            return Map.of("outcomes", List.of(resumeData));
        }

        return createCallWorkflowsSuspend(
            MapUtils.getRequiredList(parameters, "workflowUuids", String.class),
            MapUtils.getBoolean(parameters, "single", false));
    }

    private static Suspend createCallWorkflowsSuspend(List<String> workflowUuids, boolean single) {
        List<PendingSubflowRequest> pendingSubflowRequests = new ArrayList<>();
        List<String> suspendedToolResults = new ArrayList<>();

        for (String workflowUuid : workflowUuids) {
            String suspendedToolResult = ToolSuspension.newSuspendedToolResult();

            pendingSubflowRequests.add(
                new PendingSubflowRequest(suspendedToolResult, workflowUuid, "newWorkflowCall", Map.of()));
            suspendedToolResults.add(suspendedToolResult);
        }

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(MetadataConstants.SUBFLOW_RESUME, true);
        continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOWS, pendingSubflowRequests);

        if (pendingSubflowRequests.size() == 1) {
            continueParameters.put(SubflowRequestConstants.PENDING_SUBFLOW, pendingSubflowRequests.getFirst());
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULT, suspendedToolResults.getFirst());
        }

        if (!single) {
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, suspendedToolResults);
        }

        return new Suspend(continueParameters, null);
    }

    private static Map<String, TaskHandler<?>> getAiAgentTaskHandlers(AiAgentCalls aiAgentCalls, TaskGates taskGates) {
        return Map.of(
            "aiAgent/v1/chat", taskExecution -> {
                Map<String, ?> metadata = taskExecution.getMetadata();

                AiAgentCalls.Behavior behavior = aiAgentCalls.recordCall(getParameters(taskExecution), metadata);

                return switch (behavior) {
                    case BLOCK -> {
                        TaskGate taskGate = taskGates.get(GATE);

                        taskGate.pass();

                        yield AI_AGENT_RESPONSE;
                    }
                    case FAIL -> throw new IllegalStateException(FAILED_TASK_MESSAGE);
                    case RESPOND, STREAM_UNTIL_TOOL_STEP -> metadata.containsKey(MetadataConstants.RESUME_DATA)
                        ? metadata.get(MetadataConstants.RESUME_DATA) : AI_AGENT_RESPONSE;
                    case CALL_WORKFLOW -> createCallWorkflowsSuspend(List.of(aiAgentCalls.calledWorkflowUuid), false);
                    case SUSPEND -> new Suspend(
                        Map.of(MetadataConstants.TEST_RUN_INTERACTION, Map.of("type", "approval_request")), null);
                };
            },
            "aiAgent/v1/streamChat", taskExecution -> {
                AiAgentCalls.Behavior behavior = aiAgentCalls.recordCall(
                    getParameters(taskExecution), taskExecution.getMetadata());

                ActionContextAware actionContext = mock(ActionContextAware.class);

                if (behavior == AiAgentCalls.Behavior.CALL_WORKFLOW) {
                    Suspend suspend = createCallWorkflowsSuspend(List.of(aiAgentCalls.calledWorkflowUuid), false);

                    when(actionContext.getSuspend()).thenReturn(suspend);
                }

                if (behavior == AiAgentCalls.Behavior.SUSPEND) {
                    when(actionContext.getSuspend()).thenReturn(
                        new Suspend(
                            Map.of(MetadataConstants.TEST_RUN_INTERACTION, Map.of("type", "approval_request")), null));
                }

                return new SuspendAwareSseEmitterHandler(
                    sseEmitter -> streamAiAgentResponse(sseEmitter, taskExecution, behavior, aiAgentCalls),
                    actionContext);
            });
    }

    private static void streamAiAgentResponse(
        SseEmitterHandler.SseEmitter sseEmitter, TaskExecution taskExecution, AiAgentCalls.Behavior behavior,
        AiAgentCalls aiAgentCalls) {

        ClusterElementCallRecorder clusterElementCallRecorder = ClusterElementCallRecorder.getInstance();
        long jobId = Objects.requireNonNull(taskExecution.getJobId());
        long taskExecutionId = Objects.requireNonNull(taskExecution.getId());

        ClusterElementCallRef suspendedCallRef = aiAgentCalls.suspendedCallRef.getAndSet(null);

        if (suspendedCallRef != null) {
            clusterElementCallRecorder.callCompleted(jobId, taskExecutionId, suspendedCallRef, TOOL_OUTPUT);

            sseEmitter.send(AI_AGENT_RESPONSE);
            sseEmitter.complete();

            return;
        }

        if (behavior == AiAgentCalls.Behavior.STREAM_UNTIL_TOOL_STEP) {
            Flux<String> flux = Flux.just(STREAMED_CHUNK)
                .concatWith(aiAgentCalls.createToolStep());

            Disposable disposable = flux.subscribe(sseEmitter::send, sseEmitter::error, sseEmitter::complete);

            sseEmitter.addTimeoutListener(disposable::dispose);

            aiAgentCalls.streamStartedLatch.countDown();

            return;
        }

        sseEmitter.send(STREAMED_CHUNK);

        if (behavior == AiAgentCalls.Behavior.BLOCK) {
            return;
        }

        if (behavior == AiAgentCalls.Behavior.FAIL) {
            sseEmitter.error(new IllegalStateException(PROVIDER_ERROR_MESSAGE));

            return;
        }

        ClusterElementCallRef clusterElementCallRef = clusterElementCallRecorder.callStarted(
            jobId, taskExecutionId, "search1", COMPONENT_NAME, TOOL_NAME, null, TOOL_INPUT);

        if (behavior == AiAgentCalls.Behavior.SUSPEND) {
            clusterElementCallRecorder.callSuspended(jobId, taskExecutionId, "suspended", clusterElementCallRef);

            aiAgentCalls.suspendedCallRef.set(clusterElementCallRef);
        } else {
            clusterElementCallRecorder.callCompleted(jobId, taskExecutionId, clusterElementCallRef, TOOL_OUTPUT);
        }

        sseEmitter.complete();
    }

    private static Map<String, ?> getParameters(TaskExecution taskExecution) {
        return new HashMap<>(taskExecution.getParameters());
    }

    public static final class AiAgentCalls {

        private volatile String calledWorkflowUuid = "";
        private final List<AiAgentCall> calls = new CopyOnWriteArrayList<>();
        private final AtomicReference<Behavior> nextBehavior = new AtomicReference<>(Behavior.RESPOND);
        private volatile CountDownLatch streamCancelledLatch = new CountDownLatch(1);
        private volatile CountDownLatch streamStartedLatch = new CountDownLatch(1);
        private final AtomicReference<ClusterElementCallRef> suspendedCallRef = new AtomicReference<>();
        private final AtomicInteger toolStepCount = new AtomicInteger();
        private volatile Sinks.One<String> toolStepSink = Sinks.one();

        public List<AiAgentCall> get() {
            return List.copyOf(calls);
        }

        public void blockNextCall() {
            nextBehavior.set(Behavior.BLOCK);
        }

        public void callWorkflowNextCall(String workflowUuid) {
            calledWorkflowUuid = workflowUuid;

            nextBehavior.set(Behavior.CALL_WORKFLOW);
        }

        public void failNextCall() {
            nextBehavior.set(Behavior.FAIL);
        }

        public boolean awaitStreamCancelled(long timeout, TimeUnit timeUnit) throws InterruptedException {
            return streamCancelledLatch.await(timeout, timeUnit);
        }

        public boolean isStreamStarted() {
            return streamStartedLatch.getCount() == 0;
        }

        public int releaseToolStep() {
            toolStepSink.tryEmitValue(TOOL_INPUT);

            return toolStepCount.get();
        }

        public void streamNextCallUntilToolStep() {
            nextBehavior.set(Behavior.STREAM_UNTIL_TOOL_STEP);
        }

        public void suspendNextCall() {
            nextBehavior.set(Behavior.SUSPEND);
        }

        public void reset() {
            calls.clear();
            nextBehavior.set(Behavior.RESPOND);
            streamCancelledLatch = new CountDownLatch(1);
            streamStartedLatch = new CountDownLatch(1);
            suspendedCallRef.set(null);
            toolStepCount.set(0);
            toolStepSink = Sinks.one();
        }

        private Mono<String> createToolStep() {
            CountDownLatch currentStreamCancelledLatch = streamCancelledLatch;

            return toolStepSink.asMono()
                .doFinally(signalType -> {
                    if (signalType == SignalType.CANCEL) {
                        currentStreamCancelledLatch.countDown();
                    }
                })
                .map(toolInput -> {
                    toolStepCount.incrementAndGet();

                    return TOOL_OUTPUT;
                });
        }

        private Behavior recordCall(Map<String, ?> parameters, Map<String, ?> metadata) {
            calls.add(new AiAgentCall(new HashMap<>(parameters), new HashMap<>(metadata)));

            return nextBehavior.getAndSet(Behavior.RESPOND);
        }

        @SuppressFBWarnings("EI")
        public record AiAgentCall(Map<String, Object> parameters, Map<String, Object> metadata) {
        }

        private enum Behavior {
            BLOCK, CALL_WORKFLOW, FAIL, RESPOND, STREAM_UNTIL_TOOL_STEP, SUSPEND
        }
    }

    public static final class EvaluationProbe implements MethodExecutor {

        private final AtomicInteger activeCalls = new AtomicInteger();
        private final AtomicInteger armedCalls = new AtomicInteger();
        private final AtomicInteger calls = new AtomicInteger();

        private volatile CountDownLatch firstCallEnteredLatch = new CountDownLatch(1);
        private volatile CountDownLatch firstCallReleaseLatch = new CountDownLatch(0);
        private volatile Mode mode = Mode.PASS;
        private volatile CountDownLatch overlappingCallLatch = new CountDownLatch(1);

        @Override
        public TypedValue execute(EvaluationContext context, Object target, Object... arguments) {
            calls.incrementAndGet();

            Mode currentMode = mode;

            if (currentMode == Mode.BLOCK_FIRST_CALL) {
                blockFirstCall();
            }

            return new TypedValue(EVALUATION_PROBE_EXPRESSION);
        }

        public boolean awaitFirstCallEntered(long timeout, TimeUnit timeUnit) throws InterruptedException {
            return firstCallEnteredLatch.await(timeout, timeUnit);
        }

        public boolean awaitOverlappingCall(long timeout, TimeUnit timeUnit) throws InterruptedException {
            return overlappingCallLatch.await(timeout, timeUnit);
        }

        public int getArmedCalls() {
            return armedCalls.get();
        }

        public int getCalls() {
            return calls.get();
        }

        public void armBlockingFirstCall() {
            firstCallEnteredLatch = new CountDownLatch(1);
            firstCallReleaseLatch = new CountDownLatch(1);
            overlappingCallLatch = new CountDownLatch(1);

            armedCalls.set(0);

            mode = Mode.BLOCK_FIRST_CALL;
        }

        public void releaseFirstCall() {
            firstCallReleaseLatch.countDown();
        }

        public void reset() {
            mode = Mode.PASS;

            calls.set(0);

            firstCallReleaseLatch.countDown();
        }

        private void blockFirstCall() {
            if (activeCalls.incrementAndGet() > 1) {
                overlappingCallLatch.countDown();
            }

            try {
                if (armedCalls.incrementAndGet() == 1) {
                    firstCallEnteredLatch.countDown();

                    if (!firstCallReleaseLatch.await(30, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The first probed evaluation was never released");
                    }
                }
            } catch (InterruptedException interruptedException) {
                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();
            } finally {
                activeCalls.decrementAndGet();
            }
        }

        private enum Mode {
            BLOCK_FIRST_CALL, PASS
        }
    }

    public static final class SuspendTestCalls {

        private final AtomicInteger calls = new AtomicInteger();
        private final Map<Long, AtomicInteger> rounds = new ConcurrentHashMap<>();

        public int get() {
            return calls.get();
        }

        public void reset() {
            calls.set(0);
            rounds.clear();
        }

        private int nextRound(long taskExecutionId) {
            AtomicInteger round = rounds.computeIfAbsent(taskExecutionId, key -> new AtomicInteger());

            return round.incrementAndGet();
        }

        private void increment() {
            calls.incrementAndGet();
        }
    }

    public static final class TaskGate {

        private final CountDownLatch enteredLatch = new CountDownLatch(1);
        private final AtomicBoolean interrupted = new AtomicBoolean();
        private final CountDownLatch releaseLatch = new CountDownLatch(1);

        public boolean awaitEntered(long timeout, TimeUnit timeUnit) throws InterruptedException {
            return enteredLatch.await(timeout, timeUnit);
        }

        public boolean isEntered() {
            return enteredLatch.getCount() == 0;
        }

        public boolean isInterrupted() {
            return interrupted.get();
        }

        public void release() {
            releaseLatch.countDown();
        }

        private void pass() {
            enteredLatch.countDown();

            try {
                if (!releaseLatch.await(30, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The task gate was never released");
                }
            } catch (InterruptedException interruptedException) {
                interrupted.set(true);

                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();

                throw new IllegalStateException("The task gate was interrupted", interruptedException);
            }
        }
    }

    public static final class TaskGates {

        private final Map<String, TaskGate> gates = new ConcurrentHashMap<>();

        public TaskGate get(String name) {
            return gates.computeIfAbsent(name, key -> new TaskGate());
        }

        public void reset() {
            for (TaskGate taskGate : gates.values()) {
                taskGate.release();
            }

            gates.clear();
        }
    }

    public static final class WorkflowScopeDataStorage {

        private static final int MAX_VALUE_SIZE_IN_BYTES = 409600;

        private final Map<String, Object> values = new ConcurrentHashMap<>();

        @SuppressWarnings("unchecked")
        public void append(String key, Object value) {
            List<Object> list;

            if (values.get(key) instanceof List<?> currentList) {
                list = (List<Object>) currentList;
            } else {
                list = new ArrayList<>();
            }

            list.add(value);

            int size = JsonUtils.writeValueAsBytes(list).length;

            if (size > MAX_VALUE_SIZE_IN_BYTES) {
                throw new IllegalArgumentException("Value size exceeds 400KB limit per key. Actual: " + size);
            }

            values.put(key, list);
        }

        public Object get(String key) {
            return values.get(key);
        }

        public void reset() {
            values.clear();
        }
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    public static class TestWorkflowExecutorIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

        private final ObjectMapper objectMapper;

        @SuppressFBWarnings("EI2")
        public TestWorkflowExecutorIntTestJdbcConfiguration(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected List<?> userConverters() {
            return List.of(
                new MapWrapperToStringConverter(objectMapper), new StringToMapWrapperConverter(objectMapper),
                new StringToWorkflowTaskConverter(objectMapper), new WorkflowTaskToStringConverter(objectMapper));
        }
    }
}
