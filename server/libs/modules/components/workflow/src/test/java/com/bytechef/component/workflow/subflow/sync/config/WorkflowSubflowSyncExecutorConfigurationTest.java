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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.event.listener.SharedApplicationEventListener;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandler;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcher;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolver;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactoryImpl;
import com.bytechef.atlas.execution.factory.JobFacadeFactoryImpl;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandlerRegistry;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.job.sync.executor.SyncExecutionSuspendRejectingTaskCompletionHandler;
import com.bytechef.platform.variable.WorkflowVariablesResolver;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory.ChildJobTarget;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowErrorMessages;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.mock.env.MockEnvironment;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowSubflowSyncExecutorConfigurationTest {

    private static final int MAX_SUBFLOW_DEPTH = 3;
    private static final String TASK_DISPATCHER_PACKAGE = "com.bytechef.task.dispatcher";

    private final ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);
    private final JobService jobService = mock(JobService.class);
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);
    private final SubflowResolver subflowResolver = mock(SubflowResolver.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkflowVariablesResolver workflowVariablesResolver = mock(WorkflowVariablesResolver.class);
    private final WorkflowSubflowSyncExecutorConfiguration workflowSubflowSyncExecutorConfiguration =
        new WorkflowSubflowSyncExecutorConfiguration();

    @Test
    void testIsSyncJobReadsTheSyncExecutionMetadata() {
        when(jobService.fetchJob(1L)).thenReturn(Optional.of(job(Map.of(MetadataConstants.SYNC_EXECUTION, true))));
        when(jobService.fetchJob(2L)).thenReturn(Optional.of(job(Map.of())));
        when(jobService.fetchJob(3L)).thenReturn(Optional.empty());

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThat(subflowSyncExecutor.isSyncJob(1L)).isTrue();
        assertThat(subflowSyncExecutor.isSyncJob(2L)).isFalse();
        assertThat(subflowSyncExecutor.isSyncJob(3L)).isFalse();
    }

    @Test
    void testExecuteRefusesACallBeyondTheMaximumSubflowDepth() {
        when(jobService.fetchJob(1L)).thenReturn(
            Optional.of(job(Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, MAX_SUBFLOW_DEPTH))));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), false, 1L, null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(SubflowErrorMessages.tooDeepMessage(MAX_SUBFLOW_DEPTH));

        verify(subflowResolver, never()).resolveSubflow(anyString(), anyString(), anyBoolean());
    }

    @Test
    void testExecuteRunsACallJustBelowTheMaximumSubflowDepth() {
        when(jobService.fetchJob(1L)).thenReturn(
            Optional.of(job(Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, MAX_SUBFLOW_DEPTH - 1))));
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", false))
            .thenThrow(new IllegalArgumentException("resolved"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), false, 1L, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("resolved");
    }

    @Test
    void testExecuteWithoutACallerJobRunsAtTheFirstLevel() {
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenThrow(new IllegalArgumentException("resolved"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("resolved");
    }

    @Test
    void testTheJobCarriesTheNameOfTheTriggerThatStartedIt() {
        JobParametersDTO jobParametersDTO = WorkflowSubflowSyncExecutorConfiguration.createJobParameters(
            "workflow-1", "trigger_1", Map.of("amount", 5), 1, false, null);

        assertThat(jobParametersDTO.getInputs()).isEqualTo(
            Map.of("trigger_1", Map.of("amount", 5), JobInputConstants.TRIGGER_NAME_INPUT, "trigger_1"));
    }

    @Test
    void testTheJobCarriesTheEnvironmentOfTheCaller() {
        JobParametersDTO jobParametersDTO = WorkflowSubflowSyncExecutorConfiguration.createJobParameters(
            "workflow-1", "trigger_1", Map.of("amount", 5), 2, false, 1L);

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("workflow-1");
        assertThat(jobParametersDTO.getMetadata()).isEqualTo(
            Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, 2, MetadataConstants.ENVIRONMENT_ID, 1L));
    }

    @Test
    void testTheJobHasNoEnvironmentWhenTheCallerHasNone() {
        JobParametersDTO jobParametersDTO = WorkflowSubflowSyncExecutorConfiguration.createJobParameters(
            "workflow-1", "trigger_1", Map.of(), 1, false, null);

        assertThat(jobParametersDTO.getMetadata()).isEqualTo(Map.of(SubflowRequestConstants.SUBFLOW_DEPTH, 1));
    }

    @Test
    void testTheJobOfAnEditorRunIsMarkedAsOne() {
        JobParametersDTO jobParametersDTO = WorkflowSubflowSyncExecutorConfiguration.createJobParameters(
            "workflow-1", "trigger_1", Map.of(), 1, true, null);

        assertThat(jobParametersDTO.getMetadata()).containsEntry(MetadataConstants.EDITOR_ENVIRONMENT, true);
    }

    @Test
    void testTheStepsOfTheJobGetTheEnvironmentBeforeTheOtherProcessorsRun() {
        TaskDispatcherPreSendProcessor taskDispatcherPreSendProcessor = mock(TaskDispatcherPreSendProcessor.class);

        List<TaskDispatcherPreSendProcessor> taskDispatcherPreSendProcessors =
            WorkflowSubflowSyncExecutorConfiguration.getTaskDispatcherPreSendProcessors(
                jobService, List.of(taskDispatcherPreSendProcessor), mock(WorkflowTestConfigurationService.class));

        assertThat(taskDispatcherPreSendProcessors).hasSize(3);
        assertThat(taskDispatcherPreSendProcessors.getFirst())
            .isInstanceOf(SubflowEnvironmentTaskDispatcherPreSendProcessor.class);
        assertThat(taskDispatcherPreSendProcessors.get(1))
            .isInstanceOf(SubflowEditorTaskDispatcherPreSendProcessor.class);
        assertThat(taskDispatcherPreSendProcessors.getLast()).isSameAs(taskDispatcherPreSendProcessor);
    }

    @Test
    void testExecuteCreatesTheChildJobUnderTheCallersPrincipalAndWorkflowVersion() {
        when(jobService.fetchJob(1L)).thenReturn(Optional.of(job(Map.of())));
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", false))
            .thenReturn(new Subflow("latest-workflow-id", "newWorkflowCall"));
        when(childJobPrincipalFactory.fetchPrincipalLinkedTarget(1L, "latest-workflow-id"))
            .thenReturn(Optional.of(new ChildJobTarget(42L, "deployed-workflow-id")));
        when(workflowService.getWorkflow("deployed-workflow-id")).thenReturn(mock(Workflow.class));
        when(principalJobFacade.createSyncJob(any(), eq(42L), eq(PlatformType.AUTOMATION)))
            .thenThrow(new IllegalStateException("created under the principal"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), false, 1L, 2L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("created under the principal");

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createSyncJob(
            jobParametersDTOArgumentCaptor.capture(), eq(42L), eq(PlatformType.AUTOMATION));

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getWorkflowId()).isEqualTo("deployed-workflow-id");
        assertThat(jobParametersDTO.getMetadata()).containsEntry(MetadataConstants.ENVIRONMENT_ID, 2L);
    }

    @Test
    void testExecuteInTheEditorTellsTheChildJobItRunsInTheEditor() {
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("latest-workflow-id", "newWorkflowCall"));
        when(workflowService.getWorkflow("latest-workflow-id"))
            .thenReturn(new Workflow("latest-workflow-id", "{\"tasks\":[]}", Workflow.Format.JSON));
        when(jobService.create(any(), any())).thenThrow(new IllegalStateException("captured"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, 1L, 2L))
            .hasMessage("captured");

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobService).create(jobParametersDTOArgumentCaptor.capture(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        assertThat(jobParametersDTO.getMetadata())
            .containsEntry(MetadataConstants.EDITOR_ENVIRONMENT, true)
            .containsEntry(MetadataConstants.ENVIRONMENT_ID, 2L);
    }

    @Test
    void testExecuteInTheEditorPassesTheVariablesOfTheCalledWorkflow() {
        when(workflowVariablesResolver.resolveForWorkflow("latest-workflow-id", 2L))
            .thenReturn(Map.of("REGION", "eu-west-1"));

        JobParametersDTO jobParametersDTO = executeInTheEditor(workflowVariablesResolver);

        assertThat(jobParametersDTO.getInputs()).isEqualTo(
            Map.of(
                "newWorkflowCall", Map.of("amount", 5), JobInputConstants.TRIGGER_NAME_INPUT, "newWorkflowCall",
                JobInputConstants.VARIABLES_INPUT, Map.of("REGION", "eu-west-1")));
    }

    @Test
    void testExecuteInTheEditorWithoutAResolverPassesNoVariables() {
        JobParametersDTO jobParametersDTO = executeInTheEditor(null);

        assertThat(jobParametersDTO.getInputs()).isEqualTo(
            Map.of(
                "newWorkflowCall", Map.of("amount", 5), JobInputConstants.TRIGGER_NAME_INPUT, "newWorkflowCall"));
    }

    @Test
    void testExecuteInTheEditorFailsWhenTheVariablesCannotBeResolved() {
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("latest-workflow-id", "newWorkflowCall"));
        when(workflowVariablesResolver.resolveForWorkflow("latest-workflow-id", 2L))
            .thenThrow(new IllegalStateException("unreadable"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, 1L, 2L))
            .hasMessage("unreadable");

        verify(jobService, never()).create(any(), any());
    }

    @Test
    void testExecuteInTheEditorDoesNotLinkTheChildJobToAPrincipal() {
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("latest-workflow-id", "newWorkflowCall"));
        when(workflowService.getWorkflow("latest-workflow-id"))
            .thenThrow(new IllegalArgumentException("unlinked"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor();

        assertThatThrownBy(() -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of(), true, 1L, 2L))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("unlinked");

        verify(childJobPrincipalFactory, never()).fetchPrincipalLinkedTarget(anyLong(), anyString());
        verify(principalJobFacade, never()).createSyncJob(any(), anyLong(), any());
    }

    @Test
    void testEveryTaskCompletionHandlerOnClasspathIsRegistered() {
        Set<String> registeredClassNames = workflowSubflowSyncExecutorConfiguration
            .getTaskCompletionHandlerFactories(
                mock(ContextService.class), mock(ApplicationEventPublisher.class), mock(CounterService.class),
                mock(Evaluator.class), jobService, mock(TaskExecutionService.class), mock(TaskFileStorage.class))
            .stream()
            .map(
                taskCompletionHandlerFactory -> taskCompletionHandlerFactory.createTaskCompletionHandler(
                    mock(TaskCompletionHandler.class), mockTaskDispatcher()))
            .map(taskCompletionHandler -> taskCompletionHandler.getClass()
                .getName())
            .collect(Collectors.toSet());

        assertThat(registeredClassNames).containsAll(findClassNames(TaskCompletionHandler.class));
    }

    @Test
    void testEveryTaskDispatcherOnClasspathIsRegistered() {
        Set<String> registeredClassNames = workflowSubflowSyncExecutorConfiguration
            .getTaskDispatcherResolverFactories(
                mock(ChildJobPrincipalFactory.class), mock(ContextService.class), mock(CounterService.class),
                mock(ApplicationEventPublisher.class), mock(Evaluator.class), jobService,
                mock(SubflowAiAgentDataSource.class), subflowResolver,
                mock(TaskExecutionService.class), mock(TaskFileStorage.class))
            .stream()
            .map(
                taskDispatcherResolverFactory -> taskDispatcherResolverFactory.createTaskDispatcherResolver(
                    mockTaskDispatcher()))
            .map(taskDispatcherResolver -> taskDispatcherResolver.getClass()
                .getName())
            .collect(Collectors.toSet());

        assertThat(registeredClassNames).containsAll(findClassNames(TaskDispatcherResolver.class));
    }

    @Test
    void testTheFirstTaskCompletionHandlerRejectsASuspendingStep() {
        List<TaskCompletionHandlerFactory> taskCompletionHandlerFactories =
            workflowSubflowSyncExecutorConfiguration.getTaskCompletionHandlerFactories(
                mock(ContextService.class), mock(ApplicationEventPublisher.class), mock(CounterService.class),
                mock(Evaluator.class), jobService, mock(TaskExecutionService.class), mock(TaskFileStorage.class));

        TaskCompletionHandlerFactory taskCompletionHandlerFactory = taskCompletionHandlerFactories.getFirst();

        TaskCompletionHandler taskCompletionHandler = taskCompletionHandlerFactory.createTaskCompletionHandler(
            mock(TaskCompletionHandler.class), null);

        assertThat(taskCompletionHandler).isInstanceOf(SyncExecutionSuspendRejectingTaskCompletionHandler.class);

        TaskExecution suspendedTaskExecution = new TaskExecution();

        suspendedTaskExecution.putMetadata(MetadataConstants.JOB_RESUME_ID, "resume-id");

        assertThat(taskCompletionHandler.canHandle(suspendedTaskExecution)).isTrue();
    }

    @Test
    void testTheTaskExecutorRunsTasksInTheTenantOfTheSubmitter() throws Exception {
        SimpleAsyncTaskExecutor taskExecutor = WorkflowSubflowSyncExecutorConfiguration.createTaskExecutor();

        CompletableFuture<String> taskTenantId = new CompletableFuture<>();

        TenantContext.runWithTenantId(
            "000001", () -> taskExecutor.execute(() -> taskTenantId.complete(TenantContext.getCurrentTenantId())));

        assertThat(taskTenantId.get(5, TimeUnit.SECONDS)).isEqualTo("000001");
    }

    private JobParametersDTO executeInTheEditor(WorkflowVariablesResolver availableWorkflowVariablesResolver) {
        when(subflowResolver.resolveSubflow("uuid-1", "newWorkflowCall", true))
            .thenReturn(new Subflow("latest-workflow-id", "newWorkflowCall"));
        when(workflowService.getWorkflow("latest-workflow-id"))
            .thenReturn(new Workflow("latest-workflow-id", "{\"tasks\":[]}", Workflow.Format.JSON));
        when(jobService.create(any(), any())).thenThrow(new IllegalStateException("captured"));

        SubflowSyncExecutor subflowSyncExecutor = createSubflowSyncExecutor(availableWorkflowVariablesResolver);

        assertThatThrownBy(
            () -> subflowSyncExecutor.execute("uuid-1", "newWorkflowCall", Map.of("amount", 5), true, 1L, 2L))
                .hasMessage("captured");

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobService).create(jobParametersDTOArgumentCaptor.capture(), any());

        return jobParametersDTOArgumentCaptor.getValue();
    }

    private SubflowSyncExecutor createSubflowSyncExecutor() {
        return createSubflowSyncExecutor(workflowVariablesResolver);
    }

    private SubflowSyncExecutor createSubflowSyncExecutor(
        WorkflowVariablesResolver availableWorkflowVariablesResolver) {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
        ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

        agent.setMaxSubflowDepth(MAX_SUBFLOW_DEPTH);

        @SuppressWarnings("unchecked")
        ObjectProvider<SharedApplicationEventListener> sharedApplicationEventListenerProvider =
            mock(ObjectProvider.class);

        when(sharedApplicationEventListenerProvider.orderedStream()).thenReturn(Stream.empty());

        @SuppressWarnings("unchecked")
        ObjectProvider<PrincipalJobFacade> principalJobFacadeProvider = mock(ObjectProvider.class);

        when(principalJobFacadeProvider.getObject()).thenReturn(principalJobFacade);

        @SuppressWarnings("unchecked")
        ObjectProvider<WorkflowVariablesResolver> workflowVariablesResolverProvider = mock(ObjectProvider.class);

        when(workflowVariablesResolverProvider.getIfAvailable()).thenReturn(availableWorkflowVariablesResolver);

        return workflowSubflowSyncExecutorConfiguration.subflowSyncExecutor(
            applicationProperties, childJobPrincipalFactory, mock(ContextService.class), mock(CounterService.class),
            mock(TaskFileStorage.class), new MockEnvironment(), mock(Evaluator.class),
            mock(ApplicationEventPublisher.class), new ExecutionServiceFactoryImpl(), new JobFacadeFactoryImpl(),
            jobService, principalJobFacadeProvider,
            sharedApplicationEventListenerProvider, mock(SubflowAiAgentDataSource.class), subflowResolver, List.of(),
            mock(TaskExecutionService.class),
            mock(TaskHandlerRegistry.class), workflowService, mock(WorkflowTestConfigurationService.class),
            workflowVariablesResolverProvider);
    }

    private static Job job(Map<String, ?> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);

        return job;
    }

    private static Set<String> findClassNames(Class<?> type) {
        ClassPathScanningCandidateComponentProvider provider =
            new ClassPathScanningCandidateComponentProvider(false);

        provider.addIncludeFilter(new AssignableTypeFilter(type));

        Set<String> classNames = provider.findCandidateComponents(TASK_DISPATCHER_PACKAGE)
            .stream()
            .map(BeanDefinition::getBeanClassName)
            .collect(Collectors.toSet());

        assertThat(classNames).isNotEmpty();

        return classNames;
    }

    @SuppressWarnings("unchecked")
    private static TaskDispatcher<? super Task> mockTaskDispatcher() {
        return mock(TaskDispatcher.class);
    }
}
