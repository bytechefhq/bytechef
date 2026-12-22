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
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UpdateAiAgentElementToolCallbackTest {

    private static final String SLACK_TOOL_PARAMETERS =
        "{\"componentName\": \"slack\", \"componentVersion\": 1, \"actionName\": \"send\"}";

    private final AiAgentFacade aiAgentFacade = mock(AiAgentFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    @BeforeEach
    void beforeEach() {
        AiAgentElement element = new AiAgentElement(1L, AiAgentElement.KIND_CHAT_MEMORY);

        element.setId(3L);

        AiAgentElement modelElement = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        modelElement.setId(4L);

        when(aiAgentFacade.getAgentElement(3L)).thenReturn(element);
        when(aiAgentFacade.getAgentElement(4L)).thenReturn(modelElement);
    }

    @Test
    void testDescriptionExplainsTheToolPermissionsOfAnMcpServer() {
        UpdateAiAgentElementToolCallback toolCallback = new UpdateAiAgentElementToolCallback(mock(AiAgentFacade.class));

        String description = toolCallback.getToolDefinition()
            .description();

        assertThat(description.replaceAll("\\s+", " "))
            .contains("never requiresApproval", "\"toolFilterType\": \"permissions\"", "knownReadOnlyTools");
    }

    @Test
    void testCallUpdatesTheElement() {
        callback().call("{\"elementId\": 3, \"parameters\": {}}");

        verify(aiAgentFacade).updateAgentElement(3L, Map.of(), null);
    }

    @Test
    void testCallRejectsModelParametersWithoutAProvider() {
        JsonNode result = jsonMapper.readTree(
            callback().call("{\"elementId\": 4, \"parameters\": {\"model\": \"gpt-4\"}}"));

        assertThat(result.get("error")
            .asString()).contains("parameters.provider");

        verify(aiAgentFacade, never()).updateAgentElement(anyLong(), anyMap(), any());
    }

    @Test
    void testCallUpdatesOnlyTheConnectionOfAModel() {
        callback().call("{\"elementId\": 4, \"connectionId\": 9}");

        verify(aiAgentFacade).updateAgentElement(4L, null, 9L);
        verify(aiAgentFacade, never()).getAgentElement(anyLong());
    }

    @Test
    void testCallNamesTheToolInputsTheModelFills() {
        AiAgentElement toolElement = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        toolElement.setParameters(
            Map.of("parameters", Map.of("channel", "#general", "text", "=fromAi('text', 'STRING')")));

        when(aiAgentFacade.getAgentElement(5L)).thenReturn(toolElement);

        JsonNode result = jsonMapper.readTree(
            callback().call("{\"elementId\": 5, \"parameters\": " + SLACK_TOOL_PARAMETERS + "}"));

        assertThat(result.get("inputsTheModelFills")).isEqualTo(jsonMapper.readTree("[\"text\"]"));
    }

    @Test
    void testCallPointsAnUnknownToolToTheToolSearch() {
        when(aiAgentFacade.getAgentElement(5L)).thenReturn(new AiAgentElement(1L, AiAgentElement.KIND_TOOL));
        doThrow(
            new ConfigurationException("There is no component 'slack' version 1.", AiAgentErrorType.UNKNOWN_TOOL))
                .when(aiAgentFacade)
                .updateAgentElement(anyLong(), anyMap(), any());

        JsonNode result = jsonMapper.readTree(
            callback().call("{\"elementId\": 5, \"parameters\": " + SLACK_TOOL_PARAMETERS + "}"));

        assertThat(result.get("error")
            .asString()).isEqualTo(
                "There is no component 'slack' version 1. Find the tool with searchAiAgentTools and pass the " +
                    "componentName, componentVersion and actionName it returns.");
    }

    private UpdateAiAgentElementToolCallback callback() {
        return new UpdateAiAgentElementToolCallback(aiAgentFacade);
    }
}
