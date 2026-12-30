/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.grpc;

import com.bytechef.ee.atlas.execution.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.atlas.execution.remote.grpc.proto.IdRequest;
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
import com.bytechef.ee.remote.grpc.GrpcRemoteExceptionHandler;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongConsumer;
import java.util.function.Supplier;

/**
 * @version ee
 */
public class JobResumeFacadeRemoteServiceGrpcServer
    extends JobResumeFacadeRemoteServiceGrpc.JobResumeFacadeRemoteServiceImplBase {

    private final GrpcRemoteExceptionHandler grpcRemoteExceptionHandler = new GrpcRemoteExceptionHandler();
    private final JobResumeFacade jobResumeFacade;
    private final PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper;
    private final Executor resumeExecutor;

    @SuppressFBWarnings("EI")
    public JobResumeFacadeRemoteServiceGrpcServer(
        JobResumeFacade jobResumeFacade, PlatformWorkflowExecutionProtoMapper platformWorkflowExecutionProtoMapper,
        Executor resumeExecutor) {

        this.jobResumeFacade = jobResumeFacade;
        this.platformWorkflowExecutionProtoMapper = platformWorkflowExecutionProtoMapper;
        this.resumeExecutor = resumeExecutor;
    }

    @Override
    public void cancelSuspendedJob(IdRequest request, StreamObserver<BoolResponse> responseObserver) {
        reply(jobResumeFacade.cancelSuspendedJob(request.getId()), responseObserver);
    }

    @Override
    public void checkResponder(ResponderRequest request, StreamObserver<ResumeJobResponse> responseObserver) {
        reply(
            () -> jobResumeFacade.checkResponder(
                request.getId(), platformWorkflowExecutionProtoMapper.toResponder(request.getResponder())),
            responseObserver);
    }

    @Override
    public void fetchQuestionTextFields(
        ResponderRequest request, StreamObserver<QuestionTextFieldsResponse> responseObserver) {

        responseObserver.onNext(
            platformWorkflowExecutionProtoMapper.toProto(
                jobResumeFacade.fetchQuestionTextFields(
                    request.getId(), platformWorkflowExecutionProtoMapper.toResponder(request.getResponder()))));
        responseObserver.onCompleted();
    }

    @Override
    public void isHumanResponseResumeId(ResumeJobRequest request, StreamObserver<BoolResponse> responseObserver) {
        reply(jobResumeFacade.isHumanResponseResumeId(request.getId()), responseObserver);
    }

    @Override
    public void resumeApproval(ResumeJobRequest request, StreamObserver<ResumeJobResponse> responseObserver) {
        responseObserver.onNext(
            ResumeJobResponse.newBuilder()
                .setOutcome(String.valueOf(jobResumeFacade.resumeApproval(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void resumeExpiredJob(ResumeJobRequest request, StreamObserver<ResumeJobResponse> responseObserver) {
        responseObserver.onNext(
            ResumeJobResponse.newBuilder()
                .setOutcome(String.valueOf(jobResumeFacade.resumeExpiredJob(request.getId())))
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void resumeJob(ResumeJobRequest request, StreamObserver<ResumeJobResponse> responseObserver) {
        Map<String, Object> data = Objects.requireNonNullElse(
            platformWorkflowExecutionProtoMapper.toMap(request.getData()), Map.of());

        reply(
            () -> request.hasResponder()
                ? jobResumeFacade.resumeJob(
                    request.getId(), data, platformWorkflowExecutionProtoMapper.toResponder(request.getResponder()))
                : jobResumeFacade.resumeJob(request.getId(), data),
            responseObserver);
    }

    @Override
    public void resumeJobWithAnswers(
        ResumeJobWithAnswersRequest request, StreamObserver<ResumeJobResponse> responseObserver) {

        reply(
            () -> jobResumeFacade.resumeJobWithAnswers(
                request.getId(), platformWorkflowExecutionProtoMapper.toChoices(request.getChoicesMap()),
                request.getTextsMap(), platformWorkflowExecutionProtoMapper.toResponder(request.getResponder())),
            responseObserver);
    }

    @Override
    public void resumeJobWithChoices(
        ResumeJobWithChoicesRequest request, StreamObserver<ResumeJobResponse> responseObserver) {

        reply(
            () -> jobResumeFacade.resumeJobWithChoices(
                request.getId(), platformWorkflowExecutionProtoMapper.toChoices(request.getChoicesMap()),
                platformWorkflowExecutionProtoMapper.toResponder(request.getResponder())),
            responseObserver);
    }

    @Override
    public void resumeJobWithReply(
        ResumeJobWithReplyRequest request, StreamObserver<ResumeJobResponse> responseObserver) {

        reply(
            () -> jobResumeFacade.resumeJobWithReply(
                request.getId(), request.getReply(),
                platformWorkflowExecutionProtoMapper.toResponder(request.getResponder())),
            responseObserver);
    }

    @Override
    public StreamObserver<ResumeJobStreamingRequest> resumeJobStreaming(
        StreamObserver<ResumeJobStreamingResponse> responseObserver) {

        CompletableFuture<Void> jobIdAcceptedFuture = new CompletableFuture<>();

        return new StreamObserver<>() {

            @Override
            public void onNext(ResumeJobStreamingRequest request) {
                if (request.hasJobIdAccepted()) {
                    jobIdAcceptedFuture.complete(null);

                    return;
                }

                ResumeJobRequest resumeJobRequest = request.getResumeJob();

                resumeExecutor.execute(
                    () -> resumeJobStreaming(resumeJobRequest, jobIdAcceptedFuture, responseObserver));
            }

            @Override
            public void onError(Throwable throwable) {
                jobIdAcceptedFuture.completeExceptionally(throwable);
            }

            @Override
            public void onCompleted() {
                jobIdAcceptedFuture.completeExceptionally(
                    new IllegalStateException("The caller closed the resume before accepting the job id"));
            }
        };
    }

    private static void reply(boolean value, StreamObserver<BoolResponse> responseObserver) {
        responseObserver.onNext(
            BoolResponse.newBuilder()
                .setValue(value)
                .build());
        responseObserver.onCompleted();
    }

    private static void reply(
        Supplier<JobResumeOutcome> jobResumeOutcomeSupplier, StreamObserver<ResumeJobResponse> responseObserver) {

        JobResumeOutcome jobResumeOutcome;

        try {
            jobResumeOutcome = jobResumeOutcomeSupplier.get();
        } catch (ApprovalInputException approvalInputException) {
            responseObserver.onError(ApprovalInputErrors.toStatusException(approvalInputException));

            return;
        }

        responseObserver.onNext(
            ResumeJobResponse.newBuilder()
                .setOutcome(String.valueOf(jobResumeOutcome))
                .build());
        responseObserver.onCompleted();
    }

    private void resumeJobStreaming(
        ResumeJobRequest resumeJobRequest, CompletableFuture<Void> jobIdAcceptedFuture,
        StreamObserver<ResumeJobStreamingResponse> responseObserver) {

        LongConsumer jobIdConsumer = jobId -> {
            responseObserver.onNext(
                ResumeJobStreamingResponse.newBuilder()
                    .setJobId(jobId)
                    .build());

            jobIdAcceptedFuture.join();
        };

        JobResumeOutcome jobResumeOutcome;

        try {
            Map<String, Object> data = Objects.requireNonNullElse(
                platformWorkflowExecutionProtoMapper.toMap(resumeJobRequest.getData()), Map.of());

            jobResumeOutcome = resumeJobRequest.hasResponder()
                ? jobResumeFacade.resumeJobStreaming(
                    resumeJobRequest.getId(), data,
                    platformWorkflowExecutionProtoMapper.toResponder(resumeJobRequest.getResponder()), jobIdConsumer)
                : jobResumeFacade.resumeJobStreaming(resumeJobRequest.getId(), data, jobIdConsumer);
        } catch (ApprovalInputException approvalInputException) {
            responseObserver.onError(ApprovalInputErrors.toStatusException(approvalInputException));

            return;
        } catch (RuntimeException exception) {
            responseObserver.onError(grpcRemoteExceptionHandler.handleException(exception));

            return;
        }

        responseObserver.onNext(
            ResumeJobStreamingResponse.newBuilder()
                .setOutcome(jobResumeOutcome.name())
                .build());
        responseObserver.onCompleted();
    }
}
