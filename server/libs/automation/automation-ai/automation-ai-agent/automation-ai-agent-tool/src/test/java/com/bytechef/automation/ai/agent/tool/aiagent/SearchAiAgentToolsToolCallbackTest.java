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

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class SearchAiAgentToolsToolCallbackTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final SearchAiAgentToolsToolCallback searchAiAgentToolsToolCallback =
        new SearchAiAgentToolsToolCallback(clusterElementDefinitionService);

    @BeforeEach
    void beforeEach() {
        List<ClusterElementDefinition> toolDefinitions = List.of(
            toolDefinition("dateHelper", "getCurrentDate", "Get Current Date", "Returns the current date."),
            toolDefinition("mathHelper", "addition", "Addition", "Adds two numbers."),
            toolDefinition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."),
            toolDefinition("aiAgentUtils", "skillsTool", "Skills", "Loads the agent's skills."));

        when(clusterElementDefinitionService.getRootClusterElementDefinitions("aiAgent", 1, "tools"))
            .thenReturn(toolDefinitions);
    }

    @Test
    void testCallReturnsTheToolsMatchingTheQueryWithTheirElementParameters() {
        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{\"query\": \"current date\"}"));

        assertThat(result.isArray()).isTrue();
        assertThat(result.get(0)
            .get("componentName")
            .asString()).isEqualTo("dateHelper");
        assertThat(result.get(0)
            .get("componentVersion")
            .asInt()).isEqualTo(1);
        assertThat(result.get(0)
            .get("actionName")
            .asString()).isEqualTo("getCurrentDate");
    }

    @Test
    void testCallReturnsTheRequiredInputsToDecide() {
        ClusterElementDefinition slackToolDefinition = toolDefinition(
            "slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel.");

        List<Property> properties = List.of(
            Property.toProperty(
                string("channel").description("The channel to post to")
                    .options(option("General", "#general"), option("Random", "#random"))
                    .required(true)),
            Property.toProperty(
                string("text").label("Message")
                    .required(true)),
            Property.toProperty(string("threadTs")));

        doReturn(properties).when(slackToolDefinition)
            .getProperties();
        when(clusterElementDefinitionService.getRootClusterElementDefinitions("aiAgent", 1, "tools"))
            .thenReturn(List.of(slackToolDefinition));

        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{\"query\": \"slack\"}"));

        assertThat(result.get(0)
            .get("requiredInputs")).isEqualTo(
                jsonMapper.readTree(
                    """
                        [
                            {"name": "channel", "type": "STRING", "description": "The channel to post to",
                             "options": ["#general", "#random"], "modelCanFill": true},
                            {"name": "text", "type": "STRING", "description": "Message", "modelCanFill": true}
                        ]"""));
    }

    @Test
    void testCallMarksTheInputsThatTakeOnlyAFixedValue() {
        ClusterElementDefinition agentToolDefinition = toolDefinition(
            "a2a", "agentTool", "A2A Agent Tool", "Delegates a task.");

        doReturn(List.of(Property.toProperty(string("agentUrl").required(true)))).when(agentToolDefinition)
            .getProperties();
        when(agentToolDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getRootClusterElementDefinitions("aiAgent", 1, "tools"))
            .thenReturn(List.of(agentToolDefinition));

        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{\"query\": \"a2a\"}"));

        assertThat(result.get(0)
            .get("requiredInputs")
            .get(0)
            .get("modelCanFill")
            .asBoolean()).isFalse();
    }

    @Test
    void testCallMatchesTheComponentName() {
        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{\"query\": \"slack\"}"));

        assertThat(componentNames(result)).containsExactly("slack");
    }

    @Test
    void testCallListsEveryToolExceptTheSkillsToolWithoutAQuery() {
        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{}"));

        assertThat(componentNames(result)).containsExactlyInAnyOrder("dateHelper", "mathHelper", "slack");
    }

    @Test
    void testCallReturnsOnlyTheLatestVersionOfAComponent() {
        ClusterElementDefinition latestToolDefinition = toolDefinition(
            "googleSheets", "getRows", "Get Rows", "Get all rows from a Google Sheet.");

        when(latestToolDefinition.getComponentVersion()).thenReturn(2);

        mockToolDefinitions(
            toolDefinition("googleSheets", "getRows", "Get Rows", "Get all rows from a Google Sheet."),
            latestToolDefinition,
            toolDefinition("slack", "sendChannelMessage", "Send Channel Message", "Posts a message to a channel."));

        JsonNode result = jsonMapper.readTree(searchAiAgentToolsToolCallback.call("{\"query\": \"google sheets\"}"));

        assertThat(result.size()).isEqualTo(1);
        assertThat(result.at("/0/componentVersion")
            .asInt()).isEqualTo(2);

        assertThat(search("")).containsExactly("googleSheets.getRows", "slack.sendChannelMessage");
    }

    private void mockToolDefinitions(ClusterElementDefinition... toolDefinitions) {
        when(clusterElementDefinitionService.getRootClusterElementDefinitions("aiAgent", 1, "tools"))
            .thenReturn(List.of(toolDefinitions));
    }

    private List<String> search(String query) {
        JsonNode result = jsonMapper.readTree(
            searchAiAgentToolsToolCallback.call(jsonMapper.writeValueAsString(Map.of("query", query))));

        List<String> toolNames = new ArrayList<>();

        for (JsonNode entry : result) {
            JsonNode componentName = entry.get("componentName");
            JsonNode actionName = entry.get("actionName");

            toolNames.add(componentName.asString() + "." + actionName.asString());
        }

        return toolNames;
    }

    private static List<String> componentNames(JsonNode result) {
        List<String> componentNames = new ArrayList<>();

        for (JsonNode entry : result) {
            componentNames.add(entry.get("componentName")
                .asString());
        }

        return componentNames;
    }

    private static ClusterElementDefinition toolDefinition(
        String componentName, String name, String title, String description) {

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn(componentName);
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn(name);
        when(clusterElementDefinition.getTitle()).thenReturn(title);
        when(clusterElementDefinition.getDescription()).thenReturn(description);

        return clusterElementDefinition;
    }
}
