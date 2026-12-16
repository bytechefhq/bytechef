/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.web.rest.service;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.platform.ai.usage.service.AiUsageService;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import java.time.Instant;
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
@ContextConfiguration(classes = RemoteAiUsageServiceControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(controllers = RemoteAiUsageServiceController.class, properties = "bytechef.edition=ee")
class RemoteAiUsageServiceControllerIntTest {

    private static final String EVENT_JSON = """
        {
          "context": {
            "source": "WORKFLOW",
            "tenantId": "public",
            "environmentId": 2,
            "platformType": "AUTOMATION",
            "jobId": 5,
            "workflowId": "workflow-1"
          },
          "provider": "openAi",
          "model": "gpt-5.1",
          "inputTokens": 1000,
          "outputTokens": 100,
          "durationMs": 150,
          "createdDate": "2026-12-16T10:00:00Z"
        }
        """;

    @MockitoBean
    private AiUsageService aiUsageService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSave() throws Exception {
        mockMvc
            .perform(
                post("/remote/ai-usage-service/save")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(EVENT_JSON))
            .andExpect(status().isNoContent());

        verify(aiUsageService).save(createEvent());
    }

    private static AiUsageEvent createEvent() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.WORKFLOW)
            .environmentId(2L)
            .jobId(5L)
            .platformType(PlatformType.AUTOMATION)
            .workflowId("workflow-1")
            .build();

        return new AiUsageEvent(
            aiUsageContext, "openAi", "gpt-5.1", null, 1_000L, 100L, null, null, 150,
            Instant.parse("2026-12-16T10:00:00Z"));
    }

    @Configuration
    @Import(RemoteAiUsageServiceController.class)
    static class RemoteControllerTestConfiguration {
    }
}
