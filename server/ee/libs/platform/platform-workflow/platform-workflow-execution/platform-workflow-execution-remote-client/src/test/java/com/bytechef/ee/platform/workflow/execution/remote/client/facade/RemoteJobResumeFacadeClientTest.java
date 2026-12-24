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
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.workflow.execution.remote.grpc.JobResumeFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.PlatformWorkflowExecutionProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    void testCancelSuspendedJobAndIsApprovalResumeId() {
        when(jobResumeFacade.cancelSuspendedJob(1L)).thenReturn(true);
        when(jobResumeFacade.isApprovalResumeId("resume-id")).thenReturn(true);

        assertThat(remoteJobResumeFacadeClient.cancelSuspendedJob(1L)).isTrue();
        assertThat(remoteJobResumeFacadeClient.cancelSuspendedJob(2L)).isFalse();
        assertThat(remoteJobResumeFacadeClient.isApprovalResumeId("resume-id")).isTrue();
        assertThat(remoteJobResumeFacadeClient.isApprovalResumeId("other-id")).isFalse();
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
