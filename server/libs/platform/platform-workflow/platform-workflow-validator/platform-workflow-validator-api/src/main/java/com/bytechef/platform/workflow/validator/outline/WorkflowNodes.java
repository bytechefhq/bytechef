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

import com.bytechef.commons.util.JsonUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Finds the triggers, tasks and cluster elements of a workflow definition by name, at any nesting depth.
 *
 * @author Ivica Cardic
 */
public final class WorkflowNodes {

    private static final int MAX_SUGGESTION_DISTANCE = 3;

    private WorkflowNodes() {
    }

    /**
     * Returns the named nodes in the order asked, each with everything nested in it.
     *
     * @throws IllegalArgumentException when the definition cannot be read or a name matches no node
     */
    public static Map<String, JsonNode> find(String definition, Collection<String> nodeNames) {
        Map<String, WorkflowNode> nodesByName = nodesByName(readDefinition(definition));

        Map<String, JsonNode> foundNodes = new LinkedHashMap<>();

        for (String nodeName : nodeNames) {
            WorkflowNode workflowNode = getNode(nodesByName, nodeName);

            foundNodes.put(nodeName, workflowNode.jsonNode());
        }

        return foundNodes;
    }

    /**
     * Returns the named node of the given tree, so changing its JSON changes the tree.
     *
     * @param definitionJsonNode the parsed workflow definition
     * @param nodeName           the name of the trigger, task or cluster element
     * @return the node
     * @throws IllegalArgumentException when the name matches no node
     */
    public static WorkflowNode locate(JsonNode definitionJsonNode, String nodeName) {
        return getNode(nodesByName(definitionJsonNode), nodeName);
    }

    /**
     * Returns every trigger, task and cluster element name, depth first: a node, its cluster elements, then the tasks
     * nested in it.
     */
    public static List<String> names(String definition) {
        return List.copyOf(
            nodesByName(readDefinition(definition)).keySet());
    }

    static List<JsonNode> elements(@Nullable JsonNode arrayJsonNode) {
        if (arrayJsonNode == null || !arrayJsonNode.isArray()) {
            return List.of();
        }

        List<JsonNode> elements = new ArrayList<>();

        for (JsonNode elementJsonNode : arrayJsonNode) {
            if (elementJsonNode.isObject()) {
                elements.add(elementJsonNode);
            }
        }

        return elements;
    }

    static String text(JsonNode jsonNode, String fieldName) {
        JsonNode fieldJsonNode = jsonNode.get(fieldName);

        return fieldJsonNode == null || !fieldJsonNode.isString() ? "" : fieldJsonNode.asString();
    }

    private static JsonNode readDefinition(String definition) {
        JsonNode definitionJsonNode;

        try {
            definitionJsonNode = JsonUtils.readTree(definition);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("definition could not be read", exception);
        }

        if (definitionJsonNode == null || !definitionJsonNode.isObject()) {
            throw new IllegalArgumentException("definition could not be read");
        }

        return definitionJsonNode;
    }

    private static WorkflowNode getNode(Map<String, WorkflowNode> nodesByName, String nodeName) {
        WorkflowNode workflowNode = nodesByName.get(nodeName);

        if (workflowNode == null) {
            throw new IllegalArgumentException(notFoundMessage(nodeName, nodesByName.keySet()));
        }

        return workflowNode;
    }

    private static Map<String, WorkflowNode> nodesByName(JsonNode definitionJsonNode) {
        Map<String, WorkflowNode> nodesByName = new LinkedHashMap<>();

        for (JsonNode triggerJsonNode : elements(definitionJsonNode.get("triggers"))) {
            addNode(nodesByName, WorkflowNodeKind.TRIGGER, text(triggerJsonNode, "name"), triggerJsonNode);
        }

        for (JsonNode taskJsonNode : elements(definitionJsonNode.get("tasks"))) {
            addNode(nodesByName, WorkflowNodeKind.TASK, text(taskJsonNode, "name"), taskJsonNode);
        }

        return nodesByName;
    }

    private static void addNode(
        Map<String, WorkflowNode> nodesByName, WorkflowNodeKind kind, String taskName, JsonNode nodeJsonNode) {

        String name = text(nodeJsonNode, "name");

        if (!name.isEmpty()) {
            nodesByName.putIfAbsent(name, new WorkflowNode(name, kind, taskName, nodeJsonNode));
        }

        JsonNode clusterElementsJsonNode = nodeJsonNode.get("clusterElements");

        if (clusterElementsJsonNode != null && clusterElementsJsonNode.isObject()) {
            for (Map.Entry<String, JsonNode> entry : clusterElementsJsonNode.properties()) {
                JsonNode valueJsonNode = entry.getValue();

                if (valueJsonNode.isObject()) {
                    addNode(nodesByName, WorkflowNodeKind.CLUSTER_ELEMENT, taskName, valueJsonNode);
                } else {
                    for (JsonNode elementJsonNode : elements(valueJsonNode)) {
                        addNode(nodesByName, WorkflowNodeKind.CLUSTER_ELEMENT, taskName, elementJsonNode);
                    }
                }
            }
        }

        for (NestedTaskGroup nestedTaskGroup : NestedTaskSlots.nestedTaskGroups(
            text(nodeJsonNode, "type"), nodeJsonNode.get("parameters"))) {

            for (JsonNode nestedTaskJsonNode : nestedTaskGroup.tasks()) {
                addNode(
                    nodesByName, WorkflowNodeKind.TASK, text(nestedTaskJsonNode, "name"), nestedTaskJsonNode);
            }
        }
    }

    private static String notFoundMessage(String nodeName, Collection<String> knownNames) {
        String closestName = null;
        int closestDistance = Integer.MAX_VALUE;

        for (String knownName : knownNames) {
            int distance = levenshteinDistance(nodeName, knownName);

            if (distance < closestDistance) {
                closestName = knownName;
                closestDistance = distance;
            }
        }

        if (closestName == null || closestDistance > MAX_SUGGESTION_DISTANCE) {
            return "node '" + nodeName + "' not found";
        }

        return "node '" + nodeName + "' not found; did you mean '" + closestName + "'?";
    }

    private static int levenshteinDistance(String first, String second) {
        int[] previousRow = new int[second.length() + 1];
        int[] currentRow = new int[second.length() + 1];

        for (int column = 0; column <= second.length(); column++) {
            previousRow[column] = column;
        }

        for (int row = 1; row <= first.length(); row++) {
            currentRow[0] = row;

            for (int column = 1; column <= second.length(); column++) {
                int substitutionCost = first.charAt(row - 1) == second.charAt(column - 1) ? 0 : 1;

                currentRow[column] = Math.min(
                    Math.min(currentRow[column - 1] + 1, previousRow[column] + 1),
                    previousRow[column - 1] + substitutionCost);
            }

            int[] swapRow = previousRow;

            previousRow = currentRow;
            currentRow = swapRow;
        }

        return previousRow[second.length()];
    }
}
