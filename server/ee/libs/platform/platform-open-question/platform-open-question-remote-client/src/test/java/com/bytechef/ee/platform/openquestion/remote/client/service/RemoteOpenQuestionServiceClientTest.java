/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteOpenQuestionServiceClientTest {

    private static final String OPEN_QUESTION_JSON = """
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
    private static final String OPEN_QUESTION_SERVICE_URL = "http://execution-app/remote/open-question-service";

    private MockRestServiceServer mockRestServiceServer;
    private RemoteOpenQuestionServiceClient remoteOpenQuestionServiceClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();

        remoteOpenQuestionServiceClient = new RemoteOpenQuestionServiceClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @AfterEach
    void afterEach() {
        mockRestServiceServer.verify();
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

        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/create"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    """
                        {
                          "id": null,
                          "answerMessageId": null,
                          "closed": false,
                          "componentName": "slack",
                          "connectionId": 2,
                          "conversationId": "a/b.c?d=1&e",
                          "createdDate": null,
                          "expiresAt": "2026-12-25T10:00:00.123456Z",
                          "jobId": 4,
                          "messageId": "1766570400.000100",
                          "personId": "U1",
                          "resumeId": "resume1",
                          "threadId": null
                        }
                        """,
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess(OPEN_QUESTION_JSON, MediaType.APPLICATION_JSON));

        assertStoredOpenQuestion(remoteOpenQuestionServiceClient.create(openQuestion));
    }

    @Test
    void testGetConversationOpenQuestionsSendsTheConversation() {
        mockRestServiceServer
            .expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/get-conversation-open-questions"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content().json(
                    "{\"componentName\":\"slack\",\"conversationId\":\"a/b.c?d=1&e\"}", JsonCompareMode.STRICT))
            .andRespond(withSuccess("[" + OPEN_QUESTION_JSON + "]", MediaType.APPLICATION_JSON));

        List<OpenQuestion> openQuestions = remoteOpenQuestionServiceClient.getConversationOpenQuestions(
            "slack", "a/b.c?d=1&e");

        assertThat(openQuestions).hasSize(1);
        assertStoredOpenQuestion(openQuestions.getFirst());
    }

    @Test
    void testGetJobOpenQuestionsSendsTheJobId() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/get-job-open-questions/4"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("[" + OPEN_QUESTION_JSON + "]", MediaType.APPLICATION_JSON));

        List<OpenQuestion> openQuestions = remoteOpenQuestionServiceClient.getJobOpenQuestions(4);

        assertThat(openQuestions).hasSize(1);
        assertStoredOpenQuestion(openQuestions.getFirst());
    }

    @ParameterizedTest
    @EnumSource(ClaimResult.class)
    void testClaimReturnsTheResultOfTheServer(ClaimResult claimResult) {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/claim"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":7,\"answerMessageId\":\"a/b.c\"}", JsonCompareMode.STRICT))
            .andRespond(withSuccess("\"" + claimResult.name() + "\"", MediaType.APPLICATION_JSON));

        assertThat(remoteOpenQuestionServiceClient.claim(7, "a/b.c")).isEqualTo(claimResult);
    }

    @Test
    void testReleaseSendsTheAnswerMessageId() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/release"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":7,\"answerMessageId\":\"a/b.c\"}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.release(7, "a/b.c");
    }

    @Test
    void testCloseSendsTheAnswerMessageId() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/close"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":7,\"answerMessageId\":\"a/b.c\"}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.close(7, "a/b.c");
    }

    @Test
    void testCloseWithoutAnAnswerSendsNull() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/close"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":7,\"answerMessageId\":null}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.close(7, null);
    }

    @Test
    void testCloseKeepingAnswerMessageSendsTheId() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/close-keeping-answer-message"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"id\":7}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.closeKeepingAnswerMessage(7);
    }

    @Test
    void testCloseJobOpenQuestionsSendsTheJobId() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/close-job-open-questions"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"jobId\":4}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.closeJobOpenQuestions(4);
    }

    @Test
    void testDeleteExpiredBeforeSendsTheInstant() {
        mockRestServiceServer.expect(requestTo(OPEN_QUESTION_SERVICE_URL + "/delete-expired-before"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"instant\":\"2026-12-24T10:00:00.123456Z\"}", JsonCompareMode.STRICT))
            .andRespond(withNoContent());

        remoteOpenQuestionServiceClient.deleteExpiredBefore(Instant.parse("2026-12-24T10:00:00.123456Z"));
    }

    private static void assertStoredOpenQuestion(OpenQuestion openQuestion) {
        assertThat(openQuestion.getId()).isEqualTo(7L);
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo("1766570400.000200");
        assertThat(openQuestion.isClosed()).isTrue();
        assertThat(openQuestion.getComponentName()).isEqualTo("slack");
        assertThat(openQuestion.getConnectionId()).isEqualTo(2);
        assertThat(openQuestion.getConversationId()).isEqualTo("a/b.c?d=1&e");
        assertThat(openQuestion.getCreatedDate()).isEqualTo(Instant.parse("2026-12-24T10:00:00.123456Z"));
        assertThat(openQuestion.getExpiresAt()).isEqualTo(Instant.parse("2026-12-25T10:00:00.123456Z"));
        assertThat(openQuestion.getJobId()).isEqualTo(4);
        assertThat(openQuestion.getMessageId()).isEqualTo("1766570400.000100");
        assertThat(openQuestion.getPersonId()).isEqualTo("U1");
        assertThat(openQuestion.getResumeId()).isEqualTo("resume1");
        assertThat(openQuestion.getThreadId()).isNull();
    }
}
