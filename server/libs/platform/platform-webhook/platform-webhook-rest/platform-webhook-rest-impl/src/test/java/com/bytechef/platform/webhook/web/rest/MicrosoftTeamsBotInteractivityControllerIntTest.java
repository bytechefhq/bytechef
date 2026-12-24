/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler.Result;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = MicrosoftTeamsBotInteractivityController.class)
@WebMvcTest(
    controllers = MicrosoftTeamsBotInteractivityController.class, properties = "bytechef.coordinator.enabled=true")
class MicrosoftTeamsBotInteractivityControllerIntTest {

    private static final String BODY = "{\"name\":\"Žana\"}";
    private static final String PATH = "/microsoft-teams/interactivity";

    @MockitoBean
    private MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testHandledResultIsAnsweredAsGiven() throws Exception {
        when(microsoftTeamsBotInteractivityHandler.handle(BODY, "Bearer a.b.c"))
            .thenReturn(new Result(200, Map.of("statusCode", 200, "type", "t", "value", "v"), true));

        mockMvc.perform(
            post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .header("Authorization", "Bearer a.b.c"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("{\"statusCode\":200,\"type\":\"t\",\"value\":\"v\"}"));
    }

    @Test
    void testRefusedRequestKeepsItsStatus() throws Exception {
        when(microsoftTeamsBotInteractivityHandler.handle(any(), isNull())).thenReturn(new Result(401, null, true));

        mockMvc.perform(
            post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
            .andExpect(status().isUnauthorized())
            .andExpect(content().string(""));
    }

    @Test
    void testOtherActivityIsAcceptedWithoutABody() throws Exception {
        when(microsoftTeamsBotInteractivityHandler.handle(BODY, "Bearer a.b.c"))
            .thenReturn(new Result(200, null, false));

        mockMvc.perform(
            post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .header("Authorization", "Bearer a.b.c"))
            .andExpect(status().isOk())
            .andExpect(content().string(""));
    }

    @Test
    void testSeveralAuthorizationHeadersAreNotUsed() throws Exception {
        when(microsoftTeamsBotInteractivityHandler.handle(any(), isNull())).thenReturn(new Result(401, null, true));

        mockMvc.perform(
            post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .header("Authorization", "Bearer a.b.c", "Bearer d.e.f"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void testTooLongBodyIsRefused() throws Exception {
        mockMvc.perform(
            post(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(new byte[MicrosoftTeamsBotInteractivityHandler.MAX_BODY_LENGTH + 1])
                .header("Authorization", "Bearer a.b.c"))
            .andExpect(status().isContentTooLarge());

        verifyNoInteractions(microsoftTeamsBotInteractivityHandler);
    }
}
