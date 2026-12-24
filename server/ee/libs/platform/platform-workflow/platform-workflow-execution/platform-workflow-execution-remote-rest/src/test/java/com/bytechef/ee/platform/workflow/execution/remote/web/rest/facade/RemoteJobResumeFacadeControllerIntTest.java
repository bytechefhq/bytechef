/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.execution.remote.web.rest.facade;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextField;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.QuestionTextFields;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = RemoteJobResumeFacadeControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(RemoteJobResumeFacadeController.class)
class RemoteJobResumeFacadeControllerIntTest {

    private static final Responder ADMIN = Responder.byteChef("admin@example.com", "admin@example.com");
    private static final String ADMIN_JSON =
        "{\"place\":\"BYTECHEF\",\"id\":\"admin@example.com\",\"displayName\":\"admin@example.com\"}";
    private static final Responder ANA = Responder.slack("U1", "@ana", Set.of(10L));
    private static final String ANA_JSON =
        "{\"place\":\"SLACK\",\"id\":\"U1\",\"displayName\":\"@ana\",\"connectionIds\":[10]}";

    @MockitoBean
    private JobResumeFacade jobResumeFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testCheckResponderPassesTheTokenAndTheResponder() throws Exception {
        when(jobResumeFacade.checkResponder("token", ANA)).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/check-responder")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"id\":\"token\",\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"NOT_ALLOWED\""));
    }

    @Test
    void testResumeJobPassesTheDecisionAndTheReviewer() throws Exception {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true), ADMIN))
            .thenReturn(JobResumeOutcome.GONE);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"data\":{\"approved\":true},\"responder\":" + ADMIN_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"GONE\""));
    }

    @Test
    void testResumeJobPassesTheDecisionAndTheResponder() throws Exception {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true), ANA))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"data\":{\"approved\":true}," +
                            "\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"NOT_ALLOWED\""));
    }

    @Test
    void testResumeJobWithChoicesPassesTheChoicesAndTheResponder() throws Exception {
        when(jobResumeFacade.resumeJobWithChoices("token", Map.of(0, List.of(1, 2)), ANA))
            .thenReturn(JobResumeOutcome.OK);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job-with-choices")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"choices\":{\"0\":[1,2]},\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"OK\""));
    }

    @Test
    void testResumeJobWithAnswersPassesTheChoicesTheTextsAndTheResponder() throws Exception {
        when(jobResumeFacade.resumeJobWithAnswers("token", Map.of(1, List.of(0)), Map.of(0, "Both"),
            ANA))
                .thenReturn(JobResumeOutcome.OK);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job-with-answers")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"choices\":{\"1\":[0]},\"texts\":{\"0\":\"Both\"}," +
                            "\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"OK\""));
    }

    @Test
    void testResumeJobWithReplyPassesTheReplyAndTheResponder() throws Exception {
        when(jobResumeFacade.resumeJobWithReply("token", "Both", ANA)).thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job-with-reply")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"id\":\"token\",\"reply\":\"Both\",\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"NOT_YET_SUSPENDED\""));
    }

    @Test
    void testFetchQuestionTextFieldsReturnsTheTextFields() throws Exception {
        when(jobResumeFacade.fetchQuestionTextFields("token", ANA))
            .thenReturn(
                new QuestionTextFields(JobResumeOutcome.OK, List.of(new QuestionTextField(0, "Which plan?"))));

        mockMvc
            .perform(
                post("/remote/job-resume-facade/fetch-question-text-fields")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"responder\":" + ANA_JSON + "}"))
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "{\"outcome\":\"OK\",\"textFields\":[{\"index\":0,\"label\":\"Which plan?\"}]}"));
    }

    @Configuration
    @Import(RemoteJobResumeFacadeController.class)
    static class RemoteControllerTestConfiguration {
    }
}
