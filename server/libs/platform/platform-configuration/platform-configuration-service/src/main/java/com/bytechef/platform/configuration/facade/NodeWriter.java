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

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.TaskPosition;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlot;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import com.bytechef.platform.workflow.validator.outline.WorkflowNode;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeKind;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeLocation;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Replaces and adds tasks and cluster elements in a workflow definition. One instance serves one edit.
 *
 * @author Ivica Cardic
 */
final class NodeWriter {

    private static final Logger log = LoggerFactory.getLogger(NodeWriter.class);

    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String LABEL = "label";
    private static final String METADATA = "metadata";
    private static final String NAME = "name";
    private static final String NODE_POSITION = "nodePosition";
    private static final String PARAMETERS = "parameters";
    private static final String TYPE = "type";

    private final ClusterElementPlacement clusterElementPlacement;
    private final ComponentDefinitionService componentDefinitionService;
    private final ObjectNode definitionObjectNode;
    private final NodeNames nodeNames;
    private final NodeRemover nodeRemover;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TaskPlacement taskPlacement;

    NodeWriter(
        ObjectNode definitionObjectNode, NodeNames nodeNames, NodeRemover nodeRemover,
        ComponentDefinitionService componentDefinitionService,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService) {

        this.clusterElementPlacement = new ClusterElementPlacement(componentDefinitionService);
        this.componentDefinitionService = componentDefinitionService;
        this.definitionObjectNode = definitionObjectNode;
        this.nodeNames = nodeNames;
        this.nodeRemover = nodeRemover;
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.taskPlacement = new TaskPlacement(definitionObjectNode, nodeRemover);
    }

    /**
     * Replaces the task of the same name, or adds the task when there is none.
     *
     * @return the nodes the given task brought, the task first
     */
    List<WorkflowNode> putTask(ObjectNode taskObjectNode, @Nullable TaskPosition taskPosition) {
        removeNullFields(taskObjectNode);
        checkNodes(taskObjectNode, WorkflowNodeKind.TASK);

        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionObjectNode);

        String name = getText(taskObjectNode, NAME);

        WorkflowNodeLocation workflowNodeLocation = locations.get(name);

        if (workflowNodeLocation == null) {
            return add(taskObjectNode, taskPosition);
        }

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        if (workflowNode.kind() == WorkflowNodeKind.TRIGGER) {
            throw new IllegalArgumentException("'" + name + "' is a trigger, not a task");
        }

        if (workflowNode.kind() == WorkflowNodeKind.CLUSTER_ELEMENT) {
            throw new IllegalArgumentException(
                "'" + name + "' is a cluster element, not a task; use PUT_CLUSTER_ELEMENT");
        }

        if (taskPosition != null) {
            throw new IllegalArgumentException(
                "'" + name + "' already exists; a replaced task keeps its place, so leave out position");
        }

        return replace((ObjectNode) workflowNode.jsonNode(), taskObjectNode, WorkflowNodeKind.TASK);
    }

    /**
     * Replaces the cluster element of the same name, or adds the element to the slot when there is none.
     *
     * @return the nodes the given element brought, the element first
     */
    List<WorkflowNode> putClusterElement(String ownerName, String slotName, ObjectNode elementObjectNode) {
        removeNullFields(elementObjectNode);
        checkNodes(elementObjectNode, WorkflowNodeKind.CLUSTER_ELEMENT);

        WorkflowNode ownerNode = WorkflowNodes.locate(definitionObjectNode, ownerName);

        ClusterElementType clusterElementType = clusterElementPlacement.getClusterElementType(ownerNode, slotName);
        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionObjectNode);
        String name = getText(elementObjectNode, NAME);

        WorkflowNodeLocation workflowNodeLocation = locations.get(name);

        if (workflowNodeLocation == null) {
            clusterElementPlacement.checkFree(ownerNode, clusterElementType);

            prepareNewNodes(elementObjectNode, WorkflowNodeKind.CLUSTER_ELEMENT);

            clusterElementPlacement.insert(ownerNode, clusterElementType, elementObjectNode);

            return WorkflowNodes.nodesOf(elementObjectNode, WorkflowNodeKind.CLUSTER_ELEMENT);
        }

        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        if (workflowNode.kind() == WorkflowNodeKind.TRIGGER) {
            throw new IllegalArgumentException("'" + name + "' is a trigger, not a cluster element");
        }

        if (workflowNode.kind() == WorkflowNodeKind.TASK) {
            throw new IllegalArgumentException("'" + name + "' is a task, not a cluster element; use PUT_TASK");
        }

        JsonNode currentOwnerJsonNode = workflowNodeLocation.ownerJsonNode();

        if (currentOwnerJsonNode != ownerNode.jsonNode() || !slotName.equals(workflowNodeLocation.slotName())) {
            throw new IllegalArgumentException(
                "'" + name + "' is in '" + workflowNodeLocation.slotName() + "' of '" +
                    getText(currentOwnerJsonNode, NAME) + "'; to move it, remove it first");
        }

        return replace(
            (ObjectNode) workflowNode.jsonNode(), elementObjectNode, WorkflowNodeKind.CLUSTER_ELEMENT);
    }

    /**
     * Returns a warning for each of the named graph nodes that no transition leads to.
     */
    static List<String> getUnreachableNodeWarnings(
        Map<String, WorkflowNodeLocation> locations, Collection<String> nodeNames) {

        List<String> warnings = new ArrayList<>();

        for (String nodeName : nodeNames) {
            WorkflowNodeLocation workflowNodeLocation = locations.get(nodeName);

            if (workflowNodeLocation == null) {
                continue;
            }

            JsonNode ownerJsonNode = workflowNodeLocation.ownerJsonNode();

            if (ownerJsonNode != null && NodeRemover.isGraph(ownerJsonNode) &&
                !NodeRemover.isReachable(ownerJsonNode, nodeName)) {

                warnings.add(
                    getText(ownerJsonNode, NAME) + ": no transition leads to '" + nodeName +
                        "'; set 'transitions'");
            }
        }

        return warnings;
    }

    private List<WorkflowNode> add(ObjectNode taskObjectNode, @Nullable TaskPosition taskPosition) {
        prepareNewNodes(taskObjectNode, WorkflowNodeKind.TASK);

        taskPlacement.insert(taskObjectNode, taskPosition);

        return WorkflowNodes.nodesOf(taskObjectNode, WorkflowNodeKind.TASK);
    }

    private void prepareNewNodes(ObjectNode nodeObjectNode, WorkflowNodeKind workflowNodeKind) {
        List<WorkflowNode> workflowNodes = WorkflowNodes.nodesOf(nodeObjectNode, workflowNodeKind);

        nameNodes(workflowNodes);
        completeNodes(workflowNodes);
    }

    private List<WorkflowNode> replace(
        ObjectNode previousObjectNode, ObjectNode nodeObjectNode, WorkflowNodeKind workflowNodeKind) {

        List<WorkflowNode> previousNodes = WorkflowNodes.nodesOf(previousObjectNode, workflowNodeKind);
        List<WorkflowNode> givenNodes = WorkflowNodes.nodesOf(nodeObjectNode, workflowNodeKind);

        List<Replacement> replacements = getReplacements(previousNodes, givenNodes);

        for (Replacement replacement : replacements) {
            if (replacement.sameType()) {
                keepFields(replacement.previousObjectNode(), replacement.objectNode());
            } else {
                keepFieldsOfOtherType(replacement);
            }
        }

        List<WorkflowNode> remainingNodes = WorkflowNodes.nodesOf(nodeObjectNode, workflowNodeKind);

        checkTypeChanges(replacements, getNames(remainingNodes));

        nodeNames.free(getNames(previousNodes));

        Set<JsonNode> givenJsonNodes = Collections.newSetFromMap(new IdentityHashMap<>());

        for (WorkflowNode givenNode : givenNodes) {
            givenJsonNodes.add(givenNode.jsonNode());
        }

        for (WorkflowNode remainingNode : remainingNodes) {
            String remainingName = remainingNode.name();

            if (!givenJsonNodes.contains(remainingNode.jsonNode()) && !remainingName.isEmpty()) {
                nodeNames.add(remainingName);
            }
        }

        nameNodes(givenNodes);

        Set<JsonNode> keptJsonNodes = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Replacement replacement : replacements) {
            if (replacement.sameType()) {
                keptJsonNodes.add(replacement.objectNode());
            }
        }

        completeNodes(
            givenNodes.stream()
                .filter(givenNode -> !keptJsonNodes.contains(givenNode.jsonNode()))
                .toList());

        for (Replacement replacement : replacements) {
            if (replacement.sameType() && NodeRemover.isGraph(replacement.objectNode())) {
                nodeRemover.updateRouting(
                    replacement.previousObjectNode(), replacement.objectNode(), replacement.givenRoutingParameters());
            }
        }

        writeFields(nodeObjectNode, previousObjectNode);

        return WorkflowNodes.nodesOf(previousObjectNode, workflowNodeKind)
            .stream()
            .filter(
                workflowNode -> workflowNode.jsonNode() == previousObjectNode ||
                    givenJsonNodes.contains(workflowNode.jsonNode()))
            .toList();
    }

    private static List<Replacement> getReplacements(List<WorkflowNode> previousNodes, List<WorkflowNode> givenNodes) {
        List<Replacement> replacements = new ArrayList<>();

        for (WorkflowNode givenNode : givenNodes) {
            String givenName = givenNode.name();

            if (givenName.isBlank()) {
                continue;
            }

            for (WorkflowNode previousNode : previousNodes) {
                if (givenName.equals(previousNode.name()) && givenNode.kind() == previousNode.kind()) {
                    ObjectNode givenObjectNode = (ObjectNode) givenNode.jsonNode();
                    ObjectNode previousObjectNode = (ObjectNode) previousNode.jsonNode();

                    JsonNode parametersJsonNode = givenObjectNode.path(PARAMETERS);

                    replacements.add(
                        new Replacement(
                            previousObjectNode, givenObjectNode, givenNode.kind(),
                            getText(previousObjectNode, TYPE).equals(getText(givenObjectNode, TYPE)),
                            NodeRemover.ROUTING_PARAMETERS.stream()
                                .filter(parametersJsonNode::has)
                                .toList()));

                    break;
                }
            }
        }

        return replacements;
    }

    private static void checkTypeChanges(List<Replacement> replacements, Set<String> remainingNames) {
        for (Replacement replacement : replacements) {
            if (replacement.sameType()) {
                continue;
            }

            Set<String> droppedNames = getNames(
                WorkflowNodes.nodesOf(replacement.previousObjectNode(), replacement.workflowNodeKind()));

            droppedNames.removeAll(remainingNames);

            if (!droppedNames.isEmpty()) {
                throw new IllegalArgumentException(
                    "changing the type of '" + getText(replacement.objectNode(), NAME) + "' would drop " +
                        droppedNames.stream()
                            .map(droppedName -> "'" + droppedName + "'")
                            .collect(Collectors.joining(", "))
                        +
                        "; remove them first");
            }
        }
    }

    private static void keepFields(ObjectNode previousObjectNode, ObjectNode taskObjectNode) {
        for (Map.Entry<String, JsonNode> entry : previousObjectNode.properties()) {
            if (!taskObjectNode.has(entry.getKey())) {
                taskObjectNode.set(entry.getKey(), entry.getValue());
            }
        }

        keepClusterElements(previousObjectNode, taskObjectNode, slotName -> true);

        JsonNode previousParametersJsonNode = previousObjectNode.path(PARAMETERS);
        JsonNode parametersJsonNode = taskObjectNode.path(PARAMETERS);

        if (parametersJsonNode == previousParametersJsonNode ||
            !(parametersJsonNode instanceof ObjectNode parametersObjectNode)) {

            return;
        }

        List<String> keptNames = new ArrayList<>();

        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(getText(taskObjectNode, TYPE))) {
            keptNames.add(nestedTaskSlot.name());
        }

        if (NodeRemover.isGraph(taskObjectNode)) {
            keptNames.addAll(NodeRemover.ROUTING_PARAMETERS);
        }

        for (String keptName : keptNames) {
            JsonNode previousJsonNode = previousParametersJsonNode.get(keptName);

            if (previousJsonNode != null && !parametersObjectNode.has(keptName)) {
                parametersObjectNode.set(keptName, previousJsonNode);
            }
        }
    }

    private void keepFieldsOfOtherType(Replacement replacement) {
        ObjectNode previousObjectNode = replacement.previousObjectNode();
        ObjectNode taskObjectNode = replacement.objectNode();

        for (String keptName : List.of(LABEL, "description")) {
            JsonNode previousJsonNode = previousObjectNode.get(keptName);

            if (previousJsonNode != null && !taskObjectNode.has(keptName) &&
                !(keptName.equals(LABEL) && hasDefaultLabel(replacement))) {

                taskObjectNode.set(keptName, previousJsonNode);
            }
        }

        if (isSameComponent(getText(previousObjectNode, TYPE), getText(taskObjectNode, TYPE))) {
            String name = getText(taskObjectNode, NAME);

            WorkflowNode workflowNode = new WorkflowNode(name, replacement.workflowNodeKind(), name, taskObjectNode);

            keepClusterElements(
                previousObjectNode, taskObjectNode,
                slotName -> clusterElementPlacement.hasSlot(workflowNode, slotName));
        }

        JsonNode nodePositionJsonNode = previousObjectNode.path(METADATA)
            .path("ui")
            .path(NODE_POSITION);

        if (nodePositionJsonNode.isObject() && !taskObjectNode.has(METADATA)) {
            taskObjectNode.putObject(METADATA)
                .putObject("ui")
                .set(NODE_POSITION, nodePositionJsonNode);
        }
    }

    private boolean hasDefaultLabel(Replacement replacement) {
        ObjectNode previousObjectNode = replacement.previousObjectNode();

        String previousName = getText(previousObjectNode, NAME);

        String title = getTitle(
            new WorkflowNode(previousName, replacement.workflowNodeKind(), previousName, previousObjectNode));

        return getText(previousObjectNode, LABEL).equals(title);
    }

    private static void keepClusterElements(
        ObjectNode previousObjectNode, ObjectNode taskObjectNode, Predicate<String> slotNamePredicate) {

        if (!(previousObjectNode.get(CLUSTER_ELEMENTS) instanceof ObjectNode previousClusterElementsObjectNode)) {
            return;
        }

        ObjectNode clusterElementsObjectNode =
            taskObjectNode.get(CLUSTER_ELEMENTS) instanceof ObjectNode givenObjectNode
                ? givenObjectNode : taskObjectNode.putObject(CLUSTER_ELEMENTS);

        for (Map.Entry<String, JsonNode> entry : previousClusterElementsObjectNode.properties()) {
            String slotName = entry.getKey();

            if (!clusterElementsObjectNode.hasNonNull(slotName) && slotNamePredicate.test(slotName)) {
                clusterElementsObjectNode.set(entry.getKey(), entry.getValue());
            }
        }
    }

    private static boolean isSameComponent(String previousType, String type) {
        String[] previousItems = previousType.split("/");
        String[] items = type.split("/");

        return previousItems.length > 1 && items.length > 1 && previousItems[0].equals(items[0]) &&
            previousItems[1].equals(items[1]);
    }

    private static void writeFields(ObjectNode sourceObjectNode, ObjectNode targetObjectNode) {
        List<String> fieldNames = List.copyOf(targetObjectNode.propertyNames());

        for (String fieldName : fieldNames) {
            if (!sourceObjectNode.has(fieldName)) {
                targetObjectNode.remove(fieldName);
            }
        }

        targetObjectNode.setAll(sourceObjectNode);
    }

    private void nameNodes(List<WorkflowNode> workflowNodes) {
        for (WorkflowNode workflowNode : workflowNodes) {
            String name = workflowNode.name();

            if (!name.isBlank()) {
                nodeNames.add(name);
            }
        }

        for (WorkflowNode workflowNode : workflowNodes) {
            String name = workflowNode.name();

            if (name.isBlank()) {
                ObjectNode nodeObjectNode = (ObjectNode) workflowNode.jsonNode();

                String type = getText(nodeObjectNode, TYPE);

                String nextName = nodeNames.next(type.split("/")[0]);

                nodeNames.add(nextName);
                nodeObjectNode.put(NAME, nextName);
            }
        }
    }

    private void completeNodes(List<WorkflowNode> workflowNodes) {
        for (WorkflowNode workflowNode : workflowNodes) {
            ObjectNode nodeObjectNode = (ObjectNode) workflowNode.jsonNode();

            if (!nodeObjectNode.has(LABEL)) {
                String title = getTitle(workflowNode);

                if (title != null) {
                    nodeObjectNode.put(LABEL, title);
                }
            }

            if (workflowNode.kind() == WorkflowNodeKind.TASK) {
                addEmptySlots(nodeObjectNode);
            }
        }
    }

    private static void addEmptySlots(ObjectNode taskObjectNode) {
        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(getText(taskObjectNode, TYPE))) {
            if (nestedTaskSlot.shape() == NestedTaskSlotShape.SINGLE_TASK) {
                continue;
            }

            if (!taskObjectNode.has(PARAMETERS)) {
                taskObjectNode.putObject(PARAMETERS);
            }

            ObjectNode parametersObjectNode = (ObjectNode) taskObjectNode.get(PARAMETERS);

            if (!parametersObjectNode.has(nestedTaskSlot.name())) {
                parametersObjectNode.putArray(nestedTaskSlot.name());
            }
        }
    }

    private @Nullable String getTitle(WorkflowNode workflowNode) {
        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(getText(workflowNode.jsonNode(), TYPE));

            if (workflowNode.kind() == WorkflowNodeKind.TASK && workflowNodeType.operation() == null) {
                TaskDispatcherDefinition taskDispatcherDefinition =
                    taskDispatcherDefinitionService.getTaskDispatcherDefinition(
                        workflowNodeType.name(), workflowNodeType.version());

                return taskDispatcherDefinition.getTitle();
            }

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            return componentDefinition.getTitle();
        } catch (RuntimeException exception) {
            log.warn("Cannot read the title of node '{}'", workflowNode.name(), exception);

            return null;
        }
    }

    private static void checkNodes(ObjectNode nodeObjectNode, WorkflowNodeKind workflowNodeKind) {
        String fieldName = workflowNodeKind == WorkflowNodeKind.TASK ? "task" : "element";

        checkNode(nodeObjectNode, workflowNodeKind, "the " + fieldName, fieldName);

        String name = getText(nodeObjectNode, NAME);

        String nodeDescription = name.isBlank() ? "the " + fieldName : "'" + name + "'";
        List<WorkflowNode> workflowNodes = WorkflowNodes.nodesOf(nodeObjectNode, workflowNodeKind);

        for (WorkflowNode workflowNode : workflowNodes.subList(1, workflowNodes.size())) {
            String description = "a node nested in " + nodeDescription;

            checkNode((ObjectNode) workflowNode.jsonNode(), workflowNode.kind(), description, description);
        }
    }

    private static void checkNode(
        ObjectNode nodeObjectNode, WorkflowNodeKind workflowNodeKind, String namelessDescription,
        String typelessDescription) {

        String name = getText(nodeObjectNode, NAME);

        String description = name.isBlank() ? namelessDescription : "'" + name + "'";
        JsonNode nameJsonNode = nodeObjectNode.path(NAME);
        String type = getText(nodeObjectNode, TYPE);

        if (type.isBlank()) {
            throw new IllegalArgumentException(
                (!typelessDescription.equals(namelessDescription) || name.isBlank() ? typelessDescription : description)
                    +
                    " needs type");
        }

        if (!nameJsonNode.isString() && !nameJsonNode.isMissingNode() && !nameJsonNode.isNull()) {
            throw new IllegalArgumentException("the name of " + description + " must be text");
        }

        checkClusterElements(nodeObjectNode, description);

        JsonNode parametersJsonNode = nodeObjectNode.path(PARAMETERS);

        if (parametersJsonNode.isNull()) {
            nodeObjectNode.remove(PARAMETERS);
        } else if (parametersJsonNode instanceof ObjectNode parametersObjectNode) {
            if (workflowNodeKind == WorkflowNodeKind.TASK) {
                checkSlots(parametersObjectNode, type, description);
            }
        } else if (!parametersJsonNode.isMissingNode()) {
            throw new IllegalArgumentException("parameters of " + description + " must be an object");
        }
    }

    private static void checkClusterElements(ObjectNode nodeObjectNode, String description) {
        JsonNode clusterElementsJsonNode = nodeObjectNode.path(CLUSTER_ELEMENTS);

        if (clusterElementsJsonNode.isMissingNode() || clusterElementsJsonNode.isNull()) {
            return;
        }

        boolean valid = clusterElementsJsonNode.isObject() && clusterElementsJsonNode.valueStream()
            .allMatch(
                slotJsonNode -> slotJsonNode.isNull() || slotJsonNode.isObject() || isListOfObjects(slotJsonNode));

        if (!valid) {
            throw new IllegalArgumentException(
                CLUSTER_ELEMENTS + " of " + description + " takes a cluster element or a list of them by slot");
        }
    }

    private static void checkSlots(ObjectNode parametersObjectNode, String type, String description) {
        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(type)) {
            String slotName = nestedTaskSlot.name();

            JsonNode slotJsonNode = parametersObjectNode.path(slotName);

            if (slotJsonNode.isNull()) {
                parametersObjectNode.remove(slotName);
            } else if (!slotJsonNode.isMissingNode()) {
                String expected = switch (nestedTaskSlot.shape()) {
                    case TASK_ARRAY -> isListOfObjects(slotJsonNode) ? null : "a list of tasks";
                    case TASK_OR_TASK_ARRAY ->
                        slotJsonNode.isObject() || isListOfObjects(slotJsonNode) ? null : "a list of tasks";
                    case SINGLE_TASK -> slotJsonNode.isObject() ? null : "one task";
                    case CASE_TASK_ARRAYS -> isListOfCases(slotJsonNode) ? null : "a list of cases with key and tasks";
                    case BRANCH_TASK_ARRAYS -> isListOfLists(slotJsonNode) ? null : "a list of task lists";
                };

                if (expected != null) {
                    throw new IllegalArgumentException(
                        "'" + slotName + "' of " + description + " takes " + expected);
                }
            }
        }
    }

    private static boolean isListOfObjects(JsonNode jsonNode) {
        return jsonNode.isArray() && jsonNode.valueStream()
            .allMatch(JsonNode::isObject);
    }

    private static boolean isListOfLists(JsonNode jsonNode) {
        return jsonNode.isArray() && jsonNode.valueStream()
            .allMatch(NodeWriter::isListOfObjects);
    }

    private static boolean isListOfCases(JsonNode jsonNode) {
        return isListOfObjects(jsonNode) && jsonNode.valueStream()
            .allMatch(caseJsonNode -> caseJsonNode.hasNonNull("key") &&
                (!caseJsonNode.has("tasks") || isListOfObjects(caseJsonNode.path("tasks"))));
    }

    private static void removeNullFields(ObjectNode objectNode) {
        List<String> fieldNames = List.copyOf(objectNode.propertyNames());

        for (String fieldName : fieldNames) {
            JsonNode fieldJsonNode = objectNode.get(fieldName);

            if (fieldJsonNode.isNull()) {
                objectNode.remove(fieldName);
            }
        }
    }

    private static Set<String> getNames(List<WorkflowNode> workflowNodes) {
        return workflowNodes.stream()
            .map(WorkflowNode::name)
            .filter(name -> !name.isEmpty())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String getText(JsonNode jsonNode, String fieldName) {
        JsonNode fieldJsonNode = jsonNode.path(fieldName);

        return fieldJsonNode.isString() ? fieldJsonNode.asString() : "";
    }

    private record Replacement(
        ObjectNode previousObjectNode, ObjectNode objectNode, WorkflowNodeKind workflowNodeKind, boolean sameType,
        List<String> givenRoutingParameters) {
    }
}
