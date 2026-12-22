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

import static com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape.BRANCH_TASK_ARRAYS;
import static com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape.CASE_TASK_ARRAYS;
import static com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape.SINGLE_TASK;
import static com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape.TASK_ARRAY;
import static com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape.TASK_OR_TASK_ARRAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class NestedTaskSlotsTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();

    @Test
    void testSlotsOfEveryDispatcher() {
        assertThat(NestedTaskSlots.slotsOf("condition/v1")).containsExactly(
            new NestedTaskSlot("caseTrue", TASK_ARRAY), new NestedTaskSlot("caseFalse", TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("branch/v1")).containsExactly(
            new NestedTaskSlot("cases", CASE_TASK_ARRAYS), new NestedTaskSlot("default", TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("loop/v1")).containsExactly(
            new NestedTaskSlot("iteratee", TASK_OR_TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("map/v1")).containsExactly(
            new NestedTaskSlot("iteratee", TASK_OR_TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("each/v1")).containsExactly(
            new NestedTaskSlot("iteratee", SINGLE_TASK));
        assertThat(NestedTaskSlots.slotsOf("parallel/v1")).containsExactly(new NestedTaskSlot("tasks", TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("fork-join/v1")).containsExactly(
            new NestedTaskSlot("branches", BRANCH_TASK_ARRAYS));
        assertThat(NestedTaskSlots.slotsOf("on-error/v1")).containsExactly(
            new NestedTaskSlot("main-branch", TASK_ARRAY), new NestedTaskSlot("on-error-branch", TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("graph/v1")).containsExactly(new NestedTaskSlot("nodes", TASK_ARRAY));
        assertThat(NestedTaskSlots.slotsOf("slack/v1/send")).isEmpty();
    }

    @Test
    void testACaseKeyThatIsNotATextDoesNotHideItsTasks() {
        List<JsonNode> nestedTasks = new ArrayList<>();

        NestedTaskSlots.forEachNestedTask(
            readTree("{\"cases\": [{\"key\": {\"a\": 1}, \"tasks\": [{\"name\": \"a\"}]}]}"), nestedTasks::add);

        assertThat(nestedTasks).hasSize(1);
    }

    @Test
    void testNestedTaskGroupsLabelsCasesAndBranches() {
        List<NestedTaskGroup> branchGroups = NestedTaskSlots.nestedTaskGroups(
            "branch/v1",
            readTree(
                """
                    {"cases": [{"key": "urgent", "tasks": [{"name": "a"}]}, {"key": "normal", "tasks": [{"name": "b"}]}],
                     "default": [{"name": "c"}]}
                    """));

        assertThat(branchGroups).extracting(NestedTaskGroup::label)
            .containsExactly("cases[urgent]", "cases[normal]", "default");
        assertThat(names(branchGroups.getFirst())).containsExactly("a");

        List<NestedTaskGroup> forkJoinGroups = NestedTaskSlots.nestedTaskGroups(
            "fork-join/v1", readTree("{\"branches\": [[{\"name\": \"a\"}], [{\"name\": \"b\"}, {\"name\": \"c\"}]]}"));

        assertThat(forkJoinGroups).extracting(NestedTaskGroup::label)
            .containsExactly("branches[0]", "branches[1]");
        assertThat(names(forkJoinGroups.get(1))).containsExactly("b", "c");
    }

    @Test
    void testEachIterateeAsObjectAndMapIterateeAsArray() {
        List<NestedTaskGroup> eachGroups = NestedTaskSlots.nestedTaskGroups(
            "each/v1", readTree("{\"iteratee\": {\"name\": \"a\"}}"));
        List<NestedTaskGroup> mapGroups = NestedTaskSlots.nestedTaskGroups(
            "map/v1", readTree("{\"iteratee\": [{\"name\": \"b\"}, {\"name\": \"c\"}]}"));

        assertThat(eachGroups).extracting(NestedTaskGroup::label)
            .containsExactly("iteratee");
        assertThat(names(eachGroups.getFirst())).containsExactly("a");
        assertThat(mapGroups).extracting(NestedTaskGroup::label)
            .containsExactly("iteratee");
        assertThat(names(mapGroups.getFirst())).containsExactly("b", "c");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "each/v1", "loop/v1", "map/v1"
    })
    void testReadsTheIterateeOfEachMapAndLoop(String type) {
        List<NestedTaskGroup> objectGroups = NestedTaskSlots.nestedTaskGroups(
            type, readTree("{\"iteratee\": {\"name\": \"a\"}}"));
        List<NestedTaskGroup> listGroups = NestedTaskSlots.nestedTaskGroups(
            type, readTree("{\"iteratee\": [{\"name\": \"b\"}, {\"name\": \"c\"}]}"));

        assertThat(names(objectGroups.getFirst())).containsExactly("a");
        assertThat(names(listGroups.getFirst())).containsExactly("b", "c");
    }

    @Test
    void testNestedTaskGroupsIgnoresKeysOfOtherTypes() {
        assertThat(
            NestedTaskSlots.nestedTaskGroups("slack/v1/send", readTree("{\"tasks\": [{\"name\": \"a\"}]}"))).isEmpty();
        assertThat(NestedTaskSlots.nestedTaskGroups("condition/v1", null)).isEmpty();
    }

    @Test
    void testForEachNestedTaskKeepsTheValidatorOrder() {
        JsonNode parametersJsonNode = readTree(
            """
                {
                    "branches": [[{"name": "t_branch"}]],
                    "cases": [{"key": "a", "tasks": [{"name": "t_case"}]}],
                    "iteratee": [{"name": "t_iteratee"}],
                    "tasks": [{"name": "t_tasks"}],
                    "on-error-branch": [{"name": "t_onError"}, "not a task"],
                    "nodes": [{"name": "t_nodes"}],
                    "main-branch": [{"name": "t_main"}],
                    "default": [{"name": "t_default"}],
                    "caseFalse": [{"name": "t_caseFalse"}],
                    "caseTrue": [{"name": "t_caseTrue"}]
                }
                """);

        List<String> visitedNames = new ArrayList<>();

        NestedTaskSlots.forEachNestedTask(parametersJsonNode, taskJsonNode -> visitedNames.add(name(taskJsonNode)));

        assertThat(visitedNames).containsExactly(
            "t_caseTrue", "t_caseFalse", "t_default", "t_main", "t_nodes", "t_onError", "t_tasks", "t_iteratee",
            "t_case", "t_branch");

        List<String> singleIterateeNames = new ArrayList<>();

        NestedTaskSlots.forEachNestedTask(
            readTree("{\"iteratee\": {\"name\": \"t_single\"}}"),
            taskJsonNode -> singleIterateeNames.add(name(taskJsonNode)));

        assertThat(singleIterateeNames).containsExactly("t_single");
    }

    private static List<String> names(NestedTaskGroup nestedTaskGroup) {
        return nestedTaskGroup.tasks()
            .stream()
            .map(NestedTaskSlotsTest::name)
            .toList();
    }

    private static String name(JsonNode taskJsonNode) {
        return taskJsonNode.get("name")
            .asString();
    }

    private static JsonNode readTree(String json) {
        return JSON_MAPPER.readTree(json);
    }
}
