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
import java.util.function.Consumer;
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
        Map<String, WorkflowNodeLocation> locations = locations(readDefinition(definition));

        Map<String, JsonNode> foundNodes = new LinkedHashMap<>();

        for (String nodeName : nodeNames) {
            WorkflowNode workflowNode = getLocation(locations, nodeName)
                .workflowNode();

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
        return locateWithContainer(definitionJsonNode, nodeName)
            .workflowNode();
    }

    /**
     * Returns the named node of the given tree with the place that holds it.
     *
     * @param definitionJsonNode the parsed workflow definition
     * @param nodeName           the name of the trigger, task or cluster element
     * @return the node and where it sits
     * @throws IllegalArgumentException when the name matches no node
     */
    public static WorkflowNodeLocation locateWithContainer(JsonNode definitionJsonNode, String nodeName) {
        return getLocation(locations(definitionJsonNode), nodeName);
    }

    /**
     * Returns every trigger, task and cluster element of the given tree by name, in the order of {@link #names}.
     */
    public static Map<String, WorkflowNodeLocation> locations(JsonNode definitionJsonNode) {
        Map<String, WorkflowNodeLocation> locations = new LinkedHashMap<>();

        addTopLevelNodes(locations, WorkflowNodeKind.TRIGGER, definitionJsonNode.path("triggers"));
        addTopLevelNodes(locations, WorkflowNodeKind.TASK, definitionJsonNode.path("tasks"));

        return locations;
    }

    /**
     * Returns the given task and every node nested in it, in the order of {@link #names}. Unlike {@link #locations}, it
     * includes nodes without a name and nodes that share one.
     */
    public static List<WorkflowNode> nodesOf(JsonNode taskJsonNode) {
        List<WorkflowNode> workflowNodes = new ArrayList<>();
        String taskName = text(taskJsonNode, "name");

        forEachNode(
            new WorkflowNodeLocation(
                new WorkflowNode(taskName, WorkflowNodeKind.TASK, taskName, taskJsonNode), taskJsonNode, null, null,
                null),
            workflowNodeLocation -> workflowNodes.add(workflowNodeLocation.workflowNode()));

        return workflowNodes;
    }

    /**
     * Returns every trigger, task and cluster element name, depth first: a node, its cluster elements, then the tasks
     * nested in it.
     */
    public static List<String> names(String definition) {
        return List.copyOf(
            locations(readDefinition(definition)).keySet());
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

    private static WorkflowNodeLocation getLocation(Map<String, WorkflowNodeLocation> locations, String nodeName) {
        WorkflowNodeLocation workflowNodeLocation = locations.get(nodeName);

        if (workflowNodeLocation == null) {
            throw new IllegalArgumentException(notFoundMessage(nodeName, locations.keySet()));
        }

        return workflowNodeLocation;
    }

    private static void addTopLevelNodes(
        Map<String, WorkflowNodeLocation> locations, WorkflowNodeKind kind, JsonNode nodesJsonNode) {

        for (JsonNode nodeJsonNode : elements(nodesJsonNode)) {
            WorkflowNode workflowNode = new WorkflowNode(
                text(nodeJsonNode, "name"), kind, text(nodeJsonNode, "name"), nodeJsonNode);

            forEachNode(
                new WorkflowNodeLocation(workflowNode, nodesJsonNode, null, null, null),
                workflowNodeLocation -> addLocation(locations, workflowNodeLocation));
        }
    }

    private static void addLocation(
        Map<String, WorkflowNodeLocation> locations, WorkflowNodeLocation workflowNodeLocation) {

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        String name = workflowNode.name();

        if (!name.isEmpty()) {
            locations.putIfAbsent(name, workflowNodeLocation);
        }
    }

    private static void forEachNode(
        WorkflowNodeLocation workflowNodeLocation, Consumer<WorkflowNodeLocation> consumer) {

        consumer.accept(workflowNodeLocation);

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        forEachClusterElement(workflowNode, consumer);

        JsonNode nodeJsonNode = workflowNode.jsonNode();

        for (NestedTaskGroup nestedTaskGroup : NestedTaskSlots.nestedTaskGroups(
            text(nodeJsonNode, "type"), nodeJsonNode.get("parameters"))) {

            for (JsonNode nestedTaskJsonNode : nestedTaskGroup.tasks()) {
                String nestedTaskName = text(nestedTaskJsonNode, "name");

                WorkflowNode nestedWorkflowNode = new WorkflowNode(
                    nestedTaskName, WorkflowNodeKind.TASK, nestedTaskName, nestedTaskJsonNode);

                forEachNode(
                    new WorkflowNodeLocation(
                        nestedWorkflowNode, nestedTaskGroup.containerJsonNode(), nestedTaskGroup.key(), nodeJsonNode,
                        nestedTaskGroup.slotName()),
                    consumer);
            }
        }
    }

    private static void forEachClusterElement(WorkflowNode ownerNode, Consumer<WorkflowNodeLocation> consumer) {
        JsonNode ownerJsonNode = ownerNode.jsonNode();

        JsonNode clusterElementsJsonNode = ownerJsonNode.get("clusterElements");

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (Map.Entry<String, JsonNode> entry : clusterElementsJsonNode.properties()) {
            String slotName = entry.getKey();
            JsonNode valueJsonNode = entry.getValue();

            if (valueJsonNode.isObject()) {
                forEachNode(
                    new WorkflowNodeLocation(
                        clusterElementNode(ownerNode, valueJsonNode), clusterElementsJsonNode, slotName, ownerJsonNode,
                        slotName),
                    consumer);
            } else {
                for (JsonNode elementJsonNode : elements(valueJsonNode)) {
                    forEachNode(
                        new WorkflowNodeLocation(
                            clusterElementNode(ownerNode, elementJsonNode), valueJsonNode, null, ownerJsonNode,
                            slotName),
                        consumer);
                }
            }
        }
    }

    private static WorkflowNode clusterElementNode(WorkflowNode ownerNode, JsonNode elementJsonNode) {
        return new WorkflowNode(
            text(elementJsonNode, "name"), WorkflowNodeKind.CLUSTER_ELEMENT, ownerNode.taskName(), elementJsonNode);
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
