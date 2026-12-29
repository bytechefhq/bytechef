/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.grpc;

import com.bytechef.ee.platform.openquestion.remote.grpc.proto.OpenQuestionsResponse;
import com.bytechef.ee.platform.openquestion.remote.grpc.proto.RemoteOpenQuestion;
import com.bytechef.ee.remote.grpc.ProtoJsonMapper;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.google.protobuf.Timestamp;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenQuestionProtoMapper {

    private final ProtoJsonMapper protoJsonMapper;

    public OpenQuestionProtoMapper(ObjectMapper objectMapper) {
        this.protoJsonMapper = new ProtoJsonMapper(objectMapper);
    }

    public Instant toInstant(Timestamp timestamp) {
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }

    public OpenQuestion toOpenQuestion(RemoteOpenQuestion remoteOpenQuestion) {
        return protoJsonMapper.toObject(remoteOpenQuestion, OpenQuestion.class);
    }

    public List<OpenQuestion> toOpenQuestions(OpenQuestionsResponse openQuestionsResponse) {
        return openQuestionsResponse.getOpenQuestionsList()
            .stream()
            .map(this::toOpenQuestion)
            .toList();
    }

    public RemoteOpenQuestion toProto(OpenQuestion openQuestion) {
        return protoJsonMapper.toProto(openQuestion, RemoteOpenQuestion.newBuilder());
    }

    public OpenQuestionsResponse toResponse(List<OpenQuestion> openQuestions) {
        return OpenQuestionsResponse.newBuilder()
            .addAllOpenQuestions(
                openQuestions.stream()
                    .map(this::toProto)
                    .toList())
            .build();
    }

    public Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
            .setSeconds(instant.getEpochSecond())
            .setNanos(instant.getNano())
            .build();
    }
}
