/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.client.facade;

import com.bytechef.ee.atlas.execution.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.IdRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.ApprovalInputErrors;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.PlatformWorkflowExecutionProtoMapper;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.JobResumeFacadeRemoteServiceGrpc;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.QuestionTextFieldsResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResponderRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobStreamingRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobStreamingResponse;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobWithAnswersRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobWithChoicesRequest;
import com.bytechef.ee.platform.workflow.execution.remote.grpc.proto.ResumeJobWithReplyRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.google.protobuf.Empty;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.BlockingClientCall;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteJobResumeFacadeClient implements JobResumeFacade {

    private static final String EXECUTION_APP = "execution-app";

    private final PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteJobResumeFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.platformWorkflowExecutionProtoMapper = new PlatformWorkflowExecutionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public boolean cancelApproval(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean cancelSubflowWait(long jobId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean cancelSuspendedJob(long jobId) {
        try {
            BoolResponse boolResponse = getStub().cancelSuspendedJob(
                IdRequest.newBuilder()
                    .setId(jobId)
                    .build());

            return boolResponse.getValue();
        } catch (StatusRuntimeException statusRuntimeException) {
            throw toException(statusRuntimeException);
        }
    }

    @Override
    public JobResumeOutcome checkResponder(String id, Responder responder) {
        return resume(() -> getStub().checkResponder(toResponderRequest(id, responder)));
    }

    @Override
    public QuestionTextFields fetchQuestionTextFields(String id, Responder responder) {
        QuestionTextFieldsResponse questionTextFieldsResponse;

        try {
            questionTextFieldsResponse = getStub().fetchQuestionTextFields(toResponderRequest(id, responder));
        } catch (StatusRuntimeException statusRuntimeException) {
            throw toException(statusRuntimeException);
        }

        return platformWorkflowExecutionProtoMapper.toQuestionTextFields(questionTextFieldsResponse);
    }

    @Override
    public boolean isHumanResponseResumeId(String id) {
        BoolResponse boolResponse = getStub().isHumanResponseResumeId(
            ResumeJobRequest.newBuilder()
                .setId(id)
                .build());

        return boolResponse.getValue();
    }

    @Override
    public void restartFailedJob(long jobId, @Nullable Instant failedStartDate) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void restartFailedJobKeepingRestarter(long jobId, @Nullable Instant failedStartDate) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void restartJob(long jobId, @Nullable String restartedBy) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JobResumeOutcome resumeExpiredJob(String id) {
        ResumeJobResponse resumeJobResponse;

        try {
            resumeJobResponse = getStub().resumeExpiredJob(
                ResumeJobRequest.newBuilder()
                    .setId(id)
                    .build());
        } catch (StatusRuntimeException statusRuntimeException) {
            throw toException(statusRuntimeException);
        }

        return JobResumeOutcome.valueOf(resumeJobResponse.getOutcome());
    }

    @Override
    public JobResumeOutcome resumeApproval(String token) {
        ResumeJobResponse resumeJobResponse;

        try {
            resumeJobResponse = getStub().resumeApproval(
                ResumeJobRequest.newBuilder()
                    .setId(token)
                    .build());
        } catch (StatusRuntimeException statusRuntimeException) {
            throw toException(statusRuntimeException);
        }

        return JobResumeOutcome.valueOf(resumeJobResponse.getOutcome());
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data) {
        return resume(
            () -> getStub().resumeJob(
                ResumeJobRequest.newBuilder()
                    .setData(platformWorkflowExecutionProtoMapper.toBytes(data))
                    .setId(id)
                    .build()));
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data, Responder responder) {
        return resume(
            () -> getStub().resumeJob(
                ResumeJobRequest.newBuilder()
                    .setData(platformWorkflowExecutionProtoMapper.toBytes(data))
                    .setId(id)
                    .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
                    .build()));
    }

    @Override
    public JobResumeOutcome resumeJobWithAnswers(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder) {

        return resume(
            () -> getStub().resumeJobWithAnswers(
                ResumeJobWithAnswersRequest.newBuilder()
                    .setId(id)
                    .putAllChoices(platformWorkflowExecutionProtoMapper.toProto(choices))
                    .putAllTexts(texts)
                    .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
                    .build()));
    }

    @Override
    public JobResumeOutcome resumeJobWithChoices(
        String id, Map<Integer, List<Integer>> choices, Responder responder) {

        return resume(
            () -> getStub().resumeJobWithChoices(
                ResumeJobWithChoicesRequest.newBuilder()
                    .setId(id)
                    .putAllChoices(platformWorkflowExecutionProtoMapper.toProto(choices))
                    .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
                    .build()));
    }

    @Override
    public JobResumeOutcome resumeJobWithReply(String id, String reply, Responder responder) {
        return resume(
            () -> getStub().resumeJobWithReply(
                ResumeJobWithReplyRequest.newBuilder()
                    .setId(id)
                    .setReply(reply)
                    .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
                    .build()));
    }

    @Override
    public JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, LongConsumer jobIdConsumer) {

        return resumeJobStreaming(
            ResumeJobRequest.newBuilder()
                .setData(platformWorkflowExecutionProtoMapper.toBytes(data))
                .setId(id)
                .build(),
            jobIdConsumer);
    }

    @Override
    public JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, Responder responder, LongConsumer jobIdConsumer) {

        return resumeJobStreaming(
            ResumeJobRequest.newBuilder()
                .setData(platformWorkflowExecutionProtoMapper.toBytes(data))
                .setId(id)
                .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
                .build(),
            jobIdConsumer);
    }

    @Override
    public JobResumeOutcome resumeRestrictedJob(String id, Map<String, Object> data, Responder responder) {
        throw new UnsupportedOperationException();
    }

    private JobResumeOutcome resumeJobStreaming(ResumeJobRequest resumeJobRequest, LongConsumer jobIdConsumer) {
        String id = resumeJobRequest.getId();

        BlockingClientCall<ResumeJobStreamingRequest, ResumeJobStreamingResponse> blockingClientCall =
            JobResumeFacadeRemoteServiceGrpc.newBlockingV2Stub(grpcChannels.getChannel(EXECUTION_APP))
                .resumeJobStreaming();

        try {
            blockingClientCall.write(
                ResumeJobStreamingRequest.newBuilder()
                    .setResumeJob(resumeJobRequest)
                    .build());

            ResumeJobStreamingResponse resumeJobStreamingResponse = blockingClientCall.read();

            if (resumeJobStreamingResponse != null && resumeJobStreamingResponse.hasJobId()) {
                jobIdConsumer.accept(resumeJobStreamingResponse.getJobId());

                blockingClientCall.write(
                    ResumeJobStreamingRequest.newBuilder()
                        .setJobIdAccepted(Empty.getDefaultInstance())
                        .build());

                resumeJobStreamingResponse = blockingClientCall.read();
            }

            blockingClientCall.halfClose();

            if (resumeJobStreamingResponse == null || !resumeJobStreamingResponse.hasOutcome()) {
                throw new IllegalStateException("The resume of " + id + " ended without an outcome");
            }

            return JobResumeOutcome.valueOf(resumeJobStreamingResponse.getOutcome());
        } catch (StatusException statusException) {
            throw toException(new StatusRuntimeException(statusException.getStatus(), statusException.getTrailers()));
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();

            blockingClientCall.cancel("Interrupted", interruptedException);

            throw new IllegalStateException("Interrupted while resuming " + id, interruptedException);
        } catch (RuntimeException exception) {
            blockingClientCall.cancel("The resume failed on the caller", exception);

            throw exception;
        }
    }

    private static JobResumeOutcome resume(Supplier<ResumeJobResponse> resumeJobResponseSupplier) {
        ResumeJobResponse resumeJobResponse;

        try {
            resumeJobResponse = resumeJobResponseSupplier.get();
        } catch (StatusRuntimeException statusRuntimeException) {
            throw toException(statusRuntimeException);
        }

        return JobResumeOutcome.valueOf(resumeJobResponse.getOutcome());
    }

    private ResponderRequest toResponderRequest(String id, Responder responder) {
        return ResponderRequest.newBuilder()
            .setId(id)
            .setResponder(platformWorkflowExecutionProtoMapper.toProto(responder))
            .build();
    }

    private static RuntimeException toException(StatusRuntimeException statusRuntimeException) {
        Status status = statusRuntimeException.getStatus();

        if (status.getCode() == Status.Code.ABORTED) {
            return new OptimisticLockingFailureException(status.getDescription(), statusRuntimeException);
        }

        Optional<ApprovalInputException> approvalInputExceptionOptional = ApprovalInputErrors.fetchException(
            statusRuntimeException.getTrailers());

        if (approvalInputExceptionOptional.isPresent()) {
            ApprovalInputException approvalInputException = approvalInputExceptionOptional.get();

            approvalInputException.initCause(statusRuntimeException);

            return approvalInputException;
        }

        return statusRuntimeException;
    }

    private JobResumeFacadeRemoteServiceGrpc.JobResumeFacadeRemoteServiceBlockingStub getStub() {
        return JobResumeFacadeRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }
}
