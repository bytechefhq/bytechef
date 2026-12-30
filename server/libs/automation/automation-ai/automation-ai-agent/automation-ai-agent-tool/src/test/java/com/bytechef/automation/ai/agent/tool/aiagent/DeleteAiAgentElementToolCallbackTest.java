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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class DeleteAiAgentElementToolCallbackTest {

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testCallRefusesToLoosenTheApprovalsOfAnAgentWithRespondents() {
        when(aiAgentFacade.getAgent(1L)).thenReturn(
            createAgentDTO(Map.of("respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")))));
        when(aiAgentFacade.getAgentElement(3L)).thenReturn(
            new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE));

        assertThat(callback().call("{\"elementId\": 3}"))
            .contains("a person has to make this change on the Agents page")
            .doesNotContain("ana@example.com");

        verify(aiAgentFacade, never()).deleteAgentElement(anyLong());
    }

    @Test
    void testCallDeletesTheElement() {
        when(aiAgentFacade.getAgent(1L)).thenReturn(createAgentDTO(Map.of()));
        when(aiAgentFacade.getAgentElement(3L)).thenReturn(
            new AiAgentElement(1L, AiAgentElement.KIND_APPROVAL_GATE));

        JsonNode result = jsonMapper.readTree(callback().call("{\"elementId\": 3}"));

        assertThat(result.get("deleted")
            .asBoolean()).isTrue();

        verify(aiAgentFacade).deleteAgentElement(3L);
    }

    @Test
    void testCallRequiresTheElementId() {
        assertThat(callback().call("{}")).contains("elementId is required");
    }

    private static AiAgentDTO createAgentDTO(Map<String, Object> settings) {
        AiAgent agent = new AiAgent();

        agent.setSettings(settings);

        return new AiAgentDTO(agent, 1L, List.of(), List.of(), false, 0, null);
    }

    private DeleteAiAgentElementToolCallback callback() {
        return new DeleteAiAgentElementToolCallback(aiAgentFacade);
    }
}
