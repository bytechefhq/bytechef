/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.openquestion.remote.grpc.OpenQuestionProtoMapper;
import com.bytechef.ee.platform.openquestion.remote.grpc.OpenQuestionRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import io.grpc.StatusRuntimeException;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteOpenQuestionServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final String STORED_OPEN_QUESTION_JSON = """
        {
          "id": 7,
          "answerMessageId": "1766570400.000200",
          "closed": true,
          "componentName": "slack",
          "connectionId": 2,
          "conversationId": "a/b.c?d=1&e",
          "createdDate": "2026-12-24T10:00:00.123456Z",
          "expiresAt": "2026-12-25T10:00:00.123456Z",
          "jobId": 4,
          "messageId": "1766570400.000100",
          "personId": "U1",
          "resumeId": "resume1",
          "threadId": null
        }
        """;

    private final OpenQuestionService openQuestionService = mock(OpenQuestionService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteOpenQuestionServiceClient remoteOpenQuestionServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new OpenQuestionRemoteServiceGrpcServer(new OpenQuestionProtoMapper(OBJECT_MAPPER), openQuestionService),
            List.of(), List.of());

        remoteOpenQuestionServiceClient = new RemoteOpenQuestionServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testCreateSendsTheOpenQuestionAndReturnsTheStoredOne() {
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("slack");
        openQuestion.setConnectionId(2);
        openQuestion.setConversationId("a/b.c?d=1&e");
        openQuestion.setExpiresAt(Instant.parse("2026-12-25T10:00:00.123456Z"));
        openQuestion.setJobId(4);
        openQuestion.setMessageId("1766570400.000100");
        openQuestion.setPersonId("U1");
        openQuestion.setResumeId("resume1");

        when(openQuestionService.create(any())).thenReturn(getStoredOpenQuestion());

        assertStoredOpenQuestion(remoteOpenQuestionServiceClient.create(openQuestion));

        ArgumentCaptor<OpenQuestion> openQuestionArgumentCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService).create(openQuestionArgumentCaptor.capture());

        assertThat(openQuestionArgumentCaptor.getValue()).usingRecursiveComparison()
            .isEqualTo(openQuestion);
    }

    @Test
    void testGetConversationOpenQuestionsSendsTheConversation() {
        when(openQuestionService.getConversationOpenQuestions("slack", "a/b.c?d=1&e"))
            .thenReturn(List.of(getStoredOpenQuestion()));

        List<OpenQuestion> openQuestions = remoteOpenQuestionServiceClient.getConversationOpenQuestions(
            "slack", "a/b.c?d=1&e");

        assertThat(openQuestions).hasSize(1);
        assertStoredOpenQuestion(openQuestions.getFirst());
    }

    @Test
    void testGetJobOpenQuestionsSendsTheJobId() {
        when(openQuestionService.getJobOpenQuestions(4)).thenReturn(List.of(getStoredOpenQuestion()));

        List<OpenQuestion> openQuestions = remoteOpenQuestionServiceClient.getJobOpenQuestions(4);

        assertThat(openQuestions).hasSize(1);
        assertStoredOpenQuestion(openQuestions.getFirst());
    }

    @Test
    void testAFailedLookupThrows() {
        when(openQuestionService.getConversationOpenQuestions("slack", "C1"))
            .thenThrow(new IllegalStateException("failed"));

        assertThatThrownBy(() -> remoteOpenQuestionServiceClient.getConversationOpenQuestions("slack", "C1"))
            .isInstanceOf(StatusRuntimeException.class);
    }

    @ParameterizedTest
    @EnumSource(ClaimResult.class)
    void testClaimReturnsTheResultOfTheServer(ClaimResult claimResult) {
        when(openQuestionService.claim(7, "a/b.c")).thenReturn(claimResult);

        assertThat(remoteOpenQuestionServiceClient.claim(7, "a/b.c")).isEqualTo(claimResult);
    }

    @Test
    void testReleaseSendsTheAnswerMessageId() {
        remoteOpenQuestionServiceClient.release(7, "a/b.c");

        verify(openQuestionService).release(7, "a/b.c");
    }

    @Test
    void testCloseSendsTheAnswerMessageId() {
        remoteOpenQuestionServiceClient.close(7, "a/b.c");

        verify(openQuestionService).close(7, "a/b.c");
    }

    @Test
    void testCloseWithoutAnAnswerSendsNull() {
        remoteOpenQuestionServiceClient.close(7, null);

        verify(openQuestionService).close(7, null);
    }

    @Test
    void testCloseKeepingAnswerMessageSendsTheId() {
        remoteOpenQuestionServiceClient.closeKeepingAnswerMessage(7);

        verify(openQuestionService).closeKeepingAnswerMessage(7);
    }

    @Test
    void testCloseJobOpenQuestionsSendsTheJobId() {
        remoteOpenQuestionServiceClient.closeJobOpenQuestions(4);

        verify(openQuestionService).closeJobOpenQuestions(4);
    }

    @Test
    void testConfirmSentSendsTheMessage() {
        remoteOpenQuestionServiceClient.confirmSent(7, "1766570400.000100");

        verify(openQuestionService).confirmSent(7, "1766570400.000100");
    }

    @Test
    void testAQuestionThatIsBeingSentHasNoMessageId() {
        OpenQuestion openQuestion = getStoredOpenQuestion();

        openQuestion.setMessageId(null);

        when(openQuestionService.create(any())).thenReturn(openQuestion);
        when(openQuestionService.getConversationOpenQuestions("slack", "C1")).thenReturn(List.of(openQuestion));

        OpenQuestion createdOpenQuestion = remoteOpenQuestionServiceClient.create(openQuestion);
        List<OpenQuestion> openQuestions = remoteOpenQuestionServiceClient.getConversationOpenQuestions("slack", "C1");

        ArgumentCaptor<OpenQuestion> openQuestionArgumentCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService).create(openQuestionArgumentCaptor.capture());

        assertThat(openQuestionArgumentCaptor.getValue()
            .getMessageId()).isNull();
        assertThat(createdOpenQuestion.getMessageId()).isNull();
        assertThat(openQuestions).extracting(OpenQuestion::getMessageId)
            .containsExactly((String) null);
    }

    @Test
    void testDeleteSendsTheId() {
        remoteOpenQuestionServiceClient.delete(7);

        verify(openQuestionService).delete(7);
    }

    @Test
    void testDeleteExpiredBeforeSendsTheInstant() {
        Instant instant = Instant.parse("2026-12-24T10:00:00.123456Z");

        remoteOpenQuestionServiceClient.deleteExpiredBefore(instant);

        verify(openQuestionService).deleteExpiredBefore(instant);
    }

    private static void assertStoredOpenQuestion(OpenQuestion openQuestion) {
        assertThat(openQuestion).usingRecursiveComparison()
            .isEqualTo(getStoredOpenQuestion());
        assertThat(openQuestion.getId()).isEqualTo(7L);
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo("1766570400.000200");
        assertThat(openQuestion.isClosed()).isTrue();
        assertThat(openQuestion.getCreatedDate()).isEqualTo(Instant.parse("2026-12-24T10:00:00.123456Z"));
        assertThat(openQuestion.getThreadId()).isNull();
    }

    private static OpenQuestion getStoredOpenQuestion() {
        return OBJECT_MAPPER.readValue(STORED_OPEN_QUESTION_JSON, OpenQuestion.class);
    }
}
