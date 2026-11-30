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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.oauth2.service.OAuth2ClientMetadataDocumentService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
@ContextConfiguration(classes = ClientMetadataDocumentController.class)
@WebMvcTest(controllers = ClientMetadataDocumentController.class)
class ClientMetadataDocumentControllerIntTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OAuth2ClientMetadataDocumentService oAuth2ClientMetadataDocumentService;

    @Test
    void testGetClientMetadataDocumentServesTheDocumentAsCacheableJson() throws Exception {
        when(oAuth2ClientMetadataDocumentService.fetchDocument())
            .thenReturn(
                Optional.of(
                    Map.of(
                        "client_id", "https://bytechef.example.com/client-metadata.json",
                        "redirect_uris", List.of("https://bytechef.example.com/callback"))));

        mockMvc.perform(get("/client-metadata.json"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(header().string("Cache-Control", "max-age=3600, public"))
            .andExpect(jsonPath("$.client_id").value("https://bytechef.example.com/client-metadata.json"))
            .andExpect(jsonPath("$.redirect_uris[0]").value("https://bytechef.example.com/callback"));
    }

    @Test
    void testGetClientMetadataDocumentAnswersNotFoundWhenThereIsNoDocument() throws Exception {
        when(oAuth2ClientMetadataDocumentService.fetchDocument()).thenReturn(Optional.empty());

        mockMvc.perform(get("/client-metadata.json"))
            .andExpect(status().isNotFound());
    }
}
