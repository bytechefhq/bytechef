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
import java.util.Map;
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

    @MockitoBean
    private JobResumeFacade jobResumeFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testResumeJobPassesTheDecisionAndTheReviewer() throws Exception {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true), "admin@example.com"))
            .thenReturn(JobResumeOutcome.GONE);

        mockMvc
            .perform(
                post("/remote/job-resume-facade/resume-job")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"id\":\"token\",\"data\":{\"approved\":true},\"approvedBy\":\"admin@example.com\"}"))
            .andExpect(status().isOk())
            .andExpect(content().string("\"GONE\""));
    }

    @Configuration
    @Import(RemoteJobResumeFacadeController.class)
    static class RemoteControllerTestConfiguration {
    }
}
