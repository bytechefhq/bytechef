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

package com.bytechef.platform.workflow.validator.outline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowNodesTest {

    private static final String NESTED = """
        {
            "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}],
            "tasks": [
                {"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                    {"name": "condition_1", "type": "condition/v1", "parameters": {"caseTrue": [
                        {"name": "slack_1", "type": "slack/v1/sendChannelMessage"}
                    ]}},
                    {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                        "model": {"name": "model_1", "type": "openAi/v1/model"}
                    }}
                ]}}
            ]
        }
        """;

    @Test
    void testFindsNestedTaskAndClusterElement() {
        Map<String, JsonNode> nodes = WorkflowNodes.find(OutlineFixtures.SPEC_EXAMPLE, List.of("slack_1", "slack_2"));

        assertThat(nodes.get("slack_1")
            .get("parameters")
            .get("text")
            .asString()).isEqualTo("hi");
        assertThat(nodes.get("slack_2")
            .get("type")
            .asString()).isEqualTo("slack/v1/sendChannelMessage");
    }

    @Test
    void testFindsADispatcherWithItsNestedTasks() {
        Map<String, JsonNode> nodes = WorkflowNodes.find(OutlineFixtures.SPEC_EXAMPLE, List.of("condition_1"));

        assertThat(nodes.get("condition_1")
            .get("parameters")
            .get("caseTrue")
            .size()).isEqualTo(1);
    }

    @Test
    void testKeepsRequestedOrder() {
        assertThat(WorkflowNodes.find(OutlineFixtures.SPEC_EXAMPLE, List.of("gmail_1", "trigger_1", "openAiModel_1"))
            .keySet()).containsExactly("gmail_1", "trigger_1", "openAiModel_1");
    }

    @Test
    void testUnknownNameSuggestsClosest() {
        assertThatThrownBy(() -> WorkflowNodes.find(OutlineFixtures.SPEC_EXAMPLE, List.of("slak_1")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("node 'slak_1' not found; did you mean 'slack_1'?");
    }

    @Test
    void testUnknownNameFarFromAnyHasNoSuggestion() {
        assertThatThrownBy(() -> WorkflowNodes.find(OutlineFixtures.SPEC_EXAMPLE, List.of("somethingElse_9")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("node 'somethingElse_9' not found");
    }

    @Test
    void testNamesDepthFirst() {
        assertThat(WorkflowNodes.names(OutlineFixtures.SPEC_EXAMPLE)).containsExactly(
            "trigger_1", "condition_1", "slack_1", "gmail_1", "aiAgent_1", "openAiModel_1", "slack_2");
    }

    @Test
    void testLocateReturnsTheNodeOfTheGivenTree() {
        JsonNode definitionJsonNode = JsonUtils.readTree(NESTED);

        ObjectNode slackJsonNode = (ObjectNode) WorkflowNodes.locate(definitionJsonNode, "slack_1")
            .jsonNode();

        slackJsonNode.put("label", "Changed in place");

        assertThat(definitionJsonNode.toString()).contains("Changed in place");
    }

    @Test
    void testLocateTellsTheKindOfANode() {
        JsonNode definitionJsonNode = JsonUtils.readTree(NESTED);

        assertThat(WorkflowNodes.locate(definitionJsonNode, "trigger_1")
            .kind()).isEqualTo(WorkflowNodeKind.TRIGGER);
        assertThat(WorkflowNodes.locate(definitionJsonNode, "slack_1")
            .kind()).isEqualTo(WorkflowNodeKind.TASK);
        assertThat(WorkflowNodes.locate(definitionJsonNode, "model_1")
            .kind()).isEqualTo(WorkflowNodeKind.CLUSTER_ELEMENT);
    }

    @Test
    void testLocateTellsTheTaskThatHoldsAClusterElement() {
        JsonNode definitionJsonNode = JsonUtils.readTree("""
            {"tasks": [{"name": "loop_1", "type": "loop/v1", "parameters": {"iteratee": [
                {"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {
                    "rag": {"name": "rag_1", "type": "rag/v1/rag", "clusterElements": {
                        "store": {"name": "store_1", "type": "store/v1/store"}}}}}]}}]}""");

        assertThat(WorkflowNodes.locate(definitionJsonNode, "store_1")
            .taskName()).isEqualTo("aiAgent_1");
        assertThat(WorkflowNodes.locate(definitionJsonNode, "aiAgent_1")
            .taskName()).isEqualTo("aiAgent_1");
    }

    @Test
    void testLocateSuggestsTheClosestName() {
        JsonNode definitionJsonNode = JsonUtils.readTree(NESTED);

        assertThatThrownBy(() -> WorkflowNodes.locate(definitionJsonNode, "slak_1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("node 'slak_1' not found; did you mean 'slack_1'?");
    }
}
