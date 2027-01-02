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

package com.bytechef.platform.webhook.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.component.definition.ActionDefinition.WebhookResponse;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.job.sync.executor.JobSyncExecutor;
import com.bytechef.platform.webhook.exception.WebhookErrorType;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry.Registration;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.coordinator.event.TriggerWebhookEvent;
import com.bytechef.platform.workflow.execution.PendingWebhookEnables;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongConsumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class WebhookWorkflowExecutorTest {

    private static final Responder ADMIN = Responder.byteChef("admin@localhost.com", "admin");
    private static final long JOB_ID = 42L;
    private static final WebhookTriggerFlags TRIGGER_FLAGS =
        new WebhookTriggerFlags(false, false, true, true, false);

    private final WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
        PlatformType.AUTOMATION, 1L, "workflow-uuid", "trigger_1");
    private final WebhookRequest webhookRequest = new WebhookRequest(
        Map.of(), Map.of(), null, WebhookMethod.POST);

    private Evaluator evaluator;
    private CacheManager cacheManager;
    private ApplicationEventPublisher eventPublisher;
    private JobPrincipalAccessor jobPrincipalAccessor;
    private JobResumeFacade jobResumeFacade;
    private JobSyncExecutor jobSyncExecutor;
    private PrincipalJobFacade principalJobFacade;
    private SseStreamBridgeRegistry sseStreamBridgeRegistry;
    private WebhookWorkflowExecutor webhookWorkflowExecutor;
    private WebhookWorkflowSyncExecutor webhookWorkflowSyncExecutor;
    private TriggerDefinitionService triggerDefinitionService;
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        evaluator = mock(Evaluator.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        jobResumeFacade = mock(JobResumeFacade.class);
        jobSyncExecutor = mock(JobSyncExecutor.class);
        principalJobFacade = mock(PrincipalJobFacade.class);
        sseStreamBridgeRegistry = mock(SseStreamBridgeRegistry.class);
        webhookWorkflowSyncExecutor = mock(WebhookWorkflowSyncExecutor.class);
        workflowService = mock(WorkflowService.class);

        jobPrincipalAccessor = mock(JobPrincipalAccessor.class);

        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = mock(JobPrincipalAccessorRegistry.class);

        when(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(any())).thenReturn(jobPrincipalAccessor);
        when(jobPrincipalAccessor.getInputMap(anyLong(), anyString())).thenReturn(Map.of());
        when(jobPrincipalAccessor.getWorkflowId(anyLong(), anyString())).thenReturn("workflow-id");
        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString())).thenReturn(true);
        when(evaluator.evaluate(any(), any(), anyBoolean())).thenAnswer(invocation -> invocation.getArgument(0));

        cacheManager = new ConcurrentMapCacheManager();
        triggerDefinitionService = mock(TriggerDefinitionService.class);

        webhookWorkflowExecutor = new WebhookWorkflowExecutorImpl(
            cacheManager, evaluator, eventPublisher, jobPrincipalAccessorRegistry, jobSyncExecutor,
            principalJobFacade, sseStreamBridgeRegistry,
            new SuspendedJobResumer(
                jobResumeFacade, sseStreamBridgeRegistry, Duration.ofMillis(300), Duration.ofMillis(10)),
            webhookWorkflowSyncExecutor, mock(TaskFileStorage.class), triggerDefinitionService, workflowService);
    }

    @Test
    public void testStreamOfARefusedRequestStartsNoRun() {
        Workflow workflow = new Workflow(
            "workflow-id",
            """
                {"triggers": [{"name": "trigger_1", "type": "discord/v1/newAgentMessage"}], "tasks": []}""",
            Workflow.Format.JSON);

        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);
        when(webhookWorkflowSyncExecutor.execute(workflowExecutionId, webhookRequest))
            .thenThrow(new IllegalStateException("Invalid trigger signature."));

        assertThatThrownBy(
            () -> webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, mock(SseStreamBridge.class)))
                .hasMessage("Invalid trigger signature.");

        verifyNoInteractions(principalJobFacade);
    }

    @Test
    public void testResumeStreamingRegistersTheBridgeForTheResumedJob() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge))
            .thenReturn(new Registration(handle, completion));

        givenResumeThatRegisters(JobResumeOutcome.OK);

        assertThat(webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of("approved", true), sseStreamBridge))
            .isEqualTo(JobResumeOutcome.OK);

        verify(jobResumeFacade).resumeJobStreaming(eq("resume-id"), eq(Map.of("approved", true)), any());
        verify(sseStreamBridgeRegistry).registerForResume(JOB_ID, sseStreamBridge);
        verify(handle, never()).close();

        completion.complete(null);

        verify(handle).close();
    }

    @Test
    public void testResumeStreamingPassesThePersonOn() {
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge))
            .thenReturn(new Registration(mock(AutoCloseable.class), new CompletableFuture<>()));

        when(jobResumeFacade.resumeJobStreaming(eq("resume-id"), any(), any(), any())).thenAnswer(invocation -> {
            LongConsumer jobIdConsumer = invocation.getArgument(3);

            jobIdConsumer.accept(JOB_ID);

            return JobResumeOutcome.OK;
        });

        assertThat(
            webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of("approved", true), ADMIN, sseStreamBridge))
                .isEqualTo(JobResumeOutcome.OK);

        verify(jobResumeFacade).resumeJobStreaming(eq("resume-id"), eq(Map.of("approved", true)), eq(ADMIN), any());
        verify(jobResumeFacade, never()).resumeJobStreaming(any(), any(), any());
        verify(sseStreamBridgeRegistry).registerForResume(JOB_ID, sseStreamBridge);
    }

    @Test
    public void testResumeStreamingWithoutAPersonCallsTheMethodWithoutOne() {
        when(jobResumeFacade.resumeJobStreaming(eq("resume-id"), any(), any())).thenReturn(JobResumeOutcome.GONE);

        assertThat(
            webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), null, mock(SseStreamBridge.class)))
                .isEqualTo(JobResumeOutcome.GONE);

        verify(jobResumeFacade, never()).resumeJobStreaming(any(), any(), any(), any());
    }

    @Test
    public void testResumeStreamingOfAResolvedSuspendReturnsGone() {
        when(jobResumeFacade.resumeJobStreaming(eq("resume-id"), any(), any())).thenReturn(JobResumeOutcome.GONE);

        assertThat(webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), mock(SseStreamBridge.class)))
            .isEqualTo(JobResumeOutcome.GONE);

        verify(sseStreamBridgeRegistry, never()).registerForResume(anyLong(), any());
    }

    @Test
    public void testResumeStreamingRetriesWhileTheJobIsNotYetSuspended() {
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge))
            .thenReturn(new Registration(mock(AutoCloseable.class), new CompletableFuture<>()));

        doAnswer(invocation -> JobResumeOutcome.NOT_YET_SUSPENDED)
            .doAnswer(invocation -> JobResumeOutcome.NOT_YET_SUSPENDED)
            .doAnswer(invocation -> {
                LongConsumer jobIdConsumer = invocation.getArgument(2);

                jobIdConsumer.accept(JOB_ID);

                return JobResumeOutcome.OK;
            })
            .when(jobResumeFacade)
            .resumeJobStreaming(eq("resume-id"), any(), any());

        assertThat(webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), sseStreamBridge))
            .isEqualTo(JobResumeOutcome.OK);

        verify(jobResumeFacade, times(3)).resumeJobStreaming(eq("resume-id"), any(), any());
        verify(sseStreamBridgeRegistry, times(1)).registerForResume(JOB_ID, sseStreamBridge);
    }

    @Test
    public void testResumeStreamingOfAJobThatIsNeverSuspendedGivesUp() {
        when(jobResumeFacade.resumeJobStreaming(eq("resume-id"), any(), any()))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), mock(SseStreamBridge.class)))
            .isEqualTo(JobResumeOutcome.NOT_YET_SUSPENDED);
    }

    @Test
    public void testResumeStreamingThatLosesAConcurrentResumeRaceReturnsGone() {
        when(jobResumeFacade.resumeJobStreaming(eq("resume-id"), any(), any()))
            .thenThrow(new IllegalStateException(new OptimisticLockingFailureException("stale job version")));

        assertThat(webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), mock(SseStreamBridge.class)))
            .isEqualTo(JobResumeOutcome.GONE);
    }

    @Test
    public void testResumeStreamingClosesTheRegistrationWhenTheResumeFails() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge))
            .thenReturn(new Registration(handle, new CompletableFuture<>()));

        doAnswer(invocation -> {
            LongConsumer jobIdConsumer = invocation.getArgument(2);

            jobIdConsumer.accept(JOB_ID);

            throw new IllegalStateException("Resume failed");
        })
            .when(jobResumeFacade)
            .resumeJobStreaming(eq("resume-id"), any(), any());

        assertThatThrownBy(() -> webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), sseStreamBridge))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Resume failed");

        verify(handle).close();
    }

    @Test
    public void testResumeStreamingOfAnApprovalWithInvalidInputsPropagatesTheProblems() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(sseStreamBridgeRegistry.registerForResume(JOB_ID, sseStreamBridge))
            .thenReturn(new Registration(handle, new CompletableFuture<>()));

        doAnswer(invocation -> {
            LongConsumer jobIdConsumer = invocation.getArgument(2);

            jobIdConsumer.accept(JOB_ID);

            throw new ApprovalInputException(List.of("'Reason' is required"));
        })
            .when(jobResumeFacade)
            .resumeJobStreaming(eq("resume-id"), any(), any());

        assertThatThrownBy(() -> webhookWorkflowExecutor.resumeStreaming("resume-id", Map.of(), sseStreamBridge))
            .isInstanceOf(ApprovalInputException.class);

        verify(handle).close();
    }

    @Test
    @Disabled
    public void testExecuteAsync() {
        // TODO
    }

    @Test
    @Disabled
    public void testExecuteAsyncSync() {
        // TODO
    }

    @Test
    public void testExecuteAsyncWithStreamBridgeMarksTheJobAsStreamed() {
        givenTrigger(Map.of());

        Registration registration = mock(Registration.class);

        when(registration.completion()).thenReturn(new CompletableFuture<>());
        when(sseStreamBridgeRegistry.register(anyLong(), any())).thenReturn(registration);
        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(new TriggerOutput(Map.of(), null, false));
        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(7L);

        webhookWorkflowExecutor.executeAsync(workflowExecutionId, webhookRequest, mock(SseStreamBridge.class));

        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersArgumentCaptor.capture(), anyLong(), any());

        assertThat(jobParametersArgumentCaptor.getValue()
            .getMetadata()).containsEntry(MetadataConstants.STREAMED_EXECUTION, true);
    }

    @Test
    public void testStreamKeepsTheGivenMetadata() {
        assertThat(
            streamAndCaptureMetadata(
                () -> webhookWorkflowExecutor.stream(
                    workflowExecutionId, webhookRequest,
                    Map.of(MetadataConstants.STARTED_BY, "ana", MetadataConstants.STREAMED_EXECUTION, false),
                    mock(SseStreamBridge.class))))
                        .isEqualTo(
                            Map.of(MetadataConstants.STARTED_BY, "ana", MetadataConstants.STREAMED_EXECUTION, true));
    }

    @Test
    public void testStreamWithoutMetadataNamesNobody() {
        assertThat(
            streamAndCaptureMetadata(
                () -> webhookWorkflowExecutor.stream(
                    workflowExecutionId, webhookRequest, mock(SseStreamBridge.class))))
                        .isEqualTo(Map.of(MetadataConstants.STREAMED_EXECUTION, true));
    }

    @Test
    public void testExecuteStreamedMarksTheJobAsStreamed() {
        givenStreamedJob(new Registration(mock(AutoCloseable.class), new CompletableFuture<>()));

        long jobId = executeStreamed(Map.of(), createdJobId -> {});

        JobParametersDTO jobParameters = captureStreamedJobParameters();

        assertThat(jobId).isEqualTo(JOB_ID);
        assertThat(jobParameters.getWorkflowId()).isEqualTo("workflow-id");
        assertThat(jobParameters.getInputs()).isEqualTo(Map.of("trigger_1", "input"));
        assertThat(jobParameters.getMetadata()).isEqualTo(Map.of(MetadataConstants.STREAMED_EXECUTION, true));

        verifyNoInteractions(webhookWorkflowSyncExecutor);
    }

    @Test
    public void testExecuteStreamedKeepsTheCallersMetadata() {
        givenStreamedJob(new Registration(mock(AutoCloseable.class), new CompletableFuture<>()));

        executeStreamed(Map.of("startedBy", "person"), createdJobId -> {});

        JobParametersDTO jobParameters = captureStreamedJobParameters();

        assertThat(jobParameters.getMetadata()).isEqualTo(
            Map.of("startedBy", "person", MetadataConstants.STREAMED_EXECUTION, true));
    }

    @Test
    public void testExecuteStreamedRegistersTheBridgeBeforeTheStart() {
        List<String> steps = new ArrayList<>();

        when(sseStreamBridgeRegistry.register(eq(JOB_ID), any())).thenAnswer(invocation -> {
            steps.add("register");

            return new Registration(mock(AutoCloseable.class), new CompletableFuture<>());
        });
        when(principalJobFacade.createJob(any(), eq(1L), eq(PlatformType.AUTOMATION), any())).thenAnswer(
            invocation -> {
                LongConsumer jobCreatedCallback = invocation.getArgument(3);

                jobCreatedCallback.accept(JOB_ID);

                steps.add("start");

                return JOB_ID;
            });

        executeStreamed(Map.of(), createdJobId -> steps.add("callback " + createdJobId));

        assertThat(steps).containsExactly("register", "callback " + JOB_ID, "start");
    }

    @Test
    public void testExecuteStreamedClosesTheRegistrationWhenTheRunEnds() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);
        CompletableFuture<Void> completion = new CompletableFuture<>();

        givenStreamedJob(new Registration(handle, completion));

        executeStreamed(Map.of(), createdJobId -> {});

        verify(handle, never()).close();

        completion.complete(null);

        verify(handle).close();
    }

    @Test
    public void testExecuteStreamedClosesTheRegistrationWhenTheCallbackFails() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);

        givenStreamedJob(new Registration(handle, new CompletableFuture<>()));

        assertThatThrownBy(() -> executeStreamed(Map.of(), createdJobId -> {
            throw new IllegalStateException("link failed");
        }))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("link failed");

        verify(handle).close();
    }

    @Test
    public void testExecuteStreamedClosesTheRegistrationWhenTheJobIsNotStarted() throws Exception {
        AutoCloseable handle = mock(AutoCloseable.class);

        when(sseStreamBridgeRegistry.register(eq(JOB_ID), any()))
            .thenReturn(new Registration(handle, new CompletableFuture<>()));
        when(principalJobFacade.createJob(any(), anyLong(), any(), any())).thenAnswer(invocation -> {
            LongConsumer jobCreatedCallback = invocation.getArgument(3);

            jobCreatedCallback.accept(JOB_ID);

            throw new IllegalStateException("commit failed");
        });

        assertThatThrownBy(() -> executeStreamed(Map.of(), createdJobId -> {}))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("commit failed");

        verify(handle).close();
    }

    @Test
    public void testExecuteStreamedSkipsTheCallbackWhenTheRegistrationFails() {
        LongConsumer jobCreatedCallback = mock(LongConsumer.class);

        givenStreamedJob(null);

        when(sseStreamBridgeRegistry.register(anyLong(), any())).thenThrow(new IllegalStateException("not registered"));

        assertThatThrownBy(() -> executeStreamed(Map.of(), jobCreatedCallback))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("not registered");

        verify(jobCreatedCallback, never()).accept(anyLong());
    }

    @Test
    public void testStreamOfADisabledWorkflowReportsAnErrorWithoutRunningTheTrigger() {
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString())).thenReturn(false);

        webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, sseStreamBridge);

        ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());

        assertThat(throwableArgumentCaptor.getValue()).hasMessage("Workflow is disabled.");

        verifyNoInteractions(webhookWorkflowSyncExecutor, principalJobFacade);
    }

    @Test
    public void testStreamOfADisabledWorkflowWithAMissingTriggerReportsThatTheWorkflowIsDisabled() {
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        givenTrigger("trigger_2", "webhook/v1/autoRespondWithHTTP200", false);

        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString())).thenReturn(false);

        CompletableFuture<Void> future = webhookWorkflowExecutor.stream(
            workflowExecutionId, webhookRequest, sseStreamBridge);

        assertThat(future).isCompleted();

        ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());

        assertThat(throwableArgumentCaptor.getValue()).hasMessage("Workflow is disabled.");

        verifyNoInteractions(webhookWorkflowSyncExecutor, principalJobFacade);
    }

    @Test
    public void testValidateReturnsTriggerValidationResponseWithoutExecutingWorkflow() {
        WebhookValidateResponse badRequestResponse = WebhookValidateResponse.badRequest();

        when(webhookWorkflowSyncExecutor.validate(any(), any())).thenReturn(badRequestResponse);

        assertThat(webhookWorkflowExecutor.validate(workflowExecutionId, webhookRequest))
            .isSameAs(badRequestResponse);

        verify(webhookWorkflowSyncExecutor).validate(workflowExecutionId, webhookRequest);
        verifyNoInteractions(eventPublisher, jobSyncExecutor);
    }

    @Test
    public void testExecuteSyncWaitsAtMostTriggerTimeout() {
        assertThat(executeSyncAndCaptureTimeout(Map.of("timeout", 1500))).isEqualTo(Duration.ofMillis(1500));
    }

    @Test
    public void testExecuteSyncWaitsAtMostEvaluatedTriggerTimeout() {
        when(evaluator.evaluate(any(), any(), anyBoolean())).thenReturn(
            Map.of(
                "name", "trigger_1", "type", "webhook/v1/awaitWorkflowAndRespond",
                "parameters", Map.of("timeout", 2000)));

        assertThat(executeSyncAndCaptureTimeout(Map.of("timeout", "${input.timeout}")))
            .isEqualTo(Duration.ofMillis(2000));
    }

    @Test
    public void testExecuteSyncAcceptsNumericTextTriggerTimeout() {
        assertThat(executeSyncAndCaptureTimeout(Map.of("timeout", "1500"))).isEqualTo(Duration.ofMillis(1500));
    }

    @Test
    public void testExecuteSyncUsesDefaultTimeoutWhenTriggerTimeoutIsNotSet() {
        assertThat(executeSyncAndCaptureTimeout(Map.of())).isNull();
    }

    @Test
    public void testExecuteSyncUsesDefaultTimeoutWhenTriggerTimeoutIsNotNumber() {
        assertThat(executeSyncAndCaptureTimeout(Map.of("timeout", "${input.timeout}"))).isNull();
    }

    @Test
    public void testGetWebhookResponseSkipsFacadeWhenResponseTypeIsAbsent() {
        givenTrigger(Map.of());

        assertThat(webhookWorkflowExecutor.getWebhookResponse(workflowExecutionId)).isNull();

        verify(webhookWorkflowSyncExecutor, never()).executeWebhookResponse(any(), any());
        verify(evaluator, never()).evaluate(any(), any(), anyBoolean());
    }

    @Test
    public void testGetWebhookResponseSkipsFacadeWhenResponseTypeIsDefault() {
        givenTrigger(Map.of("responseType", "DEFAULT"));

        assertThat(webhookWorkflowExecutor.getWebhookResponse(workflowExecutionId)).isNull();

        verify(webhookWorkflowSyncExecutor, never()).executeWebhookResponse(any(), any());
    }

    @Test
    public void testGetWebhookResponseEvaluatesParametersAgainstWorkflowInputs() {
        Map<String, String> inputMap = Map.of("redirectUrl", "https://example.com/thanks");
        WebhookResponse expectedWebhookResponse = WebhookResponse.redirect("https://example.com/thanks");

        givenTrigger(Map.of("responseType", "REDIRECT", "redirectUrl", "${redirectUrl}"));

        doReturn(inputMap).when(jobPrincipalAccessor)
            .getInputMap(anyLong(), anyString());
        when(evaluator.evaluate(any(), eq(inputMap), eq(true))).thenReturn(
            Map.of(
                "name", "trigger_1", "type", "webhook/v1/autoRespondWithHTTP200",
                "parameters", Map.of("responseType", "REDIRECT", "redirectUrl", "https://example.com/thanks")));
        when(webhookWorkflowSyncExecutor.executeWebhookResponse(any(), any())).thenReturn(expectedWebhookResponse);

        assertThat(webhookWorkflowExecutor.getWebhookResponse(workflowExecutionId)).isSameAs(expectedWebhookResponse);

        ArgumentCaptor<WorkflowNodeType> workflowNodeTypeArgumentCaptor =
            ArgumentCaptor.forClass(WorkflowNodeType.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, ?>> parametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(webhookWorkflowSyncExecutor).executeWebhookResponse(
            workflowNodeTypeArgumentCaptor.capture(), parametersArgumentCaptor.capture());

        WorkflowNodeType workflowNodeType = workflowNodeTypeArgumentCaptor.getValue();

        assertThat(workflowNodeType.name()).isEqualTo("webhook");
        assertThat(workflowNodeType.operation()).isEqualTo("autoRespondWithHTTP200");
        assertThat(parametersArgumentCaptor.getValue()).extractingByKey("redirectUrl")
            .isEqualTo("https://example.com/thanks");
    }

    @Test
    public void testGetWebhookResponseResolvesLastWorkflowForMinusOnePrincipal() {
        WorkflowExecutionId lastWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, -1L, "workflow-uuid", "trigger_1");

        when(jobPrincipalAccessor.getLastWorkflowId("workflow-uuid")).thenReturn("workflow-id");

        givenTrigger(Map.of());

        assertThat(webhookWorkflowExecutor.getWebhookResponse(lastWorkflowExecutionId)).isNull();

        verify(jobPrincipalAccessor).getLastWorkflowId("workflow-uuid");
    }

    @Nested
    class ExecuteSyncWithSuspendingTask {

        @Test
        void testExecuteSyncRejectsWorkflowWithApprovalStepBeforeRunning() {
            givenWorkflow(workflowTask("approve", "approval/v1/requestApproval"));

            assertThatThrownBy(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(
                    WebhookWorkflowExecutorImpl.suspendingTaskMessage("approve",
                        "approval/v1/requestApproval"));

            verify(webhookWorkflowSyncExecutor, never()).execute(any(), any());
            verify(jobSyncExecutor, never()).startJob(any(), any());
        }

        @Test
        void testExecuteSyncRejectsWorkflowWithWaitStepAfterAnotherStep() {
            givenWorkflow(
                workflowTask("respond", "webhook/v1/responseToWebhookRequest"),
                workflowTask("pause", "wait/v1/waitAfterTimeInterval"));

            assertThatThrownBy(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("'pause' (wait/v1/waitAfterTimeInterval)");

            verify(webhookWorkflowSyncExecutor, never()).execute(any(), any());
        }

        @Test
        void testExecuteSyncRejectsWorkflowWithLegacyWaitForApprovalStep() {
            givenWorkflow(workflowTask("legacy", "waitForApproval/v1"));

            assertThatThrownBy(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("'legacy' (waitForApproval/v1)");
        }

        @Test
        void testExecuteSyncRunsWorkflowWithoutSuspendingStep() {
            givenWorkflow(workflowTask("respond", "webhook/v1/responseToWebhookRequest"));

            IllegalStateException triggerRan = new IllegalStateException("trigger ran");

            when(webhookWorkflowSyncExecutor.execute(any(), any())).thenThrow(triggerRan);

            assertThatThrownBy(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest))
                .isSameAs(triggerRan);
        }

        @Test
        void testExecuteSyncRejectsWorkflowWithApprovalGateBeforeRunning() {
            givenWorkflow(
                new WorkflowTask(
                    Map.of(
                        "name", "agent", "type", "aiAgent/v1/chat",
                        "clusterElements", Map.of(
                            "tools", List.of(
                                Map.of(
                                    "name", "gate", "type", "aiAgentUtils/v1/approvalToolGate",
                                    "clusterElements", Map.of(
                                        "tools", List.of(
                                            Map.of("name", "send", "type", "gmail/v1/sendEmail")))))))));

            assertThatThrownBy(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(WebhookWorkflowExecutorImpl.suspendingTaskMessage("agent", "aiAgent/v1/chat"));

            verify(webhookWorkflowSyncExecutor, never()).execute(any(), any());
            verify(jobSyncExecutor, never()).startJob(any(), any());
        }

        @Test
        void testHasSuspendingTaskDetectsTopLevelApprovalStep() {
            givenWorkflow(workflowTask("approve", "approval/v1/requestApproval"));

            assertThat(webhookWorkflowExecutor.hasSuspendingTask(workflowExecutionId)).isTrue();
        }

        @Test
        void testHasSuspendingTaskDetectsApprovalGateToolOfAiAgent() {
            givenWorkflow(
                new WorkflowTask(
                    Map.of(
                        "name", "agent", "type", "aiAgent/v1/chat",
                        "clusterElements", Map.of(
                            "model", Map.of("name", "model", "type", "openAi/v1/model"),
                            "tools", List.of(
                                Map.of("name", "search", "type", "googleSearch/v1/search"),
                                Map.of(
                                    "name", "gate", "type", "aiAgentUtils/v1/approvalToolGate",
                                    "clusterElements", Map.of(
                                        "tools", List.of(
                                            Map.of("name", "send", "type", "gmail/v1/sendEmail")))))))));

            assertThat(webhookWorkflowExecutor.hasSuspendingTask(workflowExecutionId)).isTrue();
        }

        @Test
        void testHasSuspendingTaskIgnoresAiAgentWithoutApprovalGate() {
            givenWorkflow(
                new WorkflowTask(
                    Map.of(
                        "name", "agent", "type", "aiAgent/v1/chat",
                        "clusterElements", Map.of(
                            "tools", List.of(Map.of("name", "search", "type", "googleSearch/v1/search"))))));

            assertThat(webhookWorkflowExecutor.hasSuspendingTask(workflowExecutionId)).isFalse();
        }

        private void givenWorkflow(WorkflowTask... workflowTasks) {
            Workflow workflow = mock(Workflow.class);

            when(workflow.getExtensions(any(), any(), any())).thenReturn(
                List.of(
                    new WorkflowTrigger(
                        Map.of("name", "trigger_1", "type", "webhook/v1/awaitWorkflowAndRespond"))));
            when(workflow.getTasks(true)).thenReturn(List.of(workflowTasks));
            when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);
        }

        private static WorkflowTask workflowTask(String name, String type) {
            return new WorkflowTask(Map.of("name", name, "type", type));
        }
    }

    @Nested
    class AppEventTrigger {

        @BeforeEach
        void beforeEach() {
            givenTrigger("trigger_1", "appEvent/v1/newEvent", false);
        }

        @Test
        void testExecuteAsyncRefusesTheTrigger() {
            assertTriggerNotCallable(() -> webhookWorkflowExecutor.executeAsync(workflowExecutionId, webhookRequest));
        }

        @Test
        void testExecuteAsyncWithStreamBridgeRefusesTheTrigger() {
            SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

            assertTriggerNotCallable(
                () -> webhookWorkflowExecutor.executeAsync(workflowExecutionId, webhookRequest, sseStreamBridge));

            verifyNoInteractions(sseStreamBridge);
        }

        @Test
        void testExecuteSyncRefusesTheTrigger() {
            assertTriggerNotCallable(() -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest));
        }

        @Test
        void testExecuteSyncWithJobIdListenerRefusesTheTrigger() {
            LongConsumer jobIdListener = mock(LongConsumer.class);

            assertTriggerNotCallable(
                () -> webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest, jobIdListener));

            verifyNoInteractions(jobIdListener);
        }

        @Test
        void testStreamReportsTheRefusedTriggerToTheBridge() {
            SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

            CompletableFuture<Void> future = webhookWorkflowExecutor.stream(
                workflowExecutionId, webhookRequest, sseStreamBridge);

            assertThat(future).isCompleted();

            ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

            verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());
            verify(sseStreamBridge, never()).onEvent(any());
            verify(sseStreamBridge, never()).onComplete();

            assertThat(throwableArgumentCaptor.getValue()).satisfies(this::isTriggerNotCallable);

            verifyNothingStarted();
        }

        @Test
        void testIsWorkflowDisabledStillReadsTheTrigger() {
            assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isFalse();

            givenTrigger("trigger_1", "appEvent/v1/newEvent", true);

            assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isTrue();
        }

        private void assertTriggerNotCallable(ThrowingCallable throwingCallable) {
            assertThatThrownBy(throwingCallable).satisfies(this::isTriggerNotCallable);

            verifyNothingStarted();
        }

        private void isTriggerNotCallable(Throwable throwable) {
            assertThat(throwable).isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> {
                    assertThat(configurationException.getEntityClass()).isEqualTo(WebhookErrorType.class);
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(WebhookErrorType.TRIGGER_NOT_CALLABLE.getErrorKey());
                });
        }

        private void verifyNothingStarted() {
            verifyNoInteractions(
                eventPublisher, jobSyncExecutor, principalJobFacade, sseStreamBridgeRegistry,
                webhookWorkflowSyncExecutor);
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "apiPlatform/v1/newApiRequest", "request/v1/autoRespondWithHTTP200", "webhook/v1/autoRespondWithHTTP200"
        })
    void testExecuteAsyncPublishesTheEventOfOtherTriggers(String type) {
        givenTrigger("trigger_1", type, false);

        webhookWorkflowExecutor.executeAsync(workflowExecutionId, webhookRequest);

        verify(eventPublisher).publishEvent(any(TriggerWebhookEvent.class));
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "apiPlatform/v1/newApiRequest", "request/v1/autoRespondWithHTTP200", "webhook/v1/autoRespondWithHTTP200"
        })
    void testExecuteSyncRunsTheJobOfOtherTriggers(String type) {
        stubSyncExecution(Map.of());
        givenTrigger("trigger_1", type, false);

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest);

        verify(jobSyncExecutor).startJob(any(), any());
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "apiPlatform/v1/newApiRequest", "request/v1/autoRespondWithHTTP200", "webhook/v1/autoRespondWithHTTP200"
        })
    void testStreamStartsTheJobOfOtherTriggers(String type) {
        givenTrigger("trigger_1", type, false);

        Registration registration = mock(Registration.class);
        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        when(registration.completion()).thenReturn(CompletableFuture.completedFuture(null));
        when(sseStreamBridgeRegistry.register(anyLong(), any())).thenReturn(registration);
        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(new TriggerOutput(Map.of(), null, false));

        webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, sseStreamBridge);

        verify(principalJobFacade).createJob(any(), anyLong(), any());
        verify(sseStreamBridge).onComplete();
        verify(sseStreamBridge, never()).onError(any());
    }

    @Test
    public void testExecuteSyncReportsTheJobIdBeforeWaitingOnTheJob() {
        stubSyncExecution(Map.of());

        LongConsumer jobIdListener = mock(LongConsumer.class);

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest, jobIdListener);

        InOrder inOrder = inOrder(jobSyncExecutor, jobIdListener);

        inOrder.verify(jobSyncExecutor)
            .startJob(any(), any());
        inOrder.verify(jobIdListener)
            .accept(JOB_ID);
        inOrder.verify(jobSyncExecutor)
            .awaitJob(eq(JOB_ID), anyBoolean(), any(), any());
    }

    @Test
    public void testExecuteSyncPassesTheMetadataToTheJob() {
        stubSyncExecution(Map.of());

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest, Map.of("startedFromApp", true));

        assertThat(captureJobMetadata()).isEqualTo(Map.of("startedFromApp", true));
    }

    @Test
    public void testExecuteSyncPassesTheMetadataToTheJobOfEveryTriggerValue() {
        stubSyncExecution(Map.of());

        when(webhookWorkflowSyncExecutor.execute(any(), any()))
            .thenReturn(new TriggerOutput(List.of(Map.of("id", 1), Map.of("id", 2)), null, false));

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest, Map.of("startedFromApp", true));

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobSyncExecutor, times(2)).startJob(jobParametersDTOArgumentCaptor.capture(), any());

        assertThat(jobParametersDTOArgumentCaptor.getAllValues())
            .allSatisfy(
                jobParametersDTO -> assertThat(jobParametersDTO.getMetadata())
                    .isEqualTo(Map.of("startedFromApp", true)));
    }

    @Test
    public void testExecuteSyncWithoutMetadataMarksNothing() {
        stubSyncExecution(Map.of());

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest);

        assertThat(captureJobMetadata()).isEmpty();
    }

    @Test
    public void testStopSyncJobStopsTheJobOnTheSyncExecutor() {
        webhookWorkflowExecutor.stopSyncJob(JOB_ID);

        verify(jobSyncExecutor).stopJob(JOB_ID);
    }

    @Test
    public void testIsWorkflowDisabledWhenTriggerDisabled() {
        givenTrigger("trigger_1", "webhook/v1/webhook", true);

        assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isTrue();
    }

    @Test
    public void testIsWorkflowDisabledFalseForEnabledTrigger() {
        givenTrigger("trigger_1", "webhook/v1/webhook", false);

        assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isFalse();
    }

    @Test
    public void testIsWorkflowDisabledFalseForDisabledManualTrigger() {
        givenTrigger("trigger_1", "manual/v1/manual", true);

        assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isFalse();
    }

    @Test
    public void testIsWorkflowDisabledFalseForUnknownTrigger() {
        givenTrigger("other_trigger", "webhook/v1/webhook", true);

        assertThat(webhookWorkflowExecutor.isWorkflowDisabled(workflowExecutionId)).isFalse();
    }

    @Test
    public void testStreamRejectsDisabledTrigger() {
        givenTrigger("trigger_1", "webhook/v1/webhook", true);

        SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);

        webhookWorkflowExecutor.stream(workflowExecutionId, webhookRequest, sseStreamBridge);

        ArgumentCaptor<Throwable> throwableArgumentCaptor = ArgumentCaptor.forClass(Throwable.class);

        verify(sseStreamBridge).onError(throwableArgumentCaptor.capture());

        assertThat(throwableArgumentCaptor.getValue()).hasMessage("Workflow is disabled.");

        verify(principalJobFacade, never()).createJob(any(), anyLong(), any());
    }

    @Test
    void testTriggerTypeIsReadFromTheWorkflow() {
        givenTrigger("trigger_1", "microsoftTeamsBot/v1/newMessage", false);

        assertThat(webhookWorkflowExecutor.getTriggerType(workflowExecutionId))
            .isEqualTo(new WorkflowNodeType("microsoftTeamsBot", 1, "newMessage"));
    }

    private Map<String, ?> captureJobMetadata() {
        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(jobSyncExecutor).startJob(jobParametersDTOArgumentCaptor.capture(), any());

        JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

        return jobParametersDTO.getMetadata();
    }

    private void givenTrigger(String triggerName, String type, boolean disabled) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions(any(), any(), any())).thenReturn(
            List.of(
                new WorkflowTrigger(
                    Map.of("name", triggerName, "type", type, "disabled", disabled, "parameters", Map.of()))));
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);
    }

    private void givenTrigger(Map<String, ?> triggerParameters) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions(any(), any(), any())).thenReturn(
            List.of(
                new WorkflowTrigger(
                    Map.of(
                        "name", "trigger_1", "type", "webhook/v1/autoRespondWithHTTP200",
                        "parameters", triggerParameters))));
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);
    }

    private Duration executeSyncAndCaptureTimeout(Map<String, ?> triggerParameters) {
        stubSyncExecution(triggerParameters);

        webhookWorkflowExecutor.executeSync(workflowExecutionId, webhookRequest);

        ArgumentCaptor<Duration> timeoutArgumentCaptor = ArgumentCaptor.forClass(Duration.class);

        verify(jobSyncExecutor).awaitJob(eq(JOB_ID), anyBoolean(), any(), timeoutArgumentCaptor.capture());

        return timeoutArgumentCaptor.getValue();
    }

    private void stubSyncExecution(Map<String, ?> triggerParameters) {
        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions(any(), any(), any())).thenReturn(
            List.of(
                new WorkflowTrigger(
                    Map.of(
                        "name", "trigger_1", "type", "webhook/v1/awaitWorkflowAndRespond",
                        "parameters", triggerParameters))));
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);
        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(new TriggerOutput(Map.of(), null, false));
        when(jobSyncExecutor.startJob(any(), any())).thenReturn(JOB_ID);
        when(jobSyncExecutor.awaitJob(anyLong(), anyBoolean(), any(), any())).thenReturn(new Job());
    }

    @Test
    public void testPendingEnableIsReportedWhileTheDeploymentIsNotVisible() {
        savePendingWebhookEnable();

        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString()))
            .thenThrow(new IllegalArgumentException("Project deployment not found"));

        assertThat(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(workflowExecutionId))
            .contains(TRIGGER_FLAGS);
    }

    @Test
    public void testPendingEnableIsReportedWhileTheDeployedVersionHasNoSuchTrigger() {
        savePendingWebhookEnable();

        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions("triggers", WorkflowTrigger.class, List.of())).thenReturn(List.of());
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);

        assertThat(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(workflowExecutionId))
            .contains(TRIGGER_FLAGS);
    }

    @Test
    public void testPendingEnableIsNotReportedForATriggerThatIsAlreadyLive() {
        savePendingWebhookEnable();

        Workflow workflow = mock(Workflow.class);

        when(workflow.getExtensions("triggers", WorkflowTrigger.class, List.of())).thenReturn(
            List.of(
                new WorkflowTrigger(Map.of("name", "trigger_1", "type", "whatsApp/v1/messageReceived"))));
        when(workflowService.getWorkflow("workflow-id")).thenReturn(workflow);

        assertThat(webhookWorkflowExecutor.fetchPendingWebhookTriggerFlags(workflowExecutionId)).isEmpty();
    }

    private JobParametersDTO captureStreamedJobParameters() {
        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(
            jobParametersArgumentCaptor.capture(), eq(1L), eq(PlatformType.AUTOMATION), any());

        return jobParametersArgumentCaptor.getValue();
    }

    private long executeStreamed(Map<String, ?> metadata, LongConsumer jobCreatedCallback) {
        return webhookWorkflowExecutor.executeStreamed(
            "workflow-id", 1L, PlatformType.AUTOMATION, Map.of("trigger_1", "input"), metadata,
            mock(SseStreamBridge.class), jobCreatedCallback);
    }

    private void givenStreamedJob(@Nullable Registration registration) {
        when(sseStreamBridgeRegistry.register(eq(JOB_ID), any())).thenReturn(registration);
        when(principalJobFacade.createJob(any(), anyLong(), any(), any())).thenAnswer(invocation -> {
            LongConsumer jobCreatedCallback = invocation.getArgument(3);

            jobCreatedCallback.accept(JOB_ID);

            return JOB_ID;
        });
    }

    private void givenResumeThatRegisters(JobResumeOutcome outcome) {
        doAnswer(invocation -> {
            LongConsumer jobIdConsumer = invocation.getArgument(2);

            jobIdConsumer.accept(JOB_ID);

            return outcome;
        })
            .when(jobResumeFacade)
            .resumeJobStreaming(eq("resume-id"), any(), any());
    }

    private void savePendingWebhookEnable() {
        PendingWebhookEnables pendingWebhookEnables = new PendingWebhookEnables(cacheManager);

        pendingWebhookEnables.save(
            workflowExecutionId, WorkflowNodeType.ofType("whatsApp/v1/messageReceived"), Map.of(), 7L);

        when(triggerDefinitionService.getWebhookTriggerFlags("whatsApp", 1, "messageReceived"))
            .thenReturn(TRIGGER_FLAGS);
    }

    private Map<String, Object> streamAndCaptureMetadata(Runnable streamRunnable) {
        Registration registration = mock(Registration.class);

        givenTrigger("trigger_1", "webhook/v1/webhook", false);

        when(jobPrincipalAccessor.isWorkflowEnabled(anyLong(), anyString())).thenReturn(true);
        when(registration.completion()).thenReturn(new CompletableFuture<>());
        when(sseStreamBridgeRegistry.register(anyLong(), any())).thenReturn(registration);
        when(webhookWorkflowSyncExecutor.execute(any(), any())).thenReturn(new TriggerOutput(Map.of(), null, false));
        when(principalJobFacade.createJob(any(), anyLong(), any())).thenReturn(7L);

        streamRunnable.run();

        ArgumentCaptor<JobParametersDTO> jobParametersArgumentCaptor = ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(principalJobFacade).createJob(jobParametersArgumentCaptor.capture(), anyLong(), any());

        JobParametersDTO jobParametersDTO = jobParametersArgumentCaptor.getValue();

        return jobParametersDTO.getMetadata();
    }
}
