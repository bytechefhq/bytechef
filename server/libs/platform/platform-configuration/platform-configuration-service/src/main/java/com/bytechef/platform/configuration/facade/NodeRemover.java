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

import com.bytechef.platform.workflow.validator.outline.NestedTaskSlot;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import com.bytechef.platform.workflow.validator.outline.WorkflowNode;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeKind;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeLocation;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Removes nodes from a workflow definition the way the workflow editor does. One instance serves one edit.
 *
 * @author Ivica Cardic
 */
final class NodeRemover {

    static final List<String> ROUTING_PARAMETERS = List.of("startNode", "transitions");

    private static final String BRANCHES = "branches";
    private static final String NODES = "nodes";
    private static final String PARAMETERS = "parameters";
    private static final String SPRING_AGENT = "springAgent";
    private static final String START_NODE = "startNode";
    private static final String TRANSITIONS = "transitions";

    private static final Pattern EXPRESSION_PATTERN = Pattern.compile("\\$\\{([^}]*)}");

    private final JsonNode definitionJsonNode;
    private final Map<String, String> removedStartNodes = new LinkedHashMap<>();

    NodeRemover(JsonNode definitionJsonNode) {
        this.definitionJsonNode = definitionJsonNode;
    }

    /**
     * Removes the node with everything nested in it.
     *
     * @return the name of the node that held it, or {@code null} for a node of the top level
     */
    @Nullable
    String remove(String nodeName) {
        WorkflowNodeLocation workflowNodeLocation = WorkflowNodes.locateWithContainer(definitionJsonNode, nodeName);

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        if (workflowNode.kind() == WorkflowNodeKind.TRIGGER) {
            throw new IllegalArgumentException(
                "'" + nodeName + "' is a trigger; send the whole definition to change it");
        }

        JsonNode ownerJsonNode = workflowNodeLocation.ownerJsonNode();

        if (ownerJsonNode == null) {
            removeFromContainer(workflowNodeLocation);

            return null;
        }

        String ownerName = getText(ownerJsonNode, "name");

        if (workflowNode.kind() == WorkflowNodeKind.TASK) {
            if (nodeName.equals(getStartNodeName(ownerJsonNode))) {
                removedStartNodes.putIfAbsent(ownerName, nodeName);
            }

            removeFromContainer(workflowNodeLocation);
            removeEmptySingleTaskSlot(ownerJsonNode, workflowNodeLocation.slotName());

            if (isGraph(ownerJsonNode)) {
                ObjectNode parametersObjectNode = (ObjectNode) ownerJsonNode.path(PARAMETERS);

                removeStartNode(parametersObjectNode, nodeName);
                removeTransitions(parametersObjectNode, nodeName);
            }
        } else {
            removeFromContainer(workflowNodeLocation);

            if (isOfType(ownerJsonNode, SPRING_AGENT) &&
                ownerJsonNode.path(PARAMETERS) instanceof ObjectNode parametersObjectNode) {

                removeStartNode(parametersObjectNode, nodeName);
                removeRoutes(parametersObjectNode, BRANCHES, nodeName);
                removeTransitions(parametersObjectNode, nodeName);
            }
        }

        return ownerName;
    }

    /**
     * Makes the first node of a graph its start node before another node is put in front of it. When the start node was
     * removed, the node in front becomes the start instead.
     */
    void keepStartNode(ObjectNode graphObjectNode) {
        ObjectNode parametersObjectNode = (ObjectNode) graphObjectNode.path(PARAMETERS);

        String startNodeName = getStartNodeName(graphObjectNode);

        if (!startNodeName.isEmpty() && !removedStartNodes.containsKey(getText(graphObjectNode, "name"))) {
            parametersObjectNode.put(START_NODE, startNodeName);
        }
    }

    /**
     * Fits the routing a replaced graph keeps to its nodes: removes the start node and transitions that name a node it
     * no longer holds, and names the start node when another node is first now. Routing parameters that the replacement
     * brings itself stay as they are.
     */
    void updateRouting(
        JsonNode previousGraphJsonNode, JsonNode graphJsonNode, List<String> givenRoutingParameters) {

        if (!(graphJsonNode.path(PARAMETERS) instanceof ObjectNode parametersObjectNode)) {
            return;
        }

        List<String> nodeNames = getNodeNames(parametersObjectNode);
        String previousStartNodeName = getStartNodeName(previousGraphJsonNode);

        for (String previousNodeName : getNodeNames(previousGraphJsonNode.path(PARAMETERS))) {
            if (nodeNames.contains(previousNodeName)) {
                continue;
            }

            if (previousNodeName.equals(previousStartNodeName)) {
                removedStartNodes.putIfAbsent(getText(graphJsonNode, "name"), previousNodeName);
            }

            if (!givenRoutingParameters.contains(START_NODE)) {
                removeStartNode(parametersObjectNode, previousNodeName);
            }

            if (!givenRoutingParameters.contains(TRANSITIONS)) {
                removeTransitions(parametersObjectNode, previousNodeName);
            }
        }

        if (!givenRoutingParameters.contains(START_NODE) && nodeNames.contains(previousStartNodeName) &&
            !previousStartNodeName.equals(getStartNodeName(graphJsonNode))) {

            if (givenRoutingParameters.contains(TRANSITIONS)) {
                removedStartNodes.putIfAbsent(getText(graphJsonNode, "name"), previousStartNodeName);
            } else {
                parametersObjectNode.put(START_NODE, previousStartNodeName);
            }
        }
    }

    /**
     * Drops the fork-join branches that held tasks in the previous definition and hold none now.
     *
     * @return a warning for each dropped branch
     */
    List<String> dropEmptiedBranches(JsonNode previousDefinitionJsonNode) {
        Map<String, WorkflowNodeLocation> previousLocations = WorkflowNodes.locations(previousDefinitionJsonNode);
        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionJsonNode);
        List<String> warnings = new ArrayList<>();

        for (Map.Entry<String, WorkflowNodeLocation> entry : locations.entrySet()) {
            WorkflowNodeLocation previousLocation = previousLocations.get(entry.getKey());
            JsonNode nodeJsonNode = getJsonNode(entry.getValue());

            if (previousLocation == null || !isOfType(nodeJsonNode, "fork-join") ||
                !(getParameter(nodeJsonNode, BRANCHES) instanceof ArrayNode branchesArrayNode)) {

                continue;
            }

            List<Integer> emptiedIndexes = getEmptiedIndexes(
                getParameter(getJsonNode(previousLocation), BRANCHES), branchesArrayNode);

            for (Integer index : emptiedIndexes) {
                warnings.add(entry.getKey() + ": branch " + index + " became empty and was dropped");
            }

            for (Integer index : emptiedIndexes.reversed()) {
                branchesArrayNode.remove((int) index);
            }
        }

        return warnings;
    }

    /**
     * Returns a warning for each graph that lost its start node and was not given another one.
     */
    List<String> getStartNodeWarnings() {
        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionJsonNode);
        List<String> warnings = new ArrayList<>();

        for (Map.Entry<String, String> entry : removedStartNodes.entrySet()) {
            WorkflowNodeLocation workflowNodeLocation = locations.get(entry.getKey());

            if (workflowNodeLocation == null) {
                continue;
            }

            JsonNode graphJsonNode = getJsonNode(workflowNodeLocation);

            String configuredName = getText(graphJsonNode.path(PARAMETERS), START_NODE);
            String startNodeName = getStartNodeName(graphJsonNode);

            if (configuredName.isBlank() && !startNodeName.isEmpty() && !startNodeName.equals(entry.getValue())) {
                warnings.add(
                    entry.getKey() + ": '" + entry.getValue() + "' was its start node; it now starts at '" +
                        startNodeName + "'");
            }
        }

        return warnings;
    }

    /**
     * Returns a warning for each workflow output that uses a removed node.
     */
    List<String> getOutputWarnings(Collection<String> removedNames) {
        List<String> warnings = new ArrayList<>();

        for (JsonNode outputJsonNode : definitionJsonNode.path("outputs")) {
            List<String> expressions = new ArrayList<>();

            addExpressions(outputJsonNode.path("value"), expressions);

            for (String removedName : removedNames) {
                Pattern pattern = Pattern.compile("(?<![\\w.'\"])" + Pattern.quote(removedName) + "(?!\\w)");

                if (expressions.stream()
                    .map(pattern::matcher)
                    .anyMatch(Matcher::find)) {

                    warnings.add(
                        "outputs: '" + getText(outputJsonNode, "name") + "' uses '" + removedName +
                            "', which was removed");
                }
            }
        }

        return warnings;
    }

    static boolean isGraph(JsonNode nodeJsonNode) {
        return isOfType(nodeJsonNode, "graph");
    }

    /**
     * Returns whether the node starts the graph or a transition may lead to it.
     */
    static boolean isReachable(JsonNode graphJsonNode, String nodeName) {
        if (nodeName.equals(getStartNodeName(graphJsonNode))) {
            return true;
        }

        for (JsonNode transitionJsonNode : getParameter(graphJsonNode, TRANSITIONS)) {
            String targetName = getText(transitionJsonNode, "to");

            if (targetName.equals(nodeName) || targetName.startsWith("=") || targetName.contains("${")) {
                return true;
            }
        }

        return false;
    }

    private static List<String> getNodeNames(JsonNode parametersJsonNode) {
        return parametersJsonNode.path(NODES)
            .valueStream()
            .map(nodeJsonNode -> getText(nodeJsonNode, "name"))
            .toList();
    }

    private static void addExpressions(JsonNode valueJsonNode, List<String> expressions) {
        if (valueJsonNode.isString()) {
            String value = valueJsonNode.asString();

            if (value.startsWith("=")) {
                expressions.add(value);
            } else {
                Matcher matcher = EXPRESSION_PATTERN.matcher(value);

                while (matcher.find()) {
                    expressions.add(matcher.group(1));
                }
            }

            return;
        }

        for (JsonNode childJsonNode : valueJsonNode) {
            addExpressions(childJsonNode, expressions);
        }
    }

    private static List<Integer> getEmptiedIndexes(JsonNode previousBranchesJsonNode, JsonNode branchesJsonNode) {
        List<Integer> emptiedIndexes = new ArrayList<>();

        for (int index = 0; index < branchesJsonNode.size(); index++) {
            JsonNode branchJsonNode = branchesJsonNode.get(index);
            JsonNode previousBranchJsonNode = previousBranchesJsonNode.path(index);

            if (branchJsonNode.isArray() && branchJsonNode.isEmpty() && !previousBranchJsonNode.isEmpty()) {
                emptiedIndexes.add(index);
            }
        }

        return emptiedIndexes;
    }

    private static JsonNode getParameter(JsonNode nodeJsonNode, String name) {
        return nodeJsonNode.path(PARAMETERS)
            .path(name);
    }

    private static JsonNode getJsonNode(WorkflowNodeLocation workflowNodeLocation) {
        return workflowNodeLocation.workflowNode()
            .jsonNode();
    }

    private static String getStartNodeName(JsonNode nodeJsonNode) {
        if (!isGraph(nodeJsonNode)) {
            return "";
        }

        JsonNode parametersJsonNode = nodeJsonNode.path(PARAMETERS);

        String startNodeName = getText(parametersJsonNode, START_NODE);

        if (!startNodeName.isBlank()) {
            return startNodeName;
        }

        JsonNode firstNodeJsonNode = parametersJsonNode.path(NODES)
            .path(0);

        return getText(firstNodeJsonNode, "name");
    }

    private static String getText(JsonNode jsonNode, String fieldName) {
        JsonNode fieldJsonNode = jsonNode.path(fieldName);

        return fieldJsonNode.isString() ? fieldJsonNode.asString() : "";
    }

    private static boolean isOfType(JsonNode nodeJsonNode, String componentName) {
        String type = getText(nodeJsonNode, "type");

        return type.equals(componentName) || type.startsWith(componentName + "/");
    }

    private static void removeElement(ArrayNode arrayNode, JsonNode elementJsonNode) {
        for (int index = 0; index < arrayNode.size(); index++) {
            if (arrayNode.get(index) == elementJsonNode) {
                arrayNode.remove(index);

                return;
            }
        }
    }

    private static void removeEmptySingleTaskSlot(JsonNode ownerJsonNode, @Nullable String slotName) {
        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(getText(ownerJsonNode, "type"))) {
            boolean singleTask = nestedTaskSlot.shape() == NestedTaskSlotShape.SINGLE_TASK;

            JsonNode slotJsonNode = getParameter(ownerJsonNode, nestedTaskSlot.name());

            if (singleTask && slotJsonNode.isEmpty() && nestedTaskSlot.name()
                .equals(slotName)) {

                ((ObjectNode) ownerJsonNode.path(PARAMETERS)).remove(slotName);
            }
        }
    }

    private static void removeFromContainer(WorkflowNodeLocation workflowNodeLocation) {
        JsonNode containerJsonNode = workflowNodeLocation.containerJsonNode();

        if (containerJsonNode instanceof ArrayNode arrayNode) {
            removeElement(arrayNode, getJsonNode(workflowNodeLocation));
        } else {
            ((ObjectNode) containerJsonNode).remove(workflowNodeLocation.key());
        }
    }

    private static void removeStartNode(ObjectNode parametersObjectNode, String nodeName) {
        if (nodeName.equals(getText(parametersObjectNode, START_NODE))) {
            parametersObjectNode.remove(START_NODE);
        }
    }

    private static void removeTransitions(ObjectNode parametersObjectNode, String nodeName) {
        removeRoutes(parametersObjectNode, TRANSITIONS, nodeName);
    }

    private static void removeRoutes(ObjectNode parametersObjectNode, String parameterName, String nodeName) {
        if (parametersObjectNode.path(parameterName) instanceof ArrayNode routesArrayNode) {
            for (int index = routesArrayNode.size() - 1; index >= 0; index--) {
                JsonNode routeJsonNode = routesArrayNode.get(index);

                if (nodeName.equals(getText(routeJsonNode, "from")) ||
                    nodeName.equals(getText(routeJsonNode, "to"))) {

                    routesArrayNode.remove(index);
                }
            }
        }
    }
}
