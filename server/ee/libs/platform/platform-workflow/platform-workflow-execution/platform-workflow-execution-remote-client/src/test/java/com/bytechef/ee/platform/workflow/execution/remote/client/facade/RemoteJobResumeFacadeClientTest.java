/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.workflow.execution.remote.grpc.JobResumeFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.PlatformWorkflowExecutionProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.ee.remote.grpc.interceptor.TenantContextClientInterceptor;
import com.bytechef.ee.remote.grpc.interceptor.TenantContextServerInterceptor;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.concurrent.TenantTaskDecorator;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteJobResumeFacadeClientTest {

    private static final Responder ADMIN = Responder.byteChef("admin@example.com", null);
    private static final Responder ANA = Responder.slack("U1", "@ana", Set.of(10L));
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteJobResumeFacadeClient remoteJobResumeFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new JobResumeFacadeRemoteServiceGrpcServer(
                jobResumeFacade, new PlatformWorkflowExecutionProtoMapper(OBJECT_MAPPER), executorService),
            List.of(), List.of());

        remoteJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
        executorService.shutdownNow();
    }

    @Test
    void testCancelSuspendedJobAndIsHumanResponseResumeId() {
        when(jobResumeFacade.cancelSuspendedJob(1L)).thenReturn(true);
        when(jobResumeFacade.isHumanResponseResumeId("resume-id")).thenReturn(true);

        assertThat(remoteJobResumeFacadeClient.cancelSuspendedJob(1L)).isTrue();
        assertThat(remoteJobResumeFacadeClient.cancelSuspendedJob(2L)).isFalse();
        assertThat(remoteJobResumeFacadeClient.isHumanResponseResumeId("resume-id")).isTrue();
        assertThat(remoteJobResumeFacadeClient.isHumanResponseResumeId("other-id")).isFalse();
    }

    @Test
    void testCheckResponderSendsTheTokenAndTheResponder() {
        when(jobResumeFacade.checkResponder("token", ANA)).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        assertThat(remoteJobResumeFacadeClient.checkResponder("token", ANA)).isEqualTo(JobResumeOutcome.NOT_ALLOWED);
    }

    @Test
    void testFetchQuestionTextFieldsReadsTheTextFields() {
        QuestionTextFields questionTextFields = new QuestionTextFields(
            JobResumeOutcome.OK, List.of(new QuestionTextField(2, "Note"), new QuestionTextField(0, "Plan")));

        when(jobResumeFacade.fetchQuestionTextFields("token", ANA)).thenReturn(questionTextFields);

        assertThat(remoteJobResumeFacadeClient.fetchQuestionTextFields("token", ANA)).isEqualTo(questionTextFields);
    }

    @Test
    void testResumeJobSendsTheDecisionAndTheResponder() {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true), ADMIN)).thenReturn(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true), ANA))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true))).thenReturn(JobResumeOutcome.GONE);

        assertThat(remoteJobResumeFacadeClient.resumeJob("token", Map.of("approved", true), ADMIN))
            .isEqualTo(JobResumeOutcome.OK);
        assertThat(remoteJobResumeFacadeClient.resumeJob("token", Map.of("approved", true), ANA))
            .isEqualTo(JobResumeOutcome.NOT_ALLOWED);
        assertThat(remoteJobResumeFacadeClient.resumeJob("token", Map.of("approved", true)))
            .isEqualTo(JobResumeOutcome.GONE);
    }

    @Test
    void testResumeJobWithAnswersSendsTheChoicesTheTextsAndTheResponder() {
        Map<Integer, List<Integer>> choices = Map.of(1, List.of(0), 2, List.of());

        when(jobResumeFacade.resumeJobWithAnswers("token", choices, Map.of(0, "Both"), ANA))
            .thenReturn(JobResumeOutcome.OK);

        assertThat(remoteJobResumeFacadeClient.resumeJobWithAnswers("token", choices, Map.of(0, "Both"), ANA))
            .isEqualTo(JobResumeOutcome.OK);
    }

    @Test
    void testResumeJobWithChoicesSendsTheChoicesAndTheResponder() {
        when(jobResumeFacade.resumeJobWithChoices("token", Map.of(0, List.of(1, 2)), ANA))
            .thenReturn(JobResumeOutcome.OK);

        assertThat(remoteJobResumeFacadeClient.resumeJobWithChoices("token", Map.of(0, List.of(1, 2)), ANA))
            .isEqualTo(JobResumeOutcome.OK);
    }

    @Test
    void testResumeJobWithReplySendsTheReplyAndTheResponder() {
        when(jobResumeFacade.resumeJobWithReply("token", "Both, please", ANA)).thenReturn(JobResumeOutcome.OK);

        assertThat(remoteJobResumeFacadeClient.resumeJobWithReply("token", "Both, please", ANA))
            .isEqualTo(JobResumeOutcome.OK);
    }

    @Test
    void testResumeJobStreamingCarriesTheResponder() {
        when(jobResumeFacade.resumeJobStreaming(eq("id"), eq(Map.of("approved", true)), eq(ADMIN), any()))
            .thenReturn(JobResumeOutcome.OK);

        assertThat(
            remoteJobResumeFacadeClient.resumeJobStreaming("id", Map.of("approved", true), ADMIN, jobId -> {}))
                .isEqualTo(JobResumeOutcome.OK);

        verify(jobResumeFacade).resumeJobStreaming(eq("id"), eq(Map.of("approved", true)), eq(ADMIN), any());
        verify(jobResumeFacade, never()).resumeJobStreaming(any(), any(), any());
    }

    @Test
    void testResumeJobStreamingWithoutAResponderCallsTheMethodWithoutOne() {
        when(jobResumeFacade.resumeJobStreaming(eq("id"), eq(Map.of("approved", true)), any()))
            .thenReturn(JobResumeOutcome.OK);

        assertThat(remoteJobResumeFacadeClient.resumeJobStreaming("id", Map.of("approved", true), jobId -> {}))
            .isEqualTo(JobResumeOutcome.OK);

        verify(jobResumeFacade).resumeJobStreaming(eq("id"), eq(Map.of("approved", true)), any());
        verify(jobResumeFacade, never()).resumeJobStreaming(any(), any(), any(), any());
    }

    @Test
    void testResumeJobStreamingRunsInTheTenantOfTheCaller() throws IOException {
        AtomicReference<String> tenantIdReference = new AtomicReference<>();
        TenantTaskDecorator tenantTaskDecorator = new TenantTaskDecorator();

        when(jobResumeFacade.resumeJobStreaming(any(), any(), any())).thenAnswer(invocation -> {
            tenantIdReference.set(TenantContext.getCurrentTenantId());

            return JobResumeOutcome.OK;
        });

        try (InProcessGrpc tenantInProcessGrpc = new InProcessGrpc(
            new JobResumeFacadeRemoteServiceGrpcServer(
                jobResumeFacade, new PlatformWorkflowExecutionProtoMapper(OBJECT_MAPPER),
                runnable -> executorService.execute(tenantTaskDecorator.decorate(runnable))),
            List.of(new TenantContextServerInterceptor()), List.of(new TenantContextClientInterceptor()))) {

            RemoteJobResumeFacadeClient tenantJobResumeFacadeClient = new RemoteJobResumeFacadeClient(
                new FixedGrpcChannels(tenantInProcessGrpc.channel()), OBJECT_MAPPER);

            JobResumeOutcome outcome = TenantContext.callWithTenantId(
                "acme",
                () -> tenantJobResumeFacadeClient.resumeJobStreaming("id", Map.of("approved", true), jobId -> {}));

            assertThat(outcome).isEqualTo(JobResumeOutcome.OK);
        }

        assertThat(tenantIdReference.get()).isEqualTo("acme");
    }

    @Test
    void testInvalidApprovalInputsKeepTheirErrors() {
        List<String> errors = List.of("'Količina' is required", "'File' must be a file");

        when(jobResumeFacade.resumeJob(eq("token"), any()))
            .thenThrow(new ApprovalInputException(errors));
        when(jobResumeFacade.resumeJobStreaming(eq("token"), any(), any()))
            .thenThrow(new ApprovalInputException(errors));

        assertThatThrownBy(() -> remoteJobResumeFacadeClient.resumeJob("token", Map.of("approved", true)))
            .isInstanceOfSatisfying(
                ApprovalInputException.class,
                approvalInputException -> assertThat(approvalInputException.getErrors()).isEqualTo(errors));
        assertThatThrownBy(
            () -> remoteJobResumeFacadeClient.resumeJobStreaming("token", Map.of("approved", true), jobId -> {}))
                .isInstanceOfSatisfying(
                    ApprovalInputException.class,
                    approvalInputException -> assertThat(approvalInputException.getErrors()).isEqualTo(errors));
    }
}
