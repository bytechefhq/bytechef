/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.rest;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceDTO;
import com.bytechef.ee.ai.hub.dto.AiHubChatPresenceState;
import com.bytechef.ee.ai.hub.dto.AiHubChatStatusDTO;
import com.bytechef.ee.ai.hub.facade.AiHubChatStatusFacade;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        AiHubChatStatusApiController.class, GlobalResponseEntityExceptionHandler.class
    })
@WebMvcTest(
    controllers = AiHubChatStatusApiController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee"
    })
class AiHubChatStatusApiControllerIntTest {

    private static final String PRESENCE_PATH = "/internal/ai/chat/ai_hub/{threadId}/presence";
    private static final String STATUS_PATH = "/internal/ai/chat/ai_hub/status";

    @MockitoBean
    private AiHubChatStatusFacade aiHubChatStatusFacade;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testReturnsTheStatusOfEachVisibleChat() throws Exception {
        when(aiHubChatStatusFacade.getChatStatuses(List.of("thread-1", "thread-2", "thread-3"))).thenReturn(
            List.of(
                new AiHubChatStatusDTO("thread-1", 5, "run-1", 11L, "Bob Roe", true,
                    List.of(new AiHubChatPresenceDTO(12L, "Ana Doe", true))),
                new AiHubChatStatusDTO("thread-2", 0, null, null, null, false, List.of())));

        mockMvc.perform(get(STATUS_PATH).param("threadIds", "thread-1", "thread-2", "thread-3"))
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    """
                        [
                            {
                                "threadId": "thread-1", "eventVersion": 5, "activeRunId": "run-1",
                                "activeRunUserId": 11, "activeRunUserName": "Bob Roe", "pendingApproval": true,
                                "presence": [{"userId": 12, "displayName": "Ana Doe", "typing": true}]
                            },
                            {
                                "threadId": "thread-2", "eventVersion": 0, "activeRunId": null,
                                "activeRunUserId": null, "activeRunUserName": null, "pendingApproval": false, "presence": []
                            }
                        ]
                        """,
                    JsonCompareMode.STRICT));
    }

    @Test
    void testMoreThanFiftyThreadIdsAreABadRequest() throws Exception {
        String[] threadIds = Collections.nCopies(51, "thread")
            .toArray(String[]::new);

        mockMvc.perform(get(STATUS_PATH).param("threadIds", threadIds))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatStatusFacade);
    }

    @Test
    void testUpdatesThePresenceOfAVisibleChat() throws Exception {
        when(aiHubChatStatusFacade.updatePresence("thread-1", "tab-1", AiHubChatPresenceState.TYPING)).thenReturn(true);

        mockMvc.perform(
            post(PRESENCE_PATH, "thread-1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\": \"tab-1\", \"state\": \"TYPING\"}"))
            .andExpect(status().isNoContent());

        verify(aiHubChatStatusFacade).updatePresence("thread-1", "tab-1", AiHubChatPresenceState.TYPING);
    }

    @Test
    void testUpdatingThePresenceOfAHiddenChatIsNotFound() throws Exception {
        mockMvc.perform(
            post(PRESENCE_PATH, "thread-1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\": \"tab-1\", \"state\": \"VIEWING\"}"))
            .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"clientId\": \"tab-1\"}", "{\"state\": \"VIEWING\"}",
        "{\"clientId\": \" \", \"state\": \"VIEWING\"}", "{\"clientId\": \"tab-1\", \"state\": \"AWAY\"}"
    })
    void testAnIncompletePresenceIsABadRequest(String content) throws Exception {
        mockMvc.perform(
            post(PRESENCE_PATH, "thread-1").contentType(MediaType.APPLICATION_JSON)
                .content(content))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(aiHubChatStatusFacade);
    }
}
