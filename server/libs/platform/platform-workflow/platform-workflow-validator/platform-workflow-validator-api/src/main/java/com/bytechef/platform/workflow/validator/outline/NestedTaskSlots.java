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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * The places where task dispatchers hold nested tasks, by dispatcher type. The validator walks them whatever the task
 * type; the outline and the node lookup walk them by type.
 *
 * @author Ivica Cardic
 */
public final class NestedTaskSlots {

    private static final List<NestedTaskSlot> SHAPE_WALK_SLOTS = List.of(
        new NestedTaskSlot("caseTrue", TASK_ARRAY), new NestedTaskSlot("caseFalse", TASK_ARRAY),
        new NestedTaskSlot("default", TASK_ARRAY), new NestedTaskSlot("main-branch", TASK_ARRAY),
        new NestedTaskSlot("nodes", TASK_ARRAY), new NestedTaskSlot("on-error-branch", TASK_ARRAY),
        new NestedTaskSlot("tasks", TASK_ARRAY), new NestedTaskSlot("iteratee", TASK_OR_TASK_ARRAY),
        new NestedTaskSlot("cases", CASE_TASK_ARRAYS), new NestedTaskSlot("branches", BRANCH_TASK_ARRAYS));

    private static final Map<String, List<NestedTaskSlot>> SLOTS_BY_TYPE = Map.of(
        "condition", List.of(new NestedTaskSlot("caseTrue", TASK_ARRAY), new NestedTaskSlot("caseFalse", TASK_ARRAY)),
        "branch", List.of(new NestedTaskSlot("cases", CASE_TASK_ARRAYS), new NestedTaskSlot("default", TASK_ARRAY)),
        "loop", List.of(new NestedTaskSlot("iteratee", TASK_OR_TASK_ARRAY)),
        "map", List.of(new NestedTaskSlot("iteratee", TASK_OR_TASK_ARRAY)),
        "each", List.of(new NestedTaskSlot("iteratee", SINGLE_TASK)),
        "parallel", List.of(new NestedTaskSlot("tasks", TASK_ARRAY)),
        "fork-join", List.of(new NestedTaskSlot("branches", BRANCH_TASK_ARRAYS)),
        "on-error", List.of(
            new NestedTaskSlot("main-branch", TASK_ARRAY), new NestedTaskSlot("on-error-branch", TASK_ARRAY)),
        "graph", List.of(new NestedTaskSlot("nodes", TASK_ARRAY)));

    private NestedTaskSlots() {
    }

    public static List<NestedTaskSlot> slotsOf(String taskType) {
        int slashIndex = taskType.indexOf('/');

        String componentName = slashIndex < 0 ? taskType : taskType.substring(0, slashIndex);

        return SLOTS_BY_TYPE.getOrDefault(componentName, List.of());
    }

    public static boolean isSlotName(String name) {
        return SHAPE_WALK_SLOTS.stream()
            .anyMatch(nestedTaskSlot -> name.equals(nestedTaskSlot.name()));
    }

    public static List<NestedTaskGroup> nestedTaskGroups(String taskType, @Nullable JsonNode parametersJsonNode) {
        return nestedTaskGroups(slotsOf(taskType), parametersJsonNode);
    }

    /**
     * Passes each task nested directly in the given parameters to the consumer, looking at every slot whatever the task
     * type. Tasks nested deeper are left to the consumer.
     */
    public static void forEachNestedTask(@Nullable JsonNode parametersJsonNode, Consumer<JsonNode> consumer) {
        for (NestedTaskGroup nestedTaskGroup : nestedTaskGroups(SHAPE_WALK_SLOTS, parametersJsonNode)) {
            nestedTaskGroup.tasks()
                .forEach(consumer);
        }
    }

    private static List<NestedTaskGroup> nestedTaskGroups(
        List<NestedTaskSlot> nestedTaskSlots, @Nullable JsonNode parametersJsonNode) {

        if (parametersJsonNode == null || !parametersJsonNode.isObject()) {
            return List.of();
        }

        List<NestedTaskGroup> nestedTaskGroups = new ArrayList<>();

        for (NestedTaskSlot nestedTaskSlot : nestedTaskSlots) {
            JsonNode slotJsonNode = parametersJsonNode.get(nestedTaskSlot.name());

            if (slotJsonNode == null) {
                continue;
            }

            List<NestedTaskGroup> slotGroups = switch (nestedTaskSlot.shape()) {
                case TASK_ARRAY -> List.of(arrayGroup(nestedTaskSlot.name(), slotJsonNode));
                case SINGLE_TASK, TASK_OR_TASK_ARRAY -> List.of(
                    slotJsonNode.isObject()
                        ? new NestedTaskGroup(
                            nestedTaskSlot.name(), nestedTaskSlot.name(), parametersJsonNode, nestedTaskSlot.name(),
                            List.of(slotJsonNode))
                        : arrayGroup(nestedTaskSlot.name(), slotJsonNode));
                case CASE_TASK_ARRAYS -> caseGroups(nestedTaskSlot.name(), slotJsonNode);
                case BRANCH_TASK_ARRAYS -> branchGroups(nestedTaskSlot.name(), slotJsonNode);
            };

            nestedTaskGroups.addAll(slotGroups);
        }

        return nestedTaskGroups;
    }

    private static NestedTaskGroup arrayGroup(String slotName, JsonNode arrayJsonNode) {
        return new NestedTaskGroup(slotName, slotName, arrayJsonNode, null, tasks(arrayJsonNode));
    }

    private static List<NestedTaskGroup> caseGroups(String slotName, JsonNode casesJsonNode) {
        if (!casesJsonNode.isArray()) {
            return List.of();
        }

        List<NestedTaskGroup> caseGroups = new ArrayList<>();

        for (JsonNode caseJsonNode : casesJsonNode) {
            JsonNode keyJsonNode = caseJsonNode.get("key");

            String key = keyJsonNode == null ? "" : keyJsonNode.asString("");

            caseGroups.add(arrayGroup(slotName + "[" + key + "]", caseJsonNode.path("tasks")));
        }

        return caseGroups;
    }

    private static List<NestedTaskGroup> branchGroups(String slotName, JsonNode branchesJsonNode) {
        if (!branchesJsonNode.isArray()) {
            return List.of();
        }

        List<NestedTaskGroup> branchGroups = new ArrayList<>();

        for (int index = 0; index < branchesJsonNode.size(); index++) {
            JsonNode branchJsonNode = branchesJsonNode.get(index);

            branchGroups.add(
                new NestedTaskGroup(
                    slotName + "[" + index + "]", slotName, branchJsonNode, null, tasks(branchJsonNode)));
        }

        return branchGroups;
    }

    private static List<JsonNode> tasks(JsonNode tasksJsonNode) {
        if (!tasksJsonNode.isArray()) {
            return List.of();
        }

        List<JsonNode> tasks = new ArrayList<>();

        for (JsonNode taskJsonNode : tasksJsonNode) {
            if (taskJsonNode.isObject()) {
                tasks.add(taskJsonNode);
            }
        }

        return tasks;
    }
}
