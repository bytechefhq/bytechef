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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
class AiAgentToolCallbacksFactoryTest {

    private static final String CANNOT = "cannot";
    private static final String OPEN_BY_DESIGN = "open by design: ";

    private final AiAgentFacade aiAgentFacade = Mockito.mock(AiAgentFacade.class);
    private final AiAgentToolCallbacksFactory factory = new AiAgentToolCallbacksFactory(
        aiAgentFacade, Mockito.mock(ClusterElementDefinitionService.class), null, null);

    @Test
    void readListExcludesMutations() {
        List<String> names = toolNames(factory.readToolCallbacks());

        assertThat(names).containsExactlyInAnyOrder("listAiAgents", "getAiAgent", "searchAiAgentTools",
            "searchAiAgentReferences");
        assertThat(names).doesNotContain(
            "createAiAgent", "updateAiAgent", "addAiAgentChannel", "deleteAiAgentChannel", "addAiAgentElement",
            "updateAiAgentElement", "deleteAiAgentElement");
    }

    @Test
    void writeListIncludesReadsAndMutations() {
        List<String> names = toolNames(factory.writeToolCallbacks());

        assertThat(names).containsExactlyInAnyOrder(
            "listAiAgents", "getAiAgent", "searchAiAgentTools", "searchAiAgentReferences", "createAiAgent",
            "updateAiAgent", "addAiAgentChannel",
            "deleteAiAgentChannel", "addAiAgentElement", "updateAiAgentElement", "deleteAiAgentElement");
    }

    @Test
    void testTheElementToolsMayBeCalledMoreOftenThanOtherTools() {
        assertThat(toolNames(factory.writeToolCallbacks())).containsAll(ToolCallBudget.AI_AGENT_ELEMENT_TOOL_NAMES);
        assertThat(ToolCallBudget.AI_AGENT_ELEMENT_TOOL_NAMES).containsExactlyInAnyOrder(
            "addAiAgentElement", "updateAiAgentElement", "deleteAiAgentElement");
    }

    @Test
    void testNoWriteToolLoosensTheApprovalsOfAnAgentWithRespondents() {
        Map<String, String> loosening = Map.of(
            "createAiAgent", CANNOT,
            "updateAiAgent", "{\"id\": 1, \"title\": \"Support\", \"settings\": {\"respondents\": []}}",
            "addAiAgentChannel", CANNOT,
            "deleteAiAgentChannel", CANNOT,
            "addAiAgentElement", OPEN_BY_DESIGN + "the same tool without the mark, a sub-agent, a second MCP server",
            "updateAiAgentElement",
            "{\"elementId\": 3, \"parameters\": {\"componentName\": \"slack\", \"componentVersion\": 1, " +
                "\"actionName\": \"send\"}}",
            "deleteAiAgentElement", "{\"elementId\": 3}");

        List<String> writeToolNames = new ArrayList<>(toolNames(factory.writeToolCallbacks()));

        writeToolNames.removeAll(toolNames(factory.readToolCallbacks()));

        assertThat(loosening.keySet()).containsExactlyInAnyOrderElementsOf(writeToolNames);
        assertThat(loosening.entrySet())
            .filteredOn(entry -> entry.getValue()
                .startsWith(OPEN_BY_DESIGN))
            .extracting(Map.Entry::getKey)
            .containsExactly("addAiAgentElement");

        AiAgentElement element = new AiAgentElement(1L, AiAgentElement.KIND_TOOL);

        element.setParameters(
            Map.of("componentName", "slack", "componentVersion", 1, "actionName", "send", "requiresApproval", true));

        AiAgent agent = new AiAgent();

        agent.setSettings(Map.of("respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com"))));

        when(aiAgentFacade.getAgent(1L)).thenReturn(
            new AiAgentDTO(agent, 1L, List.of(), List.of(element), false, 0, null));
        when(aiAgentFacade.getAgentElement(3L)).thenReturn(element);

        for (ToolCallback toolCallback : factory.writeToolCallbacks()) {
            String toolInput = loosening.get(
                toolCallback.getToolDefinition()
                    .name());

            if (toolInput == null || !toolInput.startsWith("{")) {
                continue;
            }

            assertThat(toolCallback.call(toolInput)).contains("error")
                .contains("on the Agents page")
                .doesNotContain("ana@example.com");
        }

        verify(aiAgentFacade, never()).updateAgent(anyLong(), any(), any(), any());
        verify(aiAgentFacade, never()).updateAgentElement(anyLong(), any(), any());
        verify(aiAgentFacade, never()).updateAgentRespondents(anyLong(), any(), any());
        verify(aiAgentFacade, never()).updateAgentSettings(anyLong(), any());
        verify(aiAgentFacade, never()).deleteAgentElement(anyLong());
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .collect(Collectors.toList());
    }
}
