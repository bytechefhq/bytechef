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

import static com.bytechef.tenant.constant.TenantConstants.CURRENT_TENANT_ID;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.coordinator.event.listener.SharedApplicationEventListener;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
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
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.map.MapTaskDispatcherAdapterTaskHandler;
import com.bytechef.component.map.constant.MapConstants;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.broker.memory.AsyncMessageBroker;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.job.sync.executor.SyncChildJobPrincipalFactory;
import com.bytechef.platform.job.sync.executor.SyncExecutionSuspendRejectingTaskCompletionHandler;
import com.bytechef.platform.job.sync.executor.SyncExecutionSuspendRejectingTaskDispatcher;
import com.bytechef.platform.job.sync.file.storage.InMemoryTaskFileStorage;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory.ChildJobTarget;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowErrorMessages;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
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
import com.bytechef.tenant.concurrent.TenantTaskDecorator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowSubflowSyncExecutorConfiguration {

    private static final Logger log = LoggerFactory.getLogger(WorkflowSubflowSyncExecutorConfiguration.class);

    private static final String SUSPENDING_TASK_MESSAGE =
        "A sub-workflow called synchronously (in the editor, or from a workflow that returns a synchronous " +
            "response) can't pause. Step '%s' (%s) would pause it. Run the calling workflow asynchronously, or " +
            "remove the step.";

    @Bean
    SubflowSyncExecutor subflowSyncExecutor(
        ApplicationProperties applicationProperties, ChildJobPrincipalFactory childJobPrincipalFactory,
        ContextService contextService, CounterService counterService, TaskFileStorage durableTaskFileStorage,
        Environment environment, Evaluator evaluator, ApplicationEventPublisher eventPublisher,
        ExecutionServiceFactory executionServiceFactory, JobFacadeFactory jobFacadeFactory, JobService jobService,
        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider,
        ObjectProvider<SharedApplicationEventListener> sharedApplicationEventListenerProvider,
        SubflowAiAgentDataSource subflowAiAgentDataSource, SubflowResolver subflowResolver,
        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors,
        TaskExecutionService taskExecutionService, TaskHandlerRegistry taskHandlerRegistry,
        WorkflowService workflowService, WorkflowTestConfigurationService workflowTestConfigurationService,
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverProvider) {

        int maxSubflowDepth = getMaxSubflowDepth(applicationProperties);
        int maxParallelAgentSubflows = getMaxParallelAgentSubflows(applicationProperties);

        AsyncMessageBroker asyncMessageBroker = new AsyncMessageBroker(environment);

        SimpleAsyncTaskExecutor taskExecutor = createTaskExecutor();

        TaskFileStorage taskFileStorage = new InMemoryTaskFileStorage(durableTaskFileStorage);

        ApplicationEventPublisher coordinatorEventPublisher = createEventPublisher(asyncMessageBroker);

        ChildJobPrincipalFactory syncChildJobPrincipalFactory = new SyncChildJobPrincipalFactory(
            childJobPrincipalFactory, contextService, coordinatorEventPublisher, jobFacadeFactory, jobService,
            principalJobFacadeProvider::getObject, taskExecutionService, taskFileStorage, workflowService);

        JobSyncExecutor jobSyncExecutor = new JobSyncExecutor(
            contextService, evaluator, eventPublisher, jobFacadeFactory, jobService, -1, asyncMessageBroker,
            getAdditionalApplicationEventListeners(
                evaluator, coordinatorEventPublisher, jobService, sharedApplicationEventListenerProvider,
                taskExecutionService, taskFileStorage),
            getTaskCompletionHandlerFactories(
                contextService, coordinatorEventPublisher, counterService, evaluator, jobService, taskExecutionService,
                taskFileStorage),
            getTaskDispatcherAdapterFactories(evaluator, executionServiceFactory),
            getTaskDispatcherPreSendProcessors(
                jobService, taskDispatcherPreSendProcessors, workflowTestConfigurationService),
            getTaskDispatcherResolverFactories(
                syncChildJobPrincipalFactory, contextService, counterService, coordinatorEventPublisher, evaluator,
                jobService, subflowAiAgentDataSource, subflowResolver, taskExecutionService, taskFileStorage),
            taskExecutionService, taskExecutor, taskHandlerRegistry, taskFileStorage, 300, workflowService);

        return new SubflowSyncExecutor() {

            @Override
            public @Nullable Object execute(
                String workflowUuid, String triggerName, Map<String, ?> inputs, boolean editorEnvironment,
                @Nullable Long callerJobId, @Nullable Long environmentId) {

                int depth = getSubflowDepth(jobService, callerJobId) + 1;

                if (depth > maxSubflowDepth) {
                    throw new IllegalStateException(SubflowErrorMessages.tooDeepMessage(maxSubflowDepth));
                }

                Subflow subflow = subflowResolver.resolveSubflow(workflowUuid, triggerName, editorEnvironment);

                Optional<ChildJobTarget> childJobTargetOptional = fetchChildJobTarget(
                    childJobPrincipalFactory, callerJobId, editorEnvironment, subflow.workflowId());

                Job job;

                if (childJobTargetOptional.isPresent()) {
                    ChildJobTarget childJobTarget = childJobTargetOptional.get();

                    PrincipalJobFacade principalJobFacade = principalJobFacadeProvider.getObject();

                    job = jobSyncExecutor.execute(
                        createJobParameters(
                            childJobTarget.workflowId(), subflow.inputsName(), inputs, depth, editorEnvironment,
                            environmentId),
                        jobParametersDTO -> principalJobFacade.createSyncJob(
                            jobParametersDTO, childJobTarget.jobPrincipalId(), PlatformType.AUTOMATION),
                        true, taskExecutionCompleteEvent -> {});
                } else {
                    JobParametersDTO jobParametersDTO = createJobParameters(
                        subflow.workflowId(), subflow.inputsName(), inputs, depth, editorEnvironment, environmentId);

                    job = jobSyncExecutor.execute(
                        withVariables(
                            jobParametersDTO, environmentId, workflowVariablesResolverProvider.getIfAvailable()),
                        true);
                }

                if (job.getOutputs() == null) {
                    return null;
                }

                return getCallableResponseOutput(job, taskExecutionService, taskFileStorage)
                    .orElseGet(() -> taskFileStorage.readJobOutputs(job.getOutputs()));
            }

            @Override
            public int getMaxParallelAgentSubflows() {
                return maxParallelAgentSubflows;
            }

            @Override
            public boolean isSyncJob(long jobId) {
                return jobService.fetchJob(jobId)
                    .map(job -> MapUtils.getBoolean(job.getMetadata(), MetadataConstants.SYNC_EXECUTION, false))
                    .orElse(false);
            }
        };
    }

    static JobParametersDTO createJobParameters(
        String workflowId, String inputsName, Map<String, ?> inputs, int depth, boolean editorEnvironment,
        @Nullable Long environmentId) {

        Map<String, Object> metadata = new HashMap<>();

        metadata.put(SubflowRequestConstants.SUBFLOW_DEPTH, depth);

        if (editorEnvironment) {
            metadata.put(MetadataConstants.EDITOR_ENVIRONMENT, true);
        }

        if (environmentId != null) {
            metadata.put(MetadataConstants.ENVIRONMENT_ID, environmentId);
        }

        Map<String, Object> jobInputs = new HashMap<>();

        jobInputs.put(inputsName, inputs);
        jobInputs.put(JobInputConstants.TRIGGER_NAME_INPUT, inputsName);

        return new JobParametersDTO(workflowId, jobInputs, metadata);
    }

    static JobParametersDTO withVariables(
        JobParametersDTO jobParametersDTO, @Nullable Long environmentId,
        @Nullable WorkflowVariablesResolver workflowVariablesResolver) {

        if (environmentId == null || workflowVariablesResolver == null) {
            return jobParametersDTO;
        }

        Map<String, Object> jobInputs = new HashMap<>(jobParametersDTO.getInputs());

        jobInputs.put(
            JobInputConstants.VARIABLES_INPUT,
            workflowVariablesResolver.resolveForWorkflow(jobParametersDTO.getWorkflowId(), environmentId));

        return new JobParametersDTO(jobParametersDTO.getWorkflowId(), jobInputs, jobParametersDTO.getMetadata());
    }

    static SimpleAsyncTaskExecutor createTaskExecutor() {
        SimpleAsyncTaskExecutor taskExecutor = new SimpleAsyncTaskExecutor();

        taskExecutor.setTaskDecorator(new TenantTaskDecorator());

        return taskExecutor;
    }

    static List<TaskDispatcherPreSendProcessor> getTaskDispatcherPreSendProcessors(
        JobService jobService, List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        List<TaskDispatcherPreSendProcessor> allTaskDispatcherPreSendProcessors = new ArrayList<>();

        allTaskDispatcherPreSendProcessors.add(new SubflowEnvironmentTaskDispatcherPreSendProcessor(jobService));
        allTaskDispatcherPreSendProcessors.add(
            new SubflowEditorTaskDispatcherPreSendProcessor(jobService, workflowTestConfigurationService));
        allTaskDispatcherPreSendProcessors.addAll(taskDispatcherPreSendProcessors);

        return allTaskDispatcherPreSendProcessors;
    }

    static String suspendingTaskMessage(String taskName, String taskType) {
        return SUSPENDING_TASK_MESSAGE.formatted(taskName, taskType);
    }

    private static Optional<ChildJobTarget> fetchChildJobTarget(
        ChildJobPrincipalFactory childJobPrincipalFactory, @Nullable Long callerJobId, boolean editorEnvironment,
        String workflowId) {

        if (callerJobId == null || editorEnvironment) {
            return Optional.empty();
        }

        return childJobPrincipalFactory.fetchPrincipalLinkedTarget(callerJobId, workflowId);
    }

    private static int getMaxParallelAgentSubflows(ApplicationProperties applicationProperties) {
        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
        ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

        return agent.getMaxParallelAgentSubflows();
    }

    private static int getMaxSubflowDepth(ApplicationProperties applicationProperties) {
        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
        ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

        return agent.getMaxSubflowDepth();
    }

    private static int getSubflowDepth(JobService jobService, @Nullable Long callerJobId) {
        if (callerJobId == null) {
            return 0;
        }

        return jobService.fetchJob(callerJobId)
            .map(job -> MapUtils.getInteger(job.getMetadata(), SubflowRequestConstants.SUBFLOW_DEPTH, 0))
            .orElse(0);
    }

    private static ApplicationEventPublisher createEventPublisher(MessageBroker messageBroker) {
        return event -> {
            MessageEvent<?> messageEvent = (MessageEvent<?>) event;

            messageEvent.putMetadata(CURRENT_TENANT_ID, TenantContext.getCurrentTenantId());

            messageBroker.send(((MessageEvent<?>) event).getRoute(), event);
        };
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

    private static Optional<Object> getCallableResponseOutput(
        Job job, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        return taskExecutionService.fetchLastJobTaskExecution(Objects.requireNonNull(job.getId()))
            .filter(
                lastTaskExecution -> {
                    Map<String, ?> metadata = lastTaskExecution.getMetadata();

                    return metadata.containsKey(MetadataConstants.CALLABLE_RESPONSE);
                })
            .map(lastTaskExecution -> {
                ActionDefinition.CallableResponse callableResponse = ConvertUtils.convertValue(
                    taskFileStorage.readTaskExecutionOutput(lastTaskExecution.getOutput()),
                    ActionDefinition.CallableResponse.class);

                return callableResponse.output();
            });
    }

    List<TaskCompletionHandlerFactory> getTaskCompletionHandlerFactories(
        ContextService contextService, ApplicationEventPublisher eventPublisher, CounterService counterService,
        Evaluator evaluator, JobService jobService, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        return List.of(
            (taskCompletionHandler, taskDispatcher) -> new SyncExecutionSuspendRejectingTaskCompletionHandler(
                eventPublisher, jobService, taskExecutionService,
                WorkflowSubflowSyncExecutorConfiguration::suspendingTaskMessage),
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

    List<TaskDispatcherResolverFactory> getTaskDispatcherResolverFactories(
        ChildJobPrincipalFactory childJobPrincipalFactory, ContextService contextService, CounterService counterService,
        ApplicationEventPublisher eventPublisher, Evaluator evaluator, JobService jobService,
        SubflowAiAgentDataSource subflowAiAgentDataSource, SubflowResolver subflowResolver,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        return List.of(
            (taskDispatcher) -> new SyncExecutionSuspendRejectingTaskDispatcher(
                eventPublisher, jobService, taskExecutionService,
                WorkflowSubflowSyncExecutorConfiguration::suspendingTaskMessage),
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
