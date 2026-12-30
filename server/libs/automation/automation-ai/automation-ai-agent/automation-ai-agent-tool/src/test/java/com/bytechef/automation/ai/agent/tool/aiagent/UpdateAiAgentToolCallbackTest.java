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

package com.bytechef.automation.ai.agent.tool.aiagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class UpdateAiAgentToolCallbackTest {

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testCallUpdatesOnlyTheSettingsWhenOnlySettingsAreGiven() {
        JsonNode result = jsonMapper.readTree(
            callback().call("{\"id\": 1, \"settings\": {\"streamResponse\": false}}"));

        assertThat(result.get("updated")
            .asBoolean()).isTrue();

        verify(aiAgentFacade).updateAgentSettings(1L, Map.of("streamResponse", false));
        verify(aiAgentFacade, never()).updateAgent(anyLong(), any(), any(), any());
    }

    @Test
    void testCallUpdatesTheAgentFieldsAndTheSettings() {
        callback().call("{\"id\": 1, \"title\": \"Support\", \"settings\": {\"streamResponse\": true}}");

        verify(aiAgentFacade).updateAgent(1L, "Support", null, null);
        verify(aiAgentFacade).updateAgentSettings(1L, Map.of("streamResponse", true));
    }

    @Test
    void testCallLeavesTheSettingsAloneWhenNoneAreGiven() {
        callback().call("{\"id\": 1, \"instructions\": \"Be brief\"}");

        verify(aiAgentFacade).updateAgent(1L, null, null, "Be brief");
        verify(aiAgentFacade, never()).updateAgentSettings(anyLong(), any());
    }

    @Test
    void testRespondentsInTheSettingsAreRefusedBeforeAnythingIsSaved() {
        JsonNode result = jsonMapper.readTree(
            callback().call("{\"id\": 1, \"title\": \"Support\", \"settings\": {\"respondents\": null}}"));

        assertThat(result.get("error")
            .asString()).isEqualTo("Who can answer is set by a person on the Agents page.");

        verifyNoInteractions(aiAgentFacade);
    }

    @Test
    void testCallRequiresSomethingToUpdate() {
        assertThat(callback().call("{\"id\": 1}")).contains("Supply title, description, instructions or settings");
    }

    private UpdateAiAgentToolCallback callback() {
        return new UpdateAiAgentToolCallback(aiAgentFacade);
    }
}
