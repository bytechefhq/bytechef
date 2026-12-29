/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.grpc;

import com.bytechef.ee.platform.openquestion.remote.grpc.proto.ClaimResponse;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.ConversationOpenQuestionsRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.DeleteExpiredBeforeRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionAnswerRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionIdRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionJobRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionRemoteServiceGrpc;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionSentRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionsResponse;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.RemoteOpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import com.google.protobuf.Empty;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenQuestionRemoteServiceGrpcServer
    extends OpenQuestionRemoteServiceGrpc.OpenQuestionRemoteServiceImplBase {

    private final OpenQuestionProtoMapper openQuestionProtoMapper;
    private final OpenQuestionService openQuestionService;

    @SuppressFBWarnings("EI")
    public OpenQuestionRemoteServiceGrpcServer(
        OpenQuestionProtoMapper openQuestionProtoMapper, OpenQuestionService openQuestionService) {

        this.openQuestionProtoMapper = openQuestionProtoMapper;
        this.openQuestionService = openQuestionService;
    }

    @Override
    public void claim(OpenQuestionAnswerRequest request, StreamObserver<ClaimResponse> responseObserver) {
        ClaimResult claimResult = openQuestionService.claim(request.getId(), request.getAnswerMessageId());

        reply(
            ClaimResponse.newBuilder()
                .setClaimResult(claimResult.name())
                .build(),
            responseObserver);
    }

    @Override
    public void close(OpenQuestionAnswerRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.close(
            request.getId(), request.hasAnswerMessageId() ? request.getAnswerMessageId() : null);

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void closeJobOpenQuestions(OpenQuestionJobRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.closeJobOpenQuestions(request.getJobId());

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void closeKeepingAnswerMessage(OpenQuestionIdRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.closeKeepingAnswerMessage(request.getId());

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void confirmSent(OpenQuestionSentRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.confirmSent(request.getId(), request.getMessageId());

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void create(RemoteOpenQuestion request, StreamObserver<RemoteOpenQuestion> responseObserver) {
        reply(
            openQuestionProtoMapper.toProto(
                openQuestionService.create(openQuestionProtoMapper.toOpenQuestion(request))),
            responseObserver);
    }

    @Override
    public void delete(OpenQuestionIdRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.delete(request.getId());

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void deleteExpiredBefore(DeleteExpiredBeforeRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.deleteExpiredBefore(openQuestionProtoMapper.toInstant(request.getInstant()));

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    @Override
    public void getConversationOpenQuestions(
        ConversationOpenQuestionsRequest request, StreamObserver<OpenQuestionsResponse> responseObserver) {

        reply(
            openQuestionProtoMapper.toResponse(
                openQuestionService.getConversationOpenQuestions(
                    request.getComponentName(), request.getConversationId())),
            responseObserver);
    }

    @Override
    public void getJobOpenQuestions(
        OpenQuestionJobRequest request, StreamObserver<OpenQuestionsResponse> responseObserver) {

        reply(
            openQuestionProtoMapper.toResponse(openQuestionService.getJobOpenQuestions(request.getJobId())),
            responseObserver);
    }

    @Override
    public void release(OpenQuestionAnswerRequest request, StreamObserver<Empty> responseObserver) {
        openQuestionService.release(request.getId(), request.getAnswerMessageId());

        reply(Empty.getDefaultInstance(), responseObserver);
    }

    private static <T> void reply(T response, StreamObserver<T> responseObserver) {
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}
