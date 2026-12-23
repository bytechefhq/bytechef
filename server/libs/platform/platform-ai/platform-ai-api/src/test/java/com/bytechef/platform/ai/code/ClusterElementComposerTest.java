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

package com.bytechef.platform.ai.code;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.ai.code.ClusterElementComposer.ComposedClusterElements;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ClusterElementComposerTest {

    private static final ClusterElementType AGENTS = new ClusterElementType("AGENTS", "agents", "Agents", true, true);
    private static final ClusterElementType MODEL = new ClusterElementType("MODEL", "model", "Model");
    private static final ClusterElementType TOOLS = new ClusterElementType("TOOLS", "tools", "Tools", true, false);

    private final ComponentConnection firstConnection = new ComponentConnection("openAi", 1, 1L, Map.of(), null);
    private final ComponentConnection secondConnection = new ComponentConnection("openAi", 1, 2L, Map.of(), null);
    private final Map<String, ComponentConnection> connections = Map.of(
        "first", firstConnection, "second", secondConnection);

    @Test
    void testComposeNothing() {
        assertThat(compose(null)).isEqualTo(new ComposedClusterElements(Map.of(), connections));
        assertThat(compose(Map.of())).isEqualTo(new ComposedClusterElements(Map.of(), connections));
    }

    @Test
    void testComposeElementsInsideElements() {
        ComposedClusterElements composedClusterElements = compose(
            Map.of(
                "agents",
                List.of(
                    Map.of(
                        "type", "springAgent/v1/agent", "name", "writer", "label", "Writer", "description", "Writes",
                        "parameters", Map.of("systemPrompt", "Write"), "clusterElements",
                        Map.of("model", Map.of("type", "openAi/v1/model", "connection", "first"))),
                    Map.of(
                        "type", "springAgent/v1/agent", "clusterElements",
                        Map.of("model", Map.of("type", "openAi/v1/model", "connection", "second"))),
                    Map.of("type", "springAgent/v1/agent"))));

        List<ClusterElement> agents = ClusterElementMap.of(composedClusterElements.extensions())
            .getClusterElements(AGENTS);

        assertThat(agents).extracting(ClusterElement::getWorkflowNodeName)
            .containsExactly("writer", "agent", "agent_2");

        ClusterElement writer = agents.getFirst();

        assertThat(writer.getLabel()).isEqualTo("Writer");
        assertThat(writer.getDescription()).isEqualTo("Writes");
        assertThat(writer.getParameters()).isEqualTo(Map.of("systemPrompt", "Write"));

        assertThat(getModelConnection(composedClusterElements, writer)).isEqualTo(firstConnection);
        assertThat(getModelConnection(composedClusterElements, agents.get(1))).isEqualTo(secondConnection);
    }

    @Test
    void testComposeKeepsADefaultNameAwayFromADeclaredOne() {
        ComposedClusterElements composedClusterElements = compose(
            Map.of(
                "agents",
                List.of(
                    Map.of("type", "springAgent/v1/agent"), Map.of("type", "springAgent/v1/agent", "name", "agent"))));

        List<ClusterElement> agents = ClusterElementMap.of(composedClusterElements.extensions())
            .getClusterElements(AGENTS);

        assertThat(agents).extracting(ClusterElement::getWorkflowNodeName)
            .containsExactly("agent_2", "agent");
    }

    @Test
    void testComposeLetsTwoAgentsHaveAToolOfTheSameName() {
        Map<String, ?> tools = Map.of("tools", List.of(Map.of("type", "slack/v1/sendMessage", "name", "post")));

        ComposedClusterElements composedClusterElements = compose(
            Map.of(
                "agents",
                List.of(
                    Map.of("type", "springAgent/v1/agent", "clusterElements", tools),
                    Map.of("type", "springAgent/v1/agent", "clusterElements", tools))));

        List<ClusterElement> toolElements = ClusterElementMap.of(composedClusterElements.extensions())
            .getClusterElements(AGENTS)
            .stream()
            .map(agent -> ClusterElementMap.of(agent.getExtensions())
                .getClusterElements(TOOLS)
                .getFirst())
            .toList();

        assertThat(toolElements).extracting(ClusterElement::getWorkflowNodeName)
            .containsExactly("post", "post_2");
        assertThat(toolElements).allSatisfy(
            tool -> assertThat(tool.getParameters()).isEqualTo(Map.of("toolName", "post")));
    }

    @Test
    void testComposeUsesTheConnectionOfTheComponentWhenNoneIsNamed() {
        ComposedClusterElements composedClusterElements = compose(
            Map.of(
                "model", Map.of("type", "openAi/v1/model"), "chatMemory", Map.of("type", "chatMemory/v1/inMemory")));

        assertThat(composedClusterElements.connections()).containsEntry("model", firstConnection)
            .doesNotContainKey("inMemory");
    }

    @Test
    void testComposeKeepsTheReferencesToOtherAgents() {
        ComposedClusterElements composedClusterElements = compose(
            Map.of(
                "agents",
                List.of(
                    Map.of("type", "springAgent/v1/agent", "name", "writer"),
                    Map.of(
                        "type", "springAgent/v1/agent", "name", "editor", "parameters",
                        Map.of("userPrompt", "Edit ${writer}", "systemPrompt", "Costs are in ${currency}")))));

        ClusterElement editor = ClusterElementMap.of(composedClusterElements.extensions())
            .getClusterElements(AGENTS)
            .getLast();

        Map<String, ?> parameters = editor.getParameters();

        assertThat(parameters.get("userPrompt")).isEqualTo(
            Map.of(MemberExpressions.EXPRESSION, "Edit ${writer}", MemberExpressions.CONTEXT, Map.of()));
        assertThat(parameters.get("systemPrompt")).isEqualTo("Costs are in ${currency}");
    }

    @Test
    void testComposeRejectsWhatItCannotRead() {
        Map<String, String> writer = Map.of("type", "springAgent/v1/agent", "name", "writer");

        assertThatThrownBy(() -> compose(Map.of("agents", List.of(writer, writer))))
            .hasMessage("Two cluster elements have the name writer; give them different names");
        assertThatThrownBy(() -> compose(Map.of("model", "openAi/v1/model")))
            .hasMessageStartingWith("Cluster element model must be an object");
        assertThatThrownBy(() -> compose(Map.of("model", Map.of("name", "model"))))
            .hasMessageStartingWith("Cluster element model requires a type");
        assertThatThrownBy(
            () -> compose(Map.of("model", Map.of("type", "openAi/v1/model", "connection", "missing"))))
                .hasMessage("Connection with name missing does not exist");
        assertThatThrownBy(
            () -> compose(Map.of("agents", Map.of("type", "springAgent/v1/agent", "clusterElements", List.of()))))
                .hasMessageStartingWith("The clusterElements of cluster element agents must be an object");
    }

    private ComposedClusterElements compose(Map<String, ?> clusterElements) {
        return ClusterElementComposer.compose(
            WorkflowNodeType.ofType("springAgent/v1/run"), clusterElements, connections,
            componentName -> "openAi".equals(componentName) ? firstConnection : null);
    }

    private static ComponentConnection getModelConnection(
        ComposedClusterElements composedClusterElements, ClusterElement agent) {

        ClusterElement model = ClusterElementMap.of(agent.getExtensions())
            .getClusterElement(MODEL);

        return composedClusterElements.connections()
            .get(model.getWorkflowNodeName());
    }
}
