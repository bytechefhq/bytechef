/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.agui.json.ObjectMapperFactory;
import com.agui.server.spring.AgUiParameters;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JacksonModule;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AiHubApiControllerIntTest.AiHubApiControllerTestConfiguration.class)
@WebMvcTest(
    controllers = AiHubApiController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee"
    })
class AiHubApiControllerIntTest {

    private static final String CHAT_PATH = "/internal/ai/chat/ai_hub";
    private static final String THREAD_ID = "thread-1";
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private AiHubChatFacade chatFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testTurnPassesTheRequestToTheFacade() throws Exception {
        when(chatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.BUILD), eq(THREAD_ID), eq(2L), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"BUILD\",\"workspaceId\":7,\"environmentId\":\"2\"}")
            .andExpect(status().isOk());

        verify(chatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.BUILD), eq(THREAD_ID), eq(2L), any());
    }

    @Test
    void testTurnDefaultsToAskWithoutAnEnvironment() throws Exception {
        when(chatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        postTurn("\"" + THREAD_ID + "\"", "{\"workspaceId\":7}")
            .andExpect(status().isOk());

        verify(chatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any());
    }

    @Test
    void testThreadIdFallsBackToTheState() throws Exception {
        when(chatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any(AgUiParameters.class)))
            .thenReturn(new SseEmitter());

        postTurn("null", "{\"workspaceId\":7,\"threadId\":\"" + THREAD_ID + "\"}")
            .andExpect(status().isOk());

        verify(chatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any());
    }

    @Test
    void testTurnWithoutAThreadIdIsABadRequest() throws Exception {
        postTurn("\" \"", "{\"workspaceId\":7}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(chatFacade);
    }

    @Test
    void testTurnWithoutAWorkspaceIsABadRequest() throws Exception {
        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"ASK\"}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(chatFacade);
    }

    @Test
    void testTurnWithAnUnknownModeIsABadRequest() throws Exception {
        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"DESTROY\",\"workspaceId\":7}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(chatFacade);
    }

    @Test
    void testSecondConcurrentTurnIsAConflict() throws Exception {
        stubStartTurnFailure(new ConflictException(AiHubChatFacade.TURN_IN_FLIGHT));

        postAskTurn()
            .andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.error").value("TURN_IN_FLIGHT"));
    }

    @Test
    void testUnknownAgentIsNotFound() throws Exception {
        stubStartTurnFailure(new NotFoundException("Unknown agentId"));

        postAskTurn()
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.error").value("Unknown agentId"));
    }

    @Test
    void testForbiddenChatIsForbidden() throws Exception {
        stubStartTurnFailure(new ForbiddenException("AiHubChat is not accessible to the current user"));

        postAskTurn()
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.error").value("AiHubChat is not accessible to the current user"));
    }

    @Test
    void testAttachPassesTheThreadToTheFacade() throws Exception {
        when(chatFacade.attachTurn(THREAD_ID)).thenReturn(new SseEmitter());

        mockMvc.perform(get(CHAT_PATH + "/{threadId}/attach", THREAD_ID).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        verify(chatFacade).attachTurn(THREAD_ID);
        verify(chatFacade, never()).startTurn(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testAttachWithoutARunIsNotFound() throws Exception {
        when(chatFacade.attachTurn(THREAD_ID)).thenThrow(new NotFoundException("No in-flight run for thread"));

        mockMvc.perform(get(CHAT_PATH + "/{threadId}/attach", THREAD_ID).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.error").value("No in-flight run for thread"));
    }

    private ResultActions postAskTurn() throws Exception {
        return postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"ASK\",\"workspaceId\":7}");
    }

    private ResultActions postTurn(String threadIdJson, String stateJson) throws Exception {
        return mockMvc.perform(
            post(CHAT_PATH)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"threadId\":" + threadIdJson + ",\"runId\":\"run-1\",\"messages\":[],\"state\":" + stateJson
                        + "}"));
    }

    private void stubStartTurnFailure(RuntimeException exception) {
        when(chatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any(AgUiParameters.class)))
            .thenThrow(exception);
    }

    @Configuration
    @Import(AiHubApiController.class)
    static class AiHubApiControllerTestConfiguration {

        @Bean
        JacksonModule agUiJacksonModule() {
            return ObjectMapperFactory.createModule();
        }
    }
}
