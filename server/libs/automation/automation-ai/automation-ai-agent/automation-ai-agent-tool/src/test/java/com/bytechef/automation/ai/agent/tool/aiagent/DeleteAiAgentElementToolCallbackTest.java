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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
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
    void testCallDeletesTheElement() {
        JsonNode result = jsonMapper.readTree(callback().call("{\"elementId\": 3}"));

        assertThat(result.get("deleted")
            .asBoolean()).isTrue();

        verify(aiAgentFacade).deleteAgentElement(3L);
    }

    @Test
    void testCallRequiresTheElementId() {
        assertThat(callback().call("{}")).contains("elementId is required");
    }

    private DeleteAiAgentElementToolCallback callback() {
        return new DeleteAiAgentElementToolCallback(aiAgentFacade);
    }
}
