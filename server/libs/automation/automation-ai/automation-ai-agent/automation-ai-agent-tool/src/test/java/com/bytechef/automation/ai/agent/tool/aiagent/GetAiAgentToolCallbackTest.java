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
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class GetAiAgentToolCallbackTest {

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);

    @Test
    void testOutputSaysThatAListExistsWithoutItsPeople() {
        String output = call(
            Map.of(
                "maxToolCalls", 7, "respondents",
                List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana Example"))));

        Map<String, ?> result = JsonUtils.readMap(output);

        assertThat(result.get("whoCanAnswerRestricted")).isEqualTo(true);
        assertThat(result.get("settings")).isEqualTo(Map.of("maxToolCalls", 7));
        assertThat(output).doesNotContain("ana@example.com", "Ana Example", "respondents");
    }

    @Test
    void testOutputSaysThatNoListExists() {
        Map<String, ?> result = JsonUtils.readMap(call(Map.of()));

        assertThat(result.get("whoCanAnswerRestricted")).isEqualTo(false);
    }

    private String call(Map<String, Object> settings) {
        AiAgent agent = new AiAgent();

        agent.setId(1L);
        agent.setSettings(settings);

        when(aiAgentFacade.getAgent(1L)).thenReturn(
            new AiAgentDTO(agent, 1L, List.of(), List.of(), false, 0, null));

        GetAiAgentToolCallback toolCallback = new GetAiAgentToolCallback(aiAgentFacade);

        return toolCallback.call("{\"id\": 1}");
    }
}
