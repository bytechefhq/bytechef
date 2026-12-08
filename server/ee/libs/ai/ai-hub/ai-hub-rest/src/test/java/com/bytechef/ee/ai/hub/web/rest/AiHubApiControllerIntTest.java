/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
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
import com.bytechef.ee.ai.hub.exception.AiHubChatErrorType;
import com.bytechef.ee.ai.hub.facade.AiHubChatFacade;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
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
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubApiControllerIntTest {

    private static final String CHAT_PATH = "/internal/ai/chat/ai_hub";
    private static final String THREAD_ID = "thread-1";
    private static final long WORKSPACE_ID = 7L;

    @MockitoBean
    private AiHubChatFacade aiHubChatFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testTurnPassesTheRequestToTheFacade() throws Exception {
        when(aiHubChatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.BUILD), eq(THREAD_ID), eq(2L),
            any(AgUiParameters.class)))
                .thenReturn(new SseEmitter());

        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"BUILD\",\"workspaceId\":7,\"environmentId\":\"2\"}")
            .andExpect(status().isOk());

        verify(aiHubChatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.BUILD), eq(THREAD_ID), eq(2L), any());
    }

    @Test
    void testTurnDefaultsToAskWithoutAnEnvironment() throws Exception {
        when(aiHubChatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(),
            any(AgUiParameters.class)))
                .thenReturn(new SseEmitter());

        postTurn("\"" + THREAD_ID + "\"", "{\"workspaceId\":7}")
            .andExpect(status().isOk());

        verify(aiHubChatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any());
    }

    @Test
    void testThreadIdFallsBackToTheState() throws Exception {
        when(aiHubChatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(),
            any(AgUiParameters.class)))
                .thenReturn(new SseEmitter());

        postTurn("null", "{\"workspaceId\":7,\"threadId\":\"" + THREAD_ID + "\"}")
            .andExpect(status().isOk());

        verify(aiHubChatFacade).startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(), any());
    }

    @Test
    void testTurnWithoutAThreadIdIsABadRequest() throws Exception {
        postTurn("\" \"", "{\"workspaceId\":7}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatFacade);
    }

    @Test
    void testTurnWithoutAWorkspaceIsABadRequest() throws Exception {
        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"ASK\"}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatFacade);
    }

    @Test
    void testTurnWithAMalformedWorkspaceIsABadRequest() throws Exception {
        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"ASK\",\"workspaceId\":\"seven\"}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatFacade);
    }

    @Test
    void testTurnWithAnUnknownModeIsABadRequest() throws Exception {
        postTurn("\"" + THREAD_ID + "\"", "{\"mode\":\"DESTROY\",\"workspaceId\":7}")
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatFacade);
    }

    @Test
    void testSecondConcurrentTurnIsAConflict() throws Exception {
        stubStartTurnFailure(new ConflictException(AiHubChatFacade.TURN_IN_FLIGHT, AiHubChatErrorType.TURN_IN_FLIGHT));

        postAskTurn()
            .andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value(AiHubChatFacade.TURN_IN_FLIGHT))
            .andExpect(jsonPath("$.entityClass").value("AiHubChat"))
            .andExpect(jsonPath("$.errorKey").value(103));
    }

    @Test
    void testUnknownAgentIsNotFound() throws Exception {
        stubStartTurnFailure(new NotFoundException("Unknown agentId", AiHubChatErrorType.CHAT_NOT_FOUND));

        postAskTurn()
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("Unknown agentId"));
    }

    @Test
    void testAccessDeniedIsForbiddenWithAMaskedDetail() throws Exception {
        stubStartTurnFailure(new AccessDeniedException("Access Denied"));

        postAskTurn()
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("Access denied"))
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
    }

    @Test
    void testAttachWithoutARunIdIsABadRequest() throws Exception {
        mockMvc.perform(get(CHAT_PATH + "/{threadId}/attach", THREAD_ID).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isBadRequest());

        mockMvc.perform(
            get(CHAT_PATH + "/{threadId}/attach", THREAD_ID)
                .param("runId", " ")
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isBadRequest());

        verify(aiHubChatFacade, never()).attachTurn(anyString(), anyString());
    }

    @Test
    void testAttachPassesTheRunToTheFacade() throws Exception {
        when(aiHubChatFacade.attachTurn(THREAD_ID, "run-1")).thenReturn(new SseEmitter());

        mockMvc.perform(
            get(CHAT_PATH + "/{threadId}/attach", THREAD_ID)
                .param("runId", "run-1")
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isOk());

        verify(aiHubChatFacade).attachTurn(THREAD_ID, "run-1");
        verify(aiHubChatFacade, never()).startTurn(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testAttachToAnUnknownRunIsNotFound() throws Exception {
        when(aiHubChatFacade.attachTurn(THREAD_ID, "run-1"))
            .thenThrow(new NotFoundException("No in-flight run for thread", AiHubChatErrorType.NO_IN_FLIGHT_RUN));

        mockMvc.perform(
            get(CHAT_PATH + "/{threadId}/attach", THREAD_ID)
                .param("runId", "run-1")
                .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("No in-flight run for thread"));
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
        when(aiHubChatFacade.startTurn(eq(WORKSPACE_ID), eq(Mode.ASK), eq(THREAD_ID), isNull(),
            any(AgUiParameters.class)))
                .thenThrow(exception);
    }

    @Configuration
    @Import({
        AiHubApiController.class, GlobalResponseEntityExceptionHandler.class
    })
    static class AiHubApiControllerTestConfiguration {

        @Bean
        JacksonModule agUiJacksonModule() {
            return ObjectMapperFactory.createModule();
        }
    }
}
