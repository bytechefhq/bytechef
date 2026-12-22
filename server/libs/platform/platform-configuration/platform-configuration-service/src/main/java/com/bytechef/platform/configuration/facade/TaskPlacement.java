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

package com.bytechef.platform.configuration.facade;

import com.bytechef.platform.configuration.facade.WorkflowEditFacade.TaskPosition;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlot;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import com.bytechef.platform.workflow.validator.outline.WorkflowNode;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeKind;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeLocation;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Inserts a task into a workflow definition the way the workflow editor does.
 *
 * @author Ivica Cardic
 */
final class TaskPlacement {

    private static final String DEFAULT = "default";
    private static final String ITERATEE = "iteratee";
    private static final String NAME = "name";
    private static final String PARAMETERS = "parameters";
    private static final String TASKS = "tasks";

    private final ObjectNode definitionObjectNode;
    private final NodeRemover nodeRemover;

    TaskPlacement(ObjectNode definitionObjectNode, NodeRemover nodeRemover) {
        this.definitionObjectNode = definitionObjectNode;
        this.nodeRemover = nodeRemover;
    }

    void insert(ObjectNode taskObjectNode, @Nullable TaskPosition taskPosition) {
        if (taskPosition == null) {
            ArrayNode tasksArrayNode = getTaskList(definitionObjectNode, TASKS, "the workflow");

            tasksArrayNode.add(taskObjectNode);

            return;
        }

        checkFields(taskPosition);

        if (taskPosition.after() != null) {
            insertNextTo(taskObjectNode, taskPosition.after(), 1);
        } else if (taskPosition.before() != null) {
            insertNextTo(taskObjectNode, taskPosition.before(), 0);
        } else if (taskPosition.parent() != null) {
            insertIntoSlot(taskObjectNode, taskPosition, taskPosition.parent());
        } else {
            insert(taskObjectNode, null);
        }
    }

    private static void checkFields(TaskPosition taskPosition) {
        long anchorCount = Stream.of(taskPosition.after(), taskPosition.before(), taskPosition.parent())
            .filter(anchor -> anchor != null)
            .count();

        if (anchorCount > 1) {
            throw new IllegalArgumentException("position takes only one of after, before and parent");
        }

        boolean slotFields = taskPosition.slot() != null || taskPosition.index() != null ||
            taskPosition.caseKey() != null || taskPosition.branchIndex() != null;

        if (slotFields && taskPosition.parent() == null) {
            throw new IllegalArgumentException("slot, index, caseKey and branchIndex of position need parent");
        }
    }

    private void insertNextTo(ObjectNode taskObjectNode, String nodeName, int offset) {
        WorkflowNodeLocation workflowNodeLocation = WorkflowNodes.locateWithContainer(definitionObjectNode, nodeName);

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        if (workflowNode.kind() == WorkflowNodeKind.CLUSTER_ELEMENT) {
            throw new IllegalArgumentException("'" + nodeName + "' is a cluster element, not a task");
        }

        if (workflowNode.kind() == WorkflowNodeKind.TRIGGER) {
            if (offset == 0) {
                throw new IllegalArgumentException(
                    "nothing can run before the trigger '" + nodeName + "'; use after");
            }

            insertAt(getTaskList(definitionObjectNode, TASKS, "the workflow"), 0, taskObjectNode, null);

            return;
        }

        JsonNode ownerJsonNode = workflowNodeLocation.ownerJsonNode();
        JsonNode containerJsonNode = workflowNodeLocation.containerJsonNode();

        if (containerJsonNode instanceof ObjectNode parametersObjectNode) {
            containerJsonNode = getIterateeList(ownerJsonNode, parametersObjectNode, workflowNodeLocation.key());
        }

        ArrayNode tasksArrayNode = (ArrayNode) containerJsonNode;

        insertAt(tasksArrayNode, indexOf(tasksArrayNode, workflowNode.jsonNode()) + offset, taskObjectNode,
            ownerJsonNode);
    }

    private static ArrayNode getIterateeList(
        JsonNode ownerJsonNode, ObjectNode parametersObjectNode, String slotName) {

        String ownerName = getName(ownerJsonNode);

        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(getType(ownerJsonNode))) {
            if (nestedTaskSlot.shape() == NestedTaskSlotShape.SINGLE_TASK) {
                throw holdsOneTaskException(ownerName, parametersObjectNode.path(slotName));
            }
        }

        return getTaskList(parametersObjectNode, slotName, "'" + ownerName + "'");
    }

    private static int indexOf(ArrayNode tasksArrayNode, JsonNode taskJsonNode) {
        int index = 0;

        while (tasksArrayNode.get(index) != taskJsonNode) {
            index++;
        }

        return index;
    }

    private void insertIntoSlot(ObjectNode taskObjectNode, TaskPosition taskPosition, String parentName) {
        WorkflowNode parentNode = WorkflowNodes.locate(definitionObjectNode, parentName);

        ObjectNode parentObjectNode = (ObjectNode) parentNode.jsonNode();

        List<NestedTaskSlot> nestedTaskSlots = parentNode.kind() == WorkflowNodeKind.TASK
            ? NestedTaskSlots.slotsOf(getType(parentObjectNode)) : List.of();

        NestedTaskSlot nestedTaskSlot = getSlot(parentName, nestedTaskSlots, taskPosition.slot());

        checkSlotFields(nestedTaskSlot, taskPosition);

        ObjectNode parametersObjectNode = getParameters(parentObjectNode, parentName);

        if (nestedTaskSlot.shape() == NestedTaskSlotShape.SINGLE_TASK) {
            JsonNode slotJsonNode = parametersObjectNode.path(nestedTaskSlot.name());

            if (slotJsonNode.isObject() && !slotJsonNode.isEmpty()) {
                throw holdsOneTaskException(parentName, slotJsonNode);
            }

            getIndex(taskPosition.index(), 0);

            parametersObjectNode.set(nestedTaskSlot.name(), taskObjectNode);

            return;
        }

        String description = "'" + parentName + "'";
        ArrayNode slotArrayNode = getTaskList(parametersObjectNode, nestedTaskSlot.name(), description);

        ArrayNode tasksArrayNode = switch (nestedTaskSlot.shape()) {
            case CASE_TASK_ARRAYS -> getCaseTasks(slotArrayNode, taskPosition.caseKey(), description);
            case BRANCH_TASK_ARRAYS -> getBranchTasks(slotArrayNode, taskPosition.branchIndex(), description);
            default -> slotArrayNode;
        };

        insertAt(
            tasksArrayNode, getIndex(taskPosition.index(), tasksArrayNode.size()), taskObjectNode, parentObjectNode);
    }

    private static NestedTaskSlot getSlot(
        String parentName, List<NestedTaskSlot> nestedTaskSlots, @Nullable String slotName) {

        if (nestedTaskSlots.isEmpty()) {
            throw new IllegalArgumentException("'" + parentName + "' holds no nested tasks");
        }

        if (slotName == null && nestedTaskSlots.size() == 1) {
            return nestedTaskSlots.getFirst();
        }

        String slotNames = nestedTaskSlots.stream()
            .map(NestedTaskSlot::name)
            .collect(Collectors.joining(", "));

        if (slotName == null) {
            throw new IllegalArgumentException("position needs slot; '" + parentName + "' has " + slotNames);
        }

        return nestedTaskSlots.stream()
            .filter(nestedTaskSlot -> slotName.equals(nestedTaskSlot.name()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "'" + parentName + "' has no slot '" + slotName + "'; it has " + slotNames));
    }

    private static void checkSlotFields(NestedTaskSlot nestedTaskSlot, TaskPosition taskPosition) {
        checkSlotField(
            nestedTaskSlot, "caseKey", taskPosition.caseKey(),
            nestedTaskSlot.shape() == NestedTaskSlotShape.CASE_TASK_ARRAYS);
        checkSlotField(
            nestedTaskSlot, "branchIndex", taskPosition.branchIndex(),
            nestedTaskSlot.shape() == NestedTaskSlotShape.BRANCH_TASK_ARRAYS);
    }

    private static void checkSlotField(
        NestedTaskSlot nestedTaskSlot, String fieldName, @Nullable Object value, boolean needed) {

        if (needed == (value != null)) {
            return;
        }

        throw new IllegalArgumentException(
            "slot '" + nestedTaskSlot.name() + "' " + (needed ? "needs " : "takes no ") + fieldName);
    }

    private static ArrayNode getCaseTasks(ArrayNode casesArrayNode, @Nullable String caseKey, String description) {
        if (DEFAULT.equals(caseKey)) {
            throw new IllegalArgumentException(
                "use slot '" + DEFAULT + "' of " + description + " for its default tasks");
        }

        for (JsonNode caseJsonNode : casesArrayNode) {
            JsonNode keyJsonNode = caseJsonNode.path("key");

            if (caseJsonNode instanceof ObjectNode caseObjectNode && keyJsonNode.isValueNode() &&
                keyJsonNode.asString("")
                    .equals(caseKey)) {

                return getTaskList(caseObjectNode, TASKS, "case '" + caseKey + "' of " + description);
            }
        }

        ObjectNode caseObjectNode = casesArrayNode.addObject();

        caseObjectNode.put("key", caseKey);

        return caseObjectNode.putArray(TASKS);
    }

    private static ArrayNode getBranchTasks(
        ArrayNode branchesArrayNode, @Nullable Integer branchIndex, String description) {

        int branchCount = branchesArrayNode.size();

        if (branchIndex == null || branchIndex < 0) {
            throw new IllegalArgumentException("branchIndex cannot be negative");
        }

        if (branchIndex > branchCount) {
            throw new IllegalArgumentException(
                "branchIndex " + branchIndex + " is past the end; " + description + " has " + branchCount +
                    " branch(es)");
        }

        if (branchIndex == branchCount) {
            return branchesArrayNode.addArray();
        }

        if (branchesArrayNode.get(branchIndex) instanceof ArrayNode branchArrayNode) {
            return branchArrayNode;
        }

        throw new IllegalArgumentException("branch " + branchIndex + " of " + description + " is not a list of tasks");
    }

    private static int getIndex(@Nullable Integer index, int taskCount) {
        if (index == null) {
            return taskCount;
        }

        if (index < 0) {
            throw new IllegalArgumentException("index cannot be negative");
        }

        if (index > taskCount) {
            throw new IllegalArgumentException(
                "index " + index + " is past the end; the list has " + taskCount + " task(s)");
        }

        return index;
    }

    private void insertAt(
        ArrayNode tasksArrayNode, int index, ObjectNode taskObjectNode, @Nullable JsonNode ownerJsonNode) {

        if (ownerJsonNode != null && NodeRemover.isGraph(ownerJsonNode)) {
            if (index == 0) {
                nodeRemover.keepStartNode((ObjectNode) ownerJsonNode);
            }
        } else {
            clearMainAxis(tasksArrayNode, index);
        }

        tasksArrayNode.insert(index, taskObjectNode);
    }

    private void clearMainAxis(ArrayNode tasksArrayNode, int fromIndex) {
        String layoutDirection = definitionObjectNode.at("/metadata/ui/layoutDirection")
            .asString("");

        String mainAxis = layoutDirection.equals("LR") ? "x" : "y";

        for (int index = fromIndex; index < tasksArrayNode.size(); index++) {
            JsonNode nodePositionJsonNode = tasksArrayNode.get(index)
                .at("/metadata/ui/nodePosition");

            if (nodePositionJsonNode instanceof ObjectNode nodePositionObjectNode) {
                nodePositionObjectNode.remove(mainAxis);
            }
        }
    }

    private static ObjectNode getParameters(ObjectNode parentObjectNode, String parentName) {
        JsonNode parametersJsonNode = parentObjectNode.path(PARAMETERS);

        if (parametersJsonNode instanceof ObjectNode parametersObjectNode) {
            return parametersObjectNode;
        }

        if (parametersJsonNode.isMissingNode() || parametersJsonNode.isNull()) {
            return parentObjectNode.putObject(PARAMETERS);
        }

        throw new IllegalArgumentException("the parameters of '" + parentName + "' are not an object");
    }

    private static ArrayNode getTaskList(ObjectNode objectNode, String fieldName, String description) {
        JsonNode listJsonNode = objectNode.path(fieldName);

        if (listJsonNode instanceof ArrayNode arrayNode) {
            return arrayNode;
        }

        if (listJsonNode.isMissingNode() || listJsonNode.isNull()) {
            return objectNode.putArray(fieldName);
        }

        if (listJsonNode.isObject() && fieldName.equals(ITERATEE)) {
            ArrayNode arrayNode = objectNode.putArray(fieldName);

            if (!listJsonNode.isEmpty()) {
                arrayNode.add(listJsonNode);
            }

            return arrayNode;
        }

        throw new IllegalArgumentException("'" + fieldName + "' of " + description + " is not a list");
    }

    private static IllegalArgumentException holdsOneTaskException(String parentName, JsonNode taskJsonNode) {
        return new IllegalArgumentException(
            "'" + parentName + "' holds one task, '" + getName(taskJsonNode) + "'; replace or remove it");
    }

    private static String getName(JsonNode nodeJsonNode) {
        return nodeJsonNode.path(NAME)
            .asString("");
    }

    private static String getType(JsonNode nodeJsonNode) {
        return nodeJsonNode.path("type")
            .asString("");
    }
}
