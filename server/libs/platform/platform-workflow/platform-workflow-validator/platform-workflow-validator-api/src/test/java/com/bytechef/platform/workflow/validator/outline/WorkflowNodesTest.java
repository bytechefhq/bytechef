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

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowNodesTest {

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
}
