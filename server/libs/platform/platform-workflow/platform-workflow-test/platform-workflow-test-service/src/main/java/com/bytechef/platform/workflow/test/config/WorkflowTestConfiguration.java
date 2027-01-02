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

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.ControlTaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactory;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryCounterRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.atlas.worker.task.handler.TaskDispatcherAdapterFactory;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolver;
import com.bytechef.component.map.MapTaskDispatcherAdapterTaskHandler;
import com.bytechef.component.map.constant.MapConstants;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.facade.WorkflowEvaluationInputsFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.job.sync.file.storage.InMemoryTaskFileStorage;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.facade.InMemoryTaskStateFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.test.coordinator.task.completion.PausableTestRunSuspendTaskCompletionHandler;
import com.bytechef.platform.workflow.test.coordinator.task.dispatcher.TestTaskDispatcherPreSendProcessor;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacadeImpl;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutorImpl;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import com.bytechef.platform.workflow.test.service.TransientTestWorkflowService;
import com.bytechef.platform.workflow.test.subflow.TestRunChildJobPrincipalFactory;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentBatchFailureListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowLaunchListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.AgentSubflowResumeListener;
import com.bytechef.task.dispatcher.agentsubflow.event.listener.StoppedAgentApplicationEventListener;
import com.bytechef.task.dispatcher.approval.WaitForApprovalTaskDispatcher;
import com.bytechef.task.dispatcher.branch.BranchTaskDispatcher;
import com.bytechef.task.dispatcher.branch.completion.BranchTaskCompletionHandler;
import com.bytechef.task.dispatcher.callaiagent.CallAiAgentTaskDispatcher;
import com.bytechef.task.dispatcher.condition.ConditionTaskDispatcher;
import com.bytechef.task.dispatcher.condition.completion.ConditionTaskCompletionHandler;
import com.bytechef.task.dispatcher.each.EachTaskDispatcher;
import com.bytechef.task.dispatcher.each.completion.EachTaskCompletionHandler;
import com.bytechef.task.dispatcher.fork.join.ForkJoinTaskDispatcher;
import com.bytechef.task.dispatcher.fork.join.completion.ForkJoinTaskCompletionHandler;
import com.bytechef.task.dispatcher.graph.GraphTaskDispatcher;
import com.bytechef.task.dispatcher.graph.completion.GraphTaskCompletionHandler;
import com.bytechef.task.dispatcher.loop.LoopBreakTaskDispatcher;
import com.bytechef.task.dispatcher.loop.LoopTaskDispatcher;
import com.bytechef.task.dispatcher.loop.completion.LoopTaskCompletionHandler;
import com.bytechef.task.dispatcher.map.MapTaskDispatcher;
import com.bytechef.task.dispatcher.map.completion.MapTaskCompletionHandler;
import com.bytechef.task.dispatcher.on.error.OnErrorTaskDispatcher;
import com.bytechef.task.dispatcher.on.error.completition.OnErrorTaskCompletionHandler;
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcher;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.subflow.event.listener.StoppedCallerApplicationEventListener;
import com.bytechef.task.dispatcher.subflow.event.listener.SubflowJobStatusEventListener;
import com.bytechef.task.dispatcher.suspend.SuspendTaskDispatcherPreSendProcessor;
import com.bytechef.task.dispatcher.terminate.TerminateTaskDispatcher;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowTestConfiguration {

    @Bean
    AiAgentTestFacade aiAgentTestFacade(
        ActionDefinitionFacade actionDefinitionFacade, Evaluator evaluator, EditorTempFileStorage editorTempFileStorage,
        TestWorkflowExecutor testWorkflowExecutor, TransientTestWorkflows transientTestWorkflows,
        WorkflowEvaluationInputsFacade workflowEvaluationInputsFacade,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        return new AiAgentTestFacadeImpl(
            actionDefinitionFacade, evaluator, editorTempFileStorage, testWorkflowExecutor, transientTestWorkflows,
            workflowEvaluationInputsFacade, workflowNodeOutputFacade, workflowService,
            workflowTestConfigurationService);
    }

    @Bean
    TransientTestWorkflows transientTestWorkflows() {
        return new TransientTestWorkflows();
    }

    @Bean
    TestWorkflowExecutor testWorkflowExecutor(
        ApplicationProperties applicationProperties, SubflowAiAgentDataSource subflowAiAgentDataSource,
        ComponentDefinitionService componentDefinitionService, EditorTempFileStorage editorTempFileStorage,
        Environment environment, Evaluator evaluator,
        ApplicationEventPublisher eventPublisher,
        ExecutionServiceFactory executionServiceFactory, JobFacadeFactory jobFacadeFactory, ObjectMapper objectMapper,
        SubflowResolver subflowResolver,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        @Qualifier("syncWorkerExecutor") TaskExecutor syncWorkerExecutor,
        TaskHandlerRegistry taskHandlerRegistry, @Qualifier("testRunExecutor") TaskExecutor testRunExecutor,
        TransientTestWorkflows transientTestWorkflows,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverObjectProvider) {

        ContextService contextService = executionServiceFactory.createContextService(new InMemoryContextRepository());
        CounterService counterService = executionServiceFactory.createCounterService(new InMemoryCounterRepository());
        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);
        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        JobService jobService = executionServiceFactory.createJobService(
            new InMemoryJobRepository(taskExecutionRepository, objectMapper));
        TaskExecutionService taskExecutionService =
            executionServiceFactory.createTaskExecutionService(taskExecutionRepository);

        TaskFileStorage taskFileStorage = new InMemoryTaskFileStorage(
            new TaskFileStorageImpl(new Base64FileStorageService()));

        ApplicationEventPublisher coordinatorEventPublisher = createEventPublisher(asyncMessageBroker);
        TaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();
        WorkflowService testWorkflowService = new TransientTestWorkflowService(transientTestWorkflows, workflowService);

        JobFacade jobFacade = jobFacadeFactory.createJobFacade(
            coordinatorEventPublisher, contextService, jobService, taskExecutionService, taskFileStorage,
            testWorkflowService);

        ChildJobPrincipalFactory childJobPrincipalFactory = new TestRunChildJobPrincipalFactory(jobFacade, jobService);

        return new TestWorkflowExecutorImpl(
            componentDefinitionService, contextService, editorTempFileStorage, evaluator, jobService,
            new JobSyncExecutor(
                contextService, evaluator, eventPublisher, jobFacadeFactory, jobService, 1000, asyncMessageBroker,
                getApplicationEventListeners(
                    childJobPrincipalFactory, evaluator, coordinatorEventPublisher, jobFacade, jobService,
                    getMaxSubflowDepth(applicationProperties), taskExecutionService, taskFileStorage,
                    taskStateFacade),
                getTaskCompletionHandlerFactories(
                    contextService, counterService, evaluator, coordinatorEventPublisher, jobService,
                    taskExecutionService, taskFileStorage, taskStateFacade),
                getTaskDispatcherAdapterFactories(
                    evaluator, executionServiceFactory),
                getTaskDispatcherPreSendProcessors(
                    coordinatorEventPublisher, jobService, taskStateFacade, workflowNodeOutputFacade,
                    workflowTestConfigurationService),
                getTaskDispatcherResolverFactories(
                    subflowAiAgentDataSource, childJobPrincipalFactory, contextService, counterService, evaluator,
                    coordinatorEventPublisher, jobService, subflowResolver, taskExecutionService, taskFileStorage),
                taskExecutionService, syncWorkerExecutor, taskHandlerRegistry, taskFileStorage, 300,
                testWorkflowService),
            taskDispatcherDefinitionService, taskExecutionService, taskFileStorage, testWorkflowService,
            workflowNodeOutputFacade, workflowTestConfigurationService, taskStateFacade, testRunExecutor,
            transientTestWorkflows, workflowVariablesResolverObjectProvider);
    }

    private static ApplicationEventPublisher createEventPublisher(MessageBroker messageBroker) {
        return event -> {
            MessageEvent<?> messageEvent = (MessageEvent<?>) event;

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(((MessageEvent<?>) event).getRoute(), event);
        };
    }

    List<TaskCompletionHandlerFactory> getTaskCompletionHandlerFactories(
        ContextService contextService, CounterService counterService, Evaluator evaluator,
        ApplicationEventPublisher eventPublisher, JobService jobService, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage, TaskStateFacade taskStateFacade) {

        return List.of(
            (taskCompletionHandler, taskDispatcher) -> new PausableTestRunSuspendTaskCompletionHandler(
                contextService, eventPublisher, jobService, taskExecutionService, taskFileStorage, taskStateFacade),
            (taskCompletionHandler, taskDispatcher) -> new BranchTaskCompletionHandler(
                contextService, evaluator, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new ConditionTaskCompletionHandler(
                contextService, evaluator, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new EachTaskCompletionHandler(
                counterService, taskCompletionHandler, taskExecutionService),
            (taskCompletionHandler, taskDispatcher) -> new ForkJoinTaskCompletionHandler(
                contextService, counterService, evaluator, taskExecutionService, taskCompletionHandler, taskDispatcher,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new GraphTaskCompletionHandler(
                contextService, counterService, evaluator, eventPublisher, taskCompletionHandler, taskDispatcher,
                taskExecutionService, taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new LoopTaskCompletionHandler(
                contextService, evaluator, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new MapTaskCompletionHandler(
                contextService, counterService, evaluator, taskDispatcher, taskCompletionHandler, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new OnErrorTaskCompletionHandler(
                contextService, evaluator, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new ParallelTaskCompletionHandler(
                counterService, taskCompletionHandler, taskExecutionService));
    }

    List<TaskDispatcherPreSendProcessor> getTaskDispatcherPreSendProcessors(
        ApplicationEventPublisher eventPublisher, JobService jobService, TaskStateFacade taskStateFacade,
        WorkflowNodeOutputFacade workflowNodeOutputFacade,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        return List.of(
            new SuspendTaskDispatcherPreSendProcessor(eventPublisher, jobService, taskStateFacade, null),
            new TestTaskDispatcherPreSendProcessor(
                jobService, workflowNodeOutputFacade, workflowTestConfigurationService));
    }

    private List<TaskDispatcherAdapterFactory> getTaskDispatcherAdapterFactories(
        Evaluator evaluator, ExecutionServiceFactory executionServiceFactory) {

        return List.of(
            new TaskDispatcherAdapterFactory() {

                @Override
                public TaskHandler<?> create(TaskHandlerResolver taskHandlerResolver) {
                    return new MapTaskDispatcherAdapterTaskHandler(evaluator, executionServiceFactory,
                        taskHandlerResolver);
                }

                @Override
                public String getName() {
                    return MapConstants.MAP + "/v1";
                }
            });
    }

    List<ApplicationEventListener> getApplicationEventListeners(
        ChildJobPrincipalFactory childJobPrincipalFactory, Evaluator evaluator,
        ApplicationEventPublisher coordinatorEventPublisher, JobFacade jobFacade, JobService jobService,
        int maxSubflowDepth, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        TaskStateFacade taskStateFacade) {

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        ObjectProvider<JobResumeFacade> jobResumeFacadeProvider = beanFactory.getBeanProvider(JobResumeFacade.class);

        return List.of(
            new SubflowJobStatusEventListener(
                evaluator, coordinatorEventPublisher, jobService, taskExecutionService, taskFileStorage),
            new AgentSubflowLaunchListener(
                coordinatorEventPublisher, childJobPrincipalFactory, jobFacade, jobResumeFacadeProvider, jobService,
                maxSubflowDepth, taskExecutionService, taskFileStorage, taskStateFacade),
            new AgentSubflowResumeListener(
                coordinatorEventPublisher, jobFacade, jobService, taskExecutionService, taskFileStorage),
            new AgentBatchFailureListener(jobFacade, jobResumeFacadeProvider, jobService),
            new StoppedAgentApplicationEventListener(jobFacade, jobResumeFacadeProvider, jobService),
            new StoppedCallerApplicationEventListener(
                jobFacade, jobResumeFacadeProvider, jobService, taskExecutionService));
    }

    private static int getMaxSubflowDepth(ApplicationProperties applicationProperties) {
        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
        ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

        return agent.getMaxSubflowDepth();
    }

    List<TaskDispatcherResolverFactory> getTaskDispatcherResolverFactories(
        SubflowAiAgentDataSource subflowAiAgentDataSource, ChildJobPrincipalFactory childJobPrincipalFactory,
        ContextService contextService, CounterService counterService, Evaluator evaluator,
        ApplicationEventPublisher eventPublisher, JobService jobService, SubflowResolver subflowResolver,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        return List.of(
            (taskDispatcher) -> new BranchTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            (taskDispatcher) -> new CallAiAgentTaskDispatcher(
                childJobPrincipalFactory, subflowAiAgentDataSource, jobService,
                subflowResolver),
            (taskDispatcher) -> new ConditionTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            (taskDispatcher) -> new ControlTaskDispatcher(eventPublisher),
            (taskDispatcher) -> new EachTaskDispatcher(
                contextService, counterService, evaluator, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new ForkJoinTaskDispatcher(
                contextService, counterService, evaluator, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new GraphTaskDispatcher(
                contextService, counterService, evaluator, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new LoopBreakTaskDispatcher(eventPublisher, taskExecutionService),
            (taskDispatcher) -> new LoopTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            (taskDispatcher) -> new MapTaskDispatcher(
                contextService, counterService, evaluator, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new OnErrorTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            (taskDispatcher) -> new ParallelTaskDispatcher(
                contextService, counterService, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new SubflowTaskDispatcher(childJobPrincipalFactory, jobService, subflowResolver),
            (taskDispatcher) -> new TerminateTaskDispatcher(eventPublisher, taskExecutionService),
            (taskDispatcher) -> new WaitForApprovalTaskDispatcher(eventPublisher, jobService, taskExecutionService));
    }
}
