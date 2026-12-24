/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.openquestion.remote.web.rest.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = RemoteOpenQuestionServiceControllerIntTest.RemoteControllerTestConfiguration.class)
@ExtendWith(ObjectMapperSetupExtension.class)
@WebMvcTest(controllers = RemoteOpenQuestionServiceController.class, properties = "bytechef.edition=ee")
class RemoteOpenQuestionServiceControllerIntTest {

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

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OpenQuestionService openQuestionService;

    @Test
    void testCreatePassesTheOpenQuestionAndReturnsTheStoredOne() throws Exception {
        when(openQuestionService.create(any())).thenReturn(readStoredOpenQuestion());

        performPost(
            "/create",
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
                """)
                .andExpect(status().isOk())
                .andExpect(content().json(STORED_OPEN_QUESTION_JSON, JsonCompareMode.STRICT));

        ArgumentCaptor<OpenQuestion> openQuestionArgumentCaptor = ArgumentCaptor.forClass(OpenQuestion.class);

        verify(openQuestionService).create(openQuestionArgumentCaptor.capture());

        OpenQuestion openQuestion = openQuestionArgumentCaptor.getValue();

        assertThat(openQuestion.getId()).isNull();
        assertThat(openQuestion.getAnswerMessageId()).isNull();
        assertThat(openQuestion.isClosed()).isFalse();
        assertThat(openQuestion.getComponentName()).isEqualTo("slack");
        assertThat(openQuestion.getConnectionId()).isEqualTo(2);
        assertThat(openQuestion.getConversationId()).isEqualTo("a/b.c?d=1&e");
        assertThat(openQuestion.getCreatedDate()).isNull();
        assertThat(openQuestion.getExpiresAt()).isEqualTo(Instant.parse("2026-12-25T10:00:00.123456Z"));
        assertThat(openQuestion.getJobId()).isEqualTo(4);
        assertThat(openQuestion.getMessageId()).isEqualTo("1766570400.000100");
        assertThat(openQuestion.getPersonId()).isEqualTo("U1");
        assertThat(openQuestion.getResumeId()).isEqualTo("resume1");
        assertThat(openQuestion.getThreadId()).isNull();
    }

    @Test
    void testGetConversationOpenQuestionsPassesTheConversation() throws Exception {
        when(openQuestionService.getConversationOpenQuestions("slack", "a/b.c?d=1&e"))
            .thenReturn(List.of(readStoredOpenQuestion()));

        performPost(
            "/get-conversation-open-questions",
            "{\"componentName\":\"slack\",\"conversationId\":\"a/b.c?d=1&e\"}")
                .andExpect(status().isOk())
                .andExpect(content().json("[" + STORED_OPEN_QUESTION_JSON + "]", JsonCompareMode.STRICT));
    }

    @Test
    void testGetJobOpenQuestionsPassesTheJobId() throws Exception {
        when(openQuestionService.getJobOpenQuestions(4)).thenReturn(List.of(readStoredOpenQuestion()));

        mockMvc
            .perform(
                get("/remote/open-question-service/get-job-open-questions/4")
                    .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().json("[" + STORED_OPEN_QUESTION_JSON + "]", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @EnumSource(ClaimResult.class)
    void testClaimReturnsTheResultOfTheService(ClaimResult claimResult) throws Exception {
        when(openQuestionService.claim(7, "a/b.c")).thenReturn(claimResult);

        performPost("/claim", "{\"id\":7,\"answerMessageId\":\"a/b.c\"}")
            .andExpect(status().isOk())
            .andExpect(content().string("\"" + claimResult.name() + "\""));
    }

    @Test
    void testReleasePassesTheAnswerMessageId() throws Exception {
        performPost("/release", "{\"id\":7,\"answerMessageId\":\"a/b.c\"}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).release(7, "a/b.c");
    }

    @Test
    void testClosePassesTheAnswerMessageId() throws Exception {
        performPost("/close", "{\"id\":7,\"answerMessageId\":\"a/b.c\"}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).close(7, "a/b.c");
    }

    @Test
    void testCloseWithoutAnAnswerPassesNull() throws Exception {
        performPost("/close", "{\"id\":7,\"answerMessageId\":null}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).close(7, null);
    }

    @Test
    void testCloseKeepingAnswerMessagePassesTheId() throws Exception {
        performPost("/close-keeping-answer-message", "{\"id\":7}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).closeKeepingAnswerMessage(7);
    }

    @Test
    void testCloseJobOpenQuestionsPassesTheJobId() throws Exception {
        performPost("/close-job-open-questions", "{\"jobId\":4}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).closeJobOpenQuestions(4);
    }

    @Test
    void testDeleteExpiredBeforePassesTheInstant() throws Exception {
        performPost("/delete-expired-before", "{\"instant\":\"2026-12-24T10:00:00.123456Z\"}")
            .andExpect(status().isNoContent());

        verify(openQuestionService).deleteExpiredBefore(Instant.parse("2026-12-24T10:00:00.123456Z"));
    }

    private ResultActions performPost(String path, String body) throws Exception {
        return mockMvc.perform(
            post("/remote/open-question-service" + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static OpenQuestion readStoredOpenQuestion() {
        return JsonUtils.read(STORED_OPEN_QUESTION_JSON, OpenQuestion.class);
    }

    @Configuration
    @Import(RemoteOpenQuestionServiceController.class)
    static class RemoteControllerTestConfiguration {
    }
}
