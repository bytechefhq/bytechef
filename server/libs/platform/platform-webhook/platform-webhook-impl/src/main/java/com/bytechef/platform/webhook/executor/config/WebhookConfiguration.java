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

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.SharedApplicationEventListener;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactory;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskDispatcherAdapterFactory;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.atlas.worker.task.handler.TaskHandlerResolver;
import com.bytechef.cache.SharedCaches;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.map.MapTaskDispatcherAdapterTaskHandler;
import com.bytechef.component.map.constant.MapConstants;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.job.sync.executor.SyncChildJobPrincipalFactory;
import com.bytechef.platform.job.sync.executor.SyncExecutionSuspendRejectingTaskCompletionHandler;
import com.bytechef.platform.job.sync.executor.SyncExecutionSuspendRejectingTaskDispatcher;
import com.bytechef.platform.job.sync.file.storage.InMemoryTaskFileStorage;
import com.bytechef.platform.webhook.executor.CalledWorkflowSuspendDetector;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry;
import com.bytechef.platform.webhook.executor.SuspendedJobResumer;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutorImpl;
import com.bytechef.platform.webhook.executor.WebhookWorkflowSyncExecutor;
import com.bytechef.platform.workflow.execution.PendingWebhookEnables;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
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
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcher;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.subflow.event.listener.SubflowJobStatusEventListener;
import com.bytechef.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.task.TaskExecutor;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WebhookConfiguration {

    @Bean
    SharedCaches webhookPendingWebhookEnableSharedCaches() {
        return SharedCaches.of(PendingWebhookEnables.CACHE)
            .withTimeToLive(PendingWebhookEnables.CACHE, PendingWebhookEnables.TIME_TO_LIVE);
    }

    @Bean
    SseStreamBridgeRegistry sseStreamBridgeRegistry(
        ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, ObjectProvider<JobService> jobServiceProvider,
        ObjectProvider<MessageBroker> messageBrokerProvider,
        ObjectProvider<TaskExecutionService> taskExecutionServiceProvider) {

        return new SseStreamBridgeRegistry(
            jobResumeFacadeProvider.getIfAvailable(), jobServiceProvider.getIfAvailable(),
            messageBrokerProvider.getIfAvailable(), taskExecutionServiceProvider.getIfAvailable());
    }

    @Bean
    WebhookWorkflowExecutor webhookExecutor(
        CacheManager cacheManager, SubflowAiAgentDataSource subflowAiAgentDataSource,
        ChildJobPrincipalFactory childJobPrincipalFactory, ContextService contextService,
        CounterService counterService, TaskFileStorage durableTaskFileStorage, Environment environment,
        Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, PrincipalJobFacade principalJobFacade,
        ExecutionServiceFactory executionServiceFactory, JobFacadeFactory jobFacadeFactory,
        ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService,
        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors,
        SseStreamBridgeRegistry sseStreamBridgeRegistry,
        ObjectProvider<SharedApplicationEventListener> sharedApplicationEventListenerProvider,
        SubflowResolver subflowResolver,
        TaskExecutionService taskExecutionService, @Qualifier("syncWorkerExecutor") TaskExecutor syncWorkerExecutor,
        TaskHandlerRegistry taskHandlerRegistry, TriggerDefinitionService triggerDefinitionService,
        WebhookWorkflowSyncExecutor triggerSyncExecutor, WorkflowService workflowService) {

        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);
        JobResumeFacade jobResumeFacade = jobResumeFacadeProvider.getIfAvailable();
        TaskFileStorage taskFileStorage = new InMemoryTaskFileStorage(durableTaskFileStorage);

        ApplicationEventPublisher coordinatorEventPublisher = createEventPublisher(asyncMessageBroker);

        ChildJobPrincipalFactory syncChildJobPrincipalFactory = new SyncChildJobPrincipalFactory(
            childJobPrincipalFactory, contextService, coordinatorEventPublisher, jobFacadeFactory, jobService,
            () -> principalJobFacade, taskExecutionService, taskFileStorage, workflowService);

        return new WebhookWorkflowExecutorImpl(
            cacheManager,
            new CalledWorkflowSuspendDetector(subflowAiAgentDataSource, subflowResolver, workflowService), evaluator,
            eventPublisher, jobPrincipalAccessorRegistry,
            new JobSyncExecutor(
                contextService, evaluator, eventPublisher, jobFacadeFactory, jobService, -1, asyncMessageBroker,
                getAdditionalApplicationEventListeners(
                    evaluator, coordinatorEventPublisher, jobService, sharedApplicationEventListenerProvider,
                    taskExecutionService, taskFileStorage),
                getSyncTaskCompletionHandlerFactories(
                    contextService, coordinatorEventPublisher, counterService, evaluator, jobService,
                    taskExecutionService, taskFileStorage),
                getTaskDispatcherAdapterFactories(evaluator, executionServiceFactory), taskDispatcherPreSendProcessors,
                getTaskDispatcherResolverFactories(
                    subflowAiAgentDataSource, syncChildJobPrincipalFactory, contextService, counterService,
                    coordinatorEventPublisher, evaluator, jobService, subflowResolver, taskExecutionService,
                    taskFileStorage),
                taskExecutionService, syncWorkerExecutor, taskHandlerRegistry, taskFileStorage, 300, workflowService),
            principalJobFacade, sseStreamBridgeRegistry,
            jobResumeFacade == null ? null : new SuspendedJobResumer(jobResumeFacade, sseStreamBridgeRegistry),
            triggerSyncExecutor, taskFileStorage, triggerDefinitionService, workflowService);
    }

    private static ApplicationEventPublisher createEventPublisher(MessageBroker messageBroker) {
        return event -> {
            MessageEvent<?> messageEvent = (MessageEvent<?>) event;

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(((MessageEvent<?>) event).getRoute(), event);
        };
    }

    List<TaskCompletionHandlerFactory> getSyncTaskCompletionHandlerFactories(
        ContextService contextService, ApplicationEventPublisher eventPublisher, CounterService counterService,
        Evaluator evaluator, JobService jobService, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        TaskCompletionHandlerFactory suspendRejectingTaskCompletionHandlerFactory =
            (taskCompletionHandler, taskDispatcher) -> new SyncExecutionSuspendRejectingTaskCompletionHandler(
                eventPublisher, jobService, taskExecutionService, WebhookWorkflowExecutorImpl::suspendingTaskMessage);

        return CollectionUtils.concat(
            List.of(suspendRejectingTaskCompletionHandlerFactory),
            getTaskCompletionHandlerFactories(
                contextService, counterService, evaluator, eventPublisher, taskExecutionService, taskFileStorage));
    }

    List<TaskCompletionHandlerFactory> getTaskCompletionHandlerFactories(
        ContextService contextService, CounterService counterService, Evaluator evaluator,
        ApplicationEventPublisher eventPublisher, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        return List.of(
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
            (taskCompletionHandler, taskDispatcher) -> new ParallelTaskCompletionHandler(
                counterService, taskCompletionHandler, taskExecutionService));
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

    private static List<ApplicationEventListener> getAdditionalApplicationEventListeners(
        Evaluator evaluator, ApplicationEventPublisher coordinatorEventPublisher, JobService jobService,
        ObjectProvider<SharedApplicationEventListener> sharedApplicationEventListenerProvider,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        List<ApplicationEventListener> applicationEventListeners = new ArrayList<>();

        applicationEventListeners.add(
            new SubflowJobStatusEventListener(
                evaluator, coordinatorEventPublisher, jobService, taskExecutionService, taskFileStorage));

        sharedApplicationEventListenerProvider.orderedStream()
            .forEach(applicationEventListeners::add);

        return applicationEventListeners;
    }

    List<TaskDispatcherResolverFactory> getTaskDispatcherResolverFactories(
        SubflowAiAgentDataSource subflowAiAgentDataSource,
        ChildJobPrincipalFactory childJobPrincipalFactory, ContextService contextService,
        CounterService counterService, ApplicationEventPublisher eventPublisher,
        Evaluator evaluator, JobService jobService, SubflowResolver subflowResolver,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        return List.of(
            (taskDispatcher) -> new SyncExecutionSuspendRejectingTaskDispatcher(
                eventPublisher, jobService, taskExecutionService, WebhookWorkflowExecutorImpl::suspendingTaskMessage),
            (taskDispatcher) -> new BranchTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            (taskDispatcher) -> new CallAiAgentTaskDispatcher(
                childJobPrincipalFactory, subflowAiAgentDataSource, jobService,
                subflowResolver),
            (taskDispatcher) -> new ConditionTaskDispatcher(
                contextService, evaluator, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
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
            (taskDispatcher) -> new ParallelTaskDispatcher(
                contextService, counterService, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskDispatcher) -> new SubflowTaskDispatcher(childJobPrincipalFactory, jobService, subflowResolver),
            (taskDispatcher) -> new WaitForApprovalTaskDispatcher(eventPublisher, jobService, taskExecutionService));
    }
}
