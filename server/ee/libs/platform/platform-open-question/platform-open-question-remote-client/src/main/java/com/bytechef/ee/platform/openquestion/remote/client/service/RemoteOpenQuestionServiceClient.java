/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.service;

import com.bytechef.ee.platform.openquestion.remote.grpc.OpenQuestionProtoMapper;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.ClaimResponse;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.ConversationOpenQuestionsRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.DeleteExpiredBeforeRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionAnswerRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionIdRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionJobRequest;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionRemoteServiceGrpc;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionRemoteServiceGrpc.OpenQuestionRemoteServiceBlockingStub;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionSentRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteOpenQuestionServiceClient implements OpenQuestionService {

    private static final String EXECUTION_APP = "execution-app";

    private final GrpcChannels grpcChannels;
    private final OpenQuestionProtoMapper openQuestionProtoMapper;

    public RemoteOpenQuestionServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.openQuestionProtoMapper = new OpenQuestionProtoMapper(objectMapper);
    }

    @Override
    public OpenQuestion create(OpenQuestion openQuestion) {
        return openQuestionProtoMapper.toOpenQuestion(
            getStub().create(openQuestionProtoMapper.toProto(openQuestion)));
    }

    @Override
    public List<OpenQuestion> getConversationOpenQuestions(String componentName, String conversationId) {
        return openQuestionProtoMapper.toOpenQuestions(
            getStub().getConversationOpenQuestions(
                ConversationOpenQuestionsRequest.newBuilder()
                    .setComponentName(componentName)
                    .setConversationId(conversationId)
                    .build()));
    }

    @Override
    public List<OpenQuestion> getJobOpenQuestions(long jobId) {
        return openQuestionProtoMapper.toOpenQuestions(getStub().getJobOpenQuestions(toJobRequest(jobId)));
    }

    @Override
    public ClaimResult claim(long id, String answerMessageId) {
        ClaimResponse claimResponse = getStub().claim(toAnswerRequest(id, answerMessageId));

        return ClaimResult.valueOf(claimResponse.getClaimResult());
    }

    @Override
    public void release(long id, String answerMessageId) {
        getStub().release(toAnswerRequest(id, answerMessageId));
    }

    @Override
    public void close(long id, @Nullable String answerMessageId) {
        getStub().close(toAnswerRequest(id, answerMessageId));
    }

    @Override
    public void closeKeepingAnswerMessage(long id) {
        getStub().closeKeepingAnswerMessage(
            OpenQuestionIdRequest.newBuilder()
                .setId(id)
                .build());
    }

    @Override
    public void closeJobOpenQuestions(long jobId) {
        getStub().closeJobOpenQuestions(toJobRequest(jobId));
    }

    @Override
    public void confirmSent(long id, String messageId) {
        getStub().confirmSent(
            OpenQuestionSentRequest.newBuilder()
                .setId(id)
                .setMessageId(messageId)
                .build());
    }

    @Override
    public void delete(long id) {
        getStub().delete(
            OpenQuestionIdRequest.newBuilder()
                .setId(id)
                .build());
    }

    @Override
    public void deleteExpiredBefore(Instant instant) {
        getStub().deleteExpiredBefore(
            DeleteExpiredBeforeRequest.newBuilder()
                .setInstant(openQuestionProtoMapper.toTimestamp(instant))
                .build());
    }

    private OpenQuestionRemoteServiceBlockingStub getStub() {
        return OpenQuestionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(EXECUTION_APP));
    }

    private static OpenQuestionAnswerRequest toAnswerRequest(long id, @Nullable String answerMessageId) {
        OpenQuestionAnswerRequest.Builder builder = OpenQuestionAnswerRequest.newBuilder()
            .setId(id);

        if (answerMessageId != null) {
            builder.setAnswerMessageId(answerMessageId);
        }

        return builder.build();
    }

    private static OpenQuestionJobRequest toJobRequest(long jobId) {
        return OpenQuestionJobRequest.newBuilder()
            .setJobId(jobId)
            .build();
    }
}
