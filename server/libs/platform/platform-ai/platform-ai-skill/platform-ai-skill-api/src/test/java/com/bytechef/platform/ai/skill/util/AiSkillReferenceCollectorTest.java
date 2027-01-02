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

package com.bytechef.platform.ai.skill.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.platform.ai.skill.domain.AiSkillReference;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiSkillReferenceCollectorTest {

    @Test
    void testCollectsFromAnAgentToolAndFromClaudeCode() {
        String definition = """
            {
                "label": "Skills",
                "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}],
                "tasks": [
                    {
                        "name": "aiAgent_1",
                        "type": "aiAgent/v1/chat",
                        "parameters": {},
                        "clusterElements": {
                            "tools": [
                                {
                                    "name": "skillsTool_1",
                                    "type": "aiAgentUtils/v1/skillsTool",
                                    "parameters": {"skills": [12]}
                                }
                            ]
                        }
                    },
                    {"name": "claudeCode_1", "type": "claudeCode/v2/chat", "parameters": {"skills": [15]}}
                ]
            }
            """;

        assertThat(AiSkillReferenceCollector.collect(definition, Workflow.Format.JSON))
            .containsExactly(
                new AiSkillReference(12, null, "skillsTool_1", false),
                new AiSkillReference(15, null, "claudeCode_1", false));
    }

    @Test
    void testCollectsFromANestedAgentInsideALoop() {
        Map<String, Object> agent = Map.of(
            "name", "aiAgent_1", "type", "aiAgent/v1/chat",
            "clusterElements", Map.of("tools", List.of(skillsTool("skillsTool_1", List.of(12)))));
        Map<String, Object> loop = Map.of(
            "name", "loop_1", "type", "loop/v1", "parameters", Map.of("iteratee", List.of(agent)));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(loop))))
            .containsExactly(new AiSkillReference(12, null, "skillsTool_1", false));
    }

    @Test
    void testReadsPinnedVersion() {
        Map<String, Object> node = skillsTool(
            "skillsTool_1",
            Map.of("skills", List.of(12, 15), "skillVersions", List.of(Map.of("skillId", 12, "version", 3))));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(node))))
            .containsExactly(
                new AiSkillReference(12, 3, "skillsTool_1", false),
                new AiSkillReference(15, null, "skillsTool_1", false));
    }

    @Test
    void testMarksTheSkillsOfAStepWithAnUnreadableVersion() {
        Map<String, Object> node = skillsTool(
            "skillsTool_1", Map.of("skills", List.of(12), "skillVersions", List.of(Map.of("skillId", 12))));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(node))))
            .containsExactly(new AiSkillReference(12, null, "skillsTool_1", false, true));
    }

    @Test
    void testIgnoresPinForASkillThatIsNotSelected() {
        Map<String, Object> node = skillsTool(
            "skillsTool_1",
            Map.of("skills", List.of(12), "skillVersions", List.of(Map.of("skillId", 99, "version", 3))));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(node))))
            .containsExactly(new AiSkillReference(12, null, "skillsTool_1", false));
    }

    @Test
    void testReturnsBothUsesWhenOneStepPinsAndAnotherDoesNot() {
        Map<String, Object> pinned = skillsTool(
            "skillsTool_1",
            Map.of("skills", List.of(12), "skillVersions", List.of(Map.of("skillId", "12", "version", "2"))));
        Map<String, Object> unpinned = skillsTool("skillsTool_2", List.of(12));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(pinned, unpinned))))
            .containsExactly(
                new AiSkillReference(12, 2, "skillsTool_1", false),
                new AiSkillReference(12, null, "skillsTool_2", false));
    }

    @Test
    void testMarksReferenceUnderADisabledNode() {
        Map<String, Object> agent = Map.of(
            "name", "aiAgent_1", "type", "aiAgent/v1/chat", "disabled", true,
            "clusterElements", Map.of("tools", List.of(skillsTool("skillsTool_1", List.of(12)))));
        Map<String, Object> enabled = skillsTool("skillsTool_2", List.of(15));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(agent, enabled))))
            .containsExactly(
                new AiSkillReference(12, null, "skillsTool_1", true),
                new AiSkillReference(15, null, "skillsTool_2", false));
    }

    @Test
    void testIgnoresDisabledInAPlainParameterMap() {
        Map<String, Object> plainMap = Map.of("disabled", true, "agents", List.of(skillsTool("nested_1", List.of(12))));
        Map<String, Object> task = Map.of(
            "name", "claudeCode_1", "type", "claudeCode/v1/chat",
            "parameters", Map.of("skills", List.of(15), "disabled", true, "options", plainMap));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(task))))
            .containsExactlyInAnyOrder(
                new AiSkillReference(12, null, "nested_1", false),
                new AiSkillReference(15, null, "claudeCode_1", false));
    }

    @Test
    void testReadsYamlDefinition() {
        String definition = """
            label: Skills
            tasks:
              - name: claudeCode_1
                type: claudeCode/v1/chat
                disabled: true
                parameters:
                  skills:
                    - 12
                  skillVersions:
                    - skillId: 12
                      version: 4
            """;

        assertThat(AiSkillReferenceCollector.collect(definition, Workflow.Format.YAML))
            .containsExactly(new AiSkillReference(12, 4, "claudeCode_1", true));
    }

    @Test
    void testReadsNumericStringAndIntegerIds() {
        Map<String, Object> node = skillsTool("skillsTool_1", Arrays.asList("12", 12, null, "abc"));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(node))))
            .containsExactly(
                new AiSkillReference(12, null, "skillsTool_1", false),
                new AiSkillReference(12, null, "skillsTool_1", false));
    }

    @Test
    void testIgnoresAMapThatOnlyLooksLikeASkillUser() {
        Map<String, Object> lookalike = Map.of(
            "type", "aiAgentUtils/v1/skillsTool", "parameters", Map.of("skills", List.of(12)));
        Map<String, Object> task = Map.of(
            "name", "script_1", "type", "script/v1/javascript", "parameters", Map.of("input", lookalike));

        assertThat(AiSkillReferenceCollector.collect(Map.of("tasks", List.of(task))))
            .isEmpty();
    }

    private static Map<String, Object> skillsTool(String name, List<?> skills) {
        return skillsTool(name, Map.of("skills", skills));
    }

    private static Map<String, Object> skillsTool(String name, Map<String, Object> parameters) {
        return Map.of("name", name, "type", "aiAgentUtils/v1/skillsTool", "parameters", parameters);
    }
}
