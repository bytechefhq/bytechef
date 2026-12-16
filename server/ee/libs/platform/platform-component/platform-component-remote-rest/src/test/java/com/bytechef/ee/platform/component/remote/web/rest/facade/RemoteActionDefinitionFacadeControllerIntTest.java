/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.web.rest.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.constant.PlatformType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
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
@ContextConfiguration(
    classes = RemoteActionDefinitionFacadeControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(controllers = RemoteActionDefinitionFacadeController.class, properties = "bytechef.edition=ee")
class RemoteActionDefinitionFacadeControllerIntTest {

    private final List<AiUsageContext> aiUsageContexts = new ArrayList<>();

    @MockitoBean
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void beforeEach() {
        when(
            actionDefinitionFacade.executePerform(
                eq("openAi"), anyInt(), eq("ask"), isNull(), isNull(), isNull(), isNull(), isNull(), any(), any(),
                any(), eq(2L), isNull(), anyBoolean(), any(), any(), any()))
                    .thenAnswer(invocation -> {
                        aiUsageContexts.add(AiUsageContextHolder.fetchCurrent());

                        return "ok";
                    });
    }

    @Test
    void testExecutePerformOfADirectCallRunsInItsAiUsageContext() throws Exception {
        executePerform("""
            {
              "source": "OTHER",
              "tenantId": "public",
              "platformType": "EMBEDDED",
              "connectedUserId": 8,
              "jobPrincipalId": 4
            }
            """);

        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.OTHER)
            .connectedUserId(8L)
            .jobPrincipalId(4L)
            .platformType(PlatformType.EMBEDDED)
            .build();

        assertThat(aiUsageContexts).containsExactly(aiUsageContext);
        assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
    }

    @Test
    void testExecutePerformWithoutAnAiUsageContext() throws Exception {
        executePerform("null");

        assertThat(aiUsageContexts).hasSize(1);
        assertThat(aiUsageContexts.getFirst()).isNull();
    }

    private void executePerform(String aiUsageContextJson) throws Exception {
        String requestJson = """
            {
              "componentName": "openAi",
              "componentVersion": 1,
              "actionName": "ask",
              "type": null,
              "jobPrincipalId": null,
              "jobPrincipalWorkflowId": null,
              "jobId": null,
              "taskExecutionId": null,
              "workflowId": null,
              "inputParameters": {},
              "connectionIds": {},
              "extensions": {},
              "environmentId": 2,
              "aiUsageContext": AI_USAGE_CONTEXT
            }
            """.replace("AI_USAGE_CONTEXT", aiUsageContextJson);

        mockMvc
            .perform(
                post("/remote/action-definition-facade/execute-perform")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestJson))
            .andExpect(status().isOk());
    }

    @Configuration
    @Import(RemoteActionDefinitionFacadeController.class)
    static class RemoteControllerTestConfiguration {
    }
}
