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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ai.tool.constant.ToolConstants;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlot;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlotShape;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import com.bytechef.platform.workflow.validator.outline.WorkflowNode;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeKind;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodeLocation;
import com.bytechef.platform.workflow.validator.outline.WorkflowNodes;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.node.MissingNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * @author Ivica Cardic
 */
@Service
public class WorkflowEditFacadeImpl implements WorkflowEditFacade {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEditFacadeImpl.class);

    private static final String PARAMETERS = "parameters";
    private static final Set<String> TOOL_PARAMETERS = Set.of(
        ToolConstants.APPROVAL_EXPIRES_IN, ToolConstants.APPROVAL_EXPIRES_IN_UNIT, ToolConstants.TOOL_DESCRIPTION,
        ToolConstants.TOOL_NAME);

    private final ActionDefinitionService actionDefinitionService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ObjectReader exactObjectReader;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TriggerDefinitionService triggerDefinitionService;

    @SuppressFBWarnings("EI")
    public WorkflowEditFacadeImpl(
        ActionDefinitionService actionDefinitionService,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, ObjectMapper objectMapper,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TriggerDefinitionService triggerDefinitionService) {

        this.actionDefinitionService = actionDefinitionService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.exactObjectReader = objectMapper.reader()
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.triggerDefinitionService = triggerDefinitionService;
    }

    @Override
    public WorkflowEditResult applyOperations(String definition, List<? extends WorkflowOperation> operations) {
        ObjectNode definitionJsonNode = readDefinition(definition);

        JsonNode previousDefinitionJsonNode = definitionJsonNode.deepCopy();
        Map<String, WorkflowNodeLocation> previousLocations = WorkflowNodes.locations(previousDefinitionJsonNode);
        NodeNames nodeNames = NodeNames.of(definitionJsonNode);
        NodeRemover nodeRemover = new NodeRemover(definitionJsonNode);
        Map<String, NodeEdit> nodeEdits = new LinkedHashMap<>();
        Set<String> putNames = new LinkedHashSet<>();
        NodeWriter nodeWriter = new NodeWriter(
            definitionJsonNode, nodeNames, nodeRemover, componentDefinitionService, taskDispatcherDefinitionService);
        Set<String> touchedNames = new LinkedHashSet<>();

        for (WorkflowOperation workflowOperation : operations) {
            if (workflowOperation instanceof PutTask putTask) {
                nodeNames.reserve(getNames(readNode(putTask.task()), WorkflowNodeKind.TASK));
            } else if (workflowOperation instanceof PutClusterElement putClusterElement) {
                nodeNames.reserve(
                    getNames(readNode(putClusterElement.element()), WorkflowNodeKind.CLUSTER_ELEMENT));
            }
        }

        for (int index = 0; index < operations.size(); index++) {
            WorkflowOperation workflowOperation = operations.get(index);

            try {
                switch (workflowOperation) {
                    case SetParameters setParameters -> {
                        touchedNames.add(setParameters.node());

                        setParameters(definitionJsonNode, setParameters, nodeEdits);
                    }
                    case DeleteParameters deleteParameters -> {
                        touchedNames.add(deleteParameters.node());

                        deleteParameters(definitionJsonNode, deleteParameters, nodeEdits);
                    }
                    case RemoveNode removeNode -> {
                        Set<String> namesBefore = getNames(definitionJsonNode);
                        String ownerName = nodeRemover.remove(removeNode.node());

                        touchedNames.add(removeNode.node());

                        if (ownerName != null) {
                            touchedNames.add(ownerName);
                        }

                        namesBefore.removeAll(getNames(definitionJsonNode));

                        nodeNames.free(namesBefore);
                        nodeEdits.keySet()
                            .removeAll(namesBefore);
                    }
                    case PutTask putTask -> addNodeEdits(
                        nodeWriter.putTask(readNode(putTask.task()), putTask.position()), definitionJsonNode,
                        previousLocations, nodeEdits, touchedNames, putNames);
                    case PutClusterElement putClusterElement -> addNodeEdits(
                        nodeWriter.putClusterElement(
                            putClusterElement.node(), putClusterElement.clusterElementType(),
                            readNode(putClusterElement.element())),
                        definitionJsonNode, previousLocations, nodeEdits, touchedNames, putNames);
                }
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                    "operations[" + index + "]: " + exception.getMessage(), exception);
            }
        }

        List<String> warnings = new ArrayList<>(nodeRemover.dropEmptiedBranches(previousDefinitionJsonNode));

        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionJsonNode);

        List<String> changedNames = getChangedNames(previousLocations, locations, touchedNames);
        List<String> createdNames = locations.keySet()
            .stream()
            .filter(nodeName -> !previousLocations.containsKey(nodeName))
            .toList();
        List<String> removedNames = previousLocations.keySet()
            .stream()
            .filter(nodeName -> !locations.containsKey(nodeName))
            .toList();

        warnings.addAll(nodeRemover.getStartNodeWarnings());
        warnings.addAll(NodeWriter.getUnreachableNodeWarnings(locations, putNames));
        warnings.addAll(nodeRemover.getOutputWarnings(removedNames));

        for (Map.Entry<String, NodeEdit> entry : nodeEdits.entrySet()) {
            WorkflowNodeLocation workflowNodeLocation = locations.get(entry.getKey());

            if (changedNames.contains(entry.getKey()) || createdNames.contains(entry.getKey())) {
                warnings.addAll(getWarnings(workflowNodeLocation.workflowNode(), entry.getValue()));
            }
        }

        return new WorkflowEditResult(
            JsonUtils.writeWithDefaultPrettyPrinter(definitionJsonNode),
            !hasSameValue(previousDefinitionJsonNode, definitionJsonNode), createdNames, changedNames, removedNames,
            warnings);
    }

    private void addNodeEdits(
        List<WorkflowNode> workflowNodes, JsonNode definitionJsonNode,
        Map<String, WorkflowNodeLocation> previousLocations, Map<String, NodeEdit> nodeEdits,
        Set<String> touchedNames, Set<String> putNames) {

        nodeEdits.keySet()
            .retainAll(getNames(definitionJsonNode));

        for (WorkflowNode workflowNode : workflowNodes) {
            touchedNames.add(workflowNode.name());
            putNames.add(workflowNode.name());

            nodeEdits.put(
                workflowNode.name(), getPutNodeEdit(workflowNode, previousLocations.get(workflowNode.name())));
        }
    }

    private ObjectNode readNode(Map<String, ?> node) {
        return (ObjectNode) exactObjectReader.readTree(JsonUtils.write(node));
    }

    private static List<String> getNames(ObjectNode nodeObjectNode, WorkflowNodeKind workflowNodeKind) {
        return WorkflowNodes.nodesOf(nodeObjectNode, workflowNodeKind)
            .stream()
            .map(WorkflowNode::name)
            .toList();
    }

    private static List<String> getChangedNames(
        Map<String, WorkflowNodeLocation> previousLocations, Map<String, WorkflowNodeLocation> locations,
        Set<String> touchedNames) {

        Set<String> nodeNames = new LinkedHashSet<>(touchedNames);

        nodeNames.addAll(locations.keySet());
        nodeNames.retainAll(locations.keySet());
        nodeNames.retainAll(previousLocations.keySet());

        return nodeNames.stream()
            .filter(nodeName -> isChanged(previousLocations.get(nodeName), locations.get(nodeName)))
            .toList();
    }

    private static boolean isChanged(WorkflowNodeLocation previousLocation, WorkflowNodeLocation location) {
        return !Objects.equals(previousLocation.slotName(), location.slotName()) ||
            !getOwnerName(previousLocation).equals(getOwnerName(location)) ||
            !hasSameValue(getOwnContent(previousLocation), getOwnContent(location));
    }

    private static Set<String> getNames(JsonNode definitionJsonNode) {
        Map<String, WorkflowNodeLocation> locations = WorkflowNodes.locations(definitionJsonNode);

        return new LinkedHashSet<>(locations.keySet());
    }

    private static String getOwnerName(WorkflowNodeLocation workflowNodeLocation) {
        JsonNode ownerJsonNode = workflowNodeLocation.ownerJsonNode();

        return ownerJsonNode == null ? "" : ownerJsonNode.path("name")
            .asString("");
    }

    private NodeEdit getPutNodeEdit(WorkflowNode workflowNode, @Nullable WorkflowNodeLocation previousLocation) {
        JsonNode previousParametersJsonNode = MissingNode.getInstance();

        if (previousLocation != null) {
            WorkflowNode previousNode = previousLocation.workflowNode();

            if (previousNode.kind() == workflowNode.kind() && getType(previousNode).equals(getType(workflowNode))) {
                previousParametersJsonNode = getParameters(previousNode);
            }
        }

        NodeEdit nodeEdit = new NodeEdit(
            previousParametersJsonNode, getProperties(workflowNode), new LinkedHashSet<>());

        JsonNode parametersJsonNode = getParameters(workflowNode);
        Set<String> parameterNames = new LinkedHashSet<>(previousParametersJsonNode.propertyNames());

        for (String parameterName : parametersJsonNode.propertyNames()) {
            checkTaskSlot(workflowNode, parameterName);
            checkParameterExists(workflowNode, nodeEdit, parameterName);

            parameterNames.add(parameterName);
        }

        for (String parameterName : parameterNames) {
            if (!hasSameValue(previousParametersJsonNode.get(parameterName), parametersJsonNode.get(parameterName))) {
                WorkflowParameterPath rootPath = WorkflowParameterPath.root();

                nodeEdit.editedPaths()
                    .add(rootPath.field(parameterName));
            }
        }

        return nodeEdit;
    }

    private static String getType(WorkflowNode workflowNode) {
        return workflowNode.jsonNode()
            .path("type")
            .asString("");
    }

    private static JsonNode getOwnContent(WorkflowNodeLocation workflowNodeLocation) {
        WorkflowNode workflowNode = workflowNodeLocation.workflowNode();

        ObjectNode nodeJsonNode = (ObjectNode) workflowNode.jsonNode()
            .deepCopy();

        nodeJsonNode.remove("clusterElements");

        if (nodeJsonNode.path("metadata")
            .path("ui") instanceof ObjectNode uiObjectNode) {

            uiObjectNode.remove("nodePosition");
        }

        if (workflowNode.kind() == WorkflowNodeKind.TASK &&
            nodeJsonNode.path(PARAMETERS) instanceof ObjectNode parametersObjectNode) {

            String type = nodeJsonNode.path("type")
                .asString("");

            for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(type)) {
                if (nestedTaskSlot.shape() == NestedTaskSlotShape.CASE_TASK_ARRAYS) {
                    removeCaseTasks(parametersObjectNode.path(nestedTaskSlot.name()));
                } else {
                    parametersObjectNode.remove(nestedTaskSlot.name());
                }
            }
        }

        return nodeJsonNode;
    }

    private static void removeCaseTasks(JsonNode casesJsonNode) {
        for (JsonNode caseJsonNode : casesJsonNode) {
            if (caseJsonNode instanceof ObjectNode caseObjectNode) {
                caseObjectNode.remove("tasks");
            }
        }
    }

    private static boolean hasSameValue(@Nullable JsonNode jsonNode, @Nullable JsonNode otherJsonNode) {
        if (jsonNode == null || otherJsonNode == null) {
            return jsonNode == otherJsonNode;
        }

        return jsonNode.equals(WorkflowEditFacadeImpl::compareValues, otherJsonNode);
    }

    private static int compareValues(JsonNode jsonNode, JsonNode otherJsonNode) {
        if (jsonNode.isNumber() && otherJsonNode.isNumber()) {
            BigDecimal value = jsonNode.decimalValue();

            return value.compareTo(otherJsonNode.decimalValue());
        }

        return jsonNode.equals(otherJsonNode) ? 0 : 1;
    }

    private void setParameters(
        JsonNode definitionJsonNode, SetParameters setParameters, Map<String, NodeEdit> nodeEdits) {

        WorkflowNode workflowNode = WorkflowNodes.locate(definitionJsonNode, setParameters.node());

        NodeEdit nodeEdit = getNodeEdit(workflowNode, nodeEdits);
        Map<String, ?> values = setParameters.values();

        for (Map.Entry<String, ?> entry : values.entrySet()) {
            setParameter(workflowNode, nodeEdit, entry.getKey(), entry.getValue());
        }
    }

    private NodeEdit getNodeEdit(WorkflowNode workflowNode, Map<String, NodeEdit> nodeEdits) {
        return nodeEdits.computeIfAbsent(
            workflowNode.name(), nodeName -> new NodeEdit(
                getParameters(workflowNode).deepCopy(), getProperties(workflowNode), new LinkedHashSet<>()));
    }

    private void setParameter(WorkflowNode workflowNode, NodeEdit nodeEdit, String path, @Nullable Object value) {
        WorkflowParameterPath workflowParameterPath = parsePath(workflowNode, path);

        if (value == null) {
            throw new IllegalArgumentException("'" + path + "' has no value; delete it instead");
        }

        String quotedPath = workflowParameterPath.findQuotedPath(getParameters(workflowNode));

        if (quotedPath != null) {
            throw notSetException(workflowNode, path, quotedPath);
        }

        checkTaskSlot(workflowNode, workflowParameterPath.firstName());
        checkParameterExists(workflowNode, nodeEdit, workflowParameterPath.firstName());

        ObjectNode nodeJsonNode = (ObjectNode) workflowNode.jsonNode();

        JsonNode parametersJsonNode = nodeJsonNode.get(PARAMETERS);

        if (parametersJsonNode == null || parametersJsonNode.isNull()) {
            parametersJsonNode = nodeJsonNode.putObject(PARAMETERS);
        }

        workflowParameterPath.set(
            workflowNode.name(), parametersJsonNode, exactObjectReader.readTree(JsonUtils.write(value)));

        nodeEdit.editedPaths()
            .add(workflowParameterPath);
    }

    private static void checkTaskSlot(WorkflowNode workflowNode, String name) {
        if (workflowNode.kind() != WorkflowNodeKind.TASK || isComponentOperation(workflowNode)) {
            return;
        }

        String type = workflowNode.jsonNode()
            .path("type")
            .asString();

        List<String> slotNames = NestedTaskSlots.slotsOf(type)
            .stream()
            .map(NestedTaskSlot::name)
            .toList();

        if (NestedTaskSlots.isSlotName(name) && !slotNames.contains(name)) {
            throw new IllegalArgumentException(
                "'" + workflowNode.name() + "' has no parameter '" + name + "'; " +
                    (slotNames.isEmpty()
                        ? "it holds no nested tasks" : "its nested tasks are in " + String.join(", ", slotNames)));
        }
    }

    private static void checkParameterExists(WorkflowNode workflowNode, NodeEdit nodeEdit, String name) {
        List<? extends BaseProperty> properties = nodeEdit.properties();

        if (properties == null || nodeEdit.previousParametersJsonNode()
            .has(name) || !isComponentOperation(workflowNode)) {

            return;
        }

        List<String> propertyNames = properties.stream()
            .map(BaseProperty::getName)
            .filter(Objects::nonNull)
            .toList();

        if (!propertyNames.contains(name)) {
            throw new IllegalArgumentException(
                "'" + workflowNode.name() + "' has no parameter '" + name + "'; it " +
                    (propertyNames.isEmpty()
                        ? "takes no parameters" : "has " + String.join(", ", propertyNames)));
        }
    }

    private static List<String> getWarnings(WorkflowNode workflowNode, NodeEdit nodeEdit) {
        List<? extends BaseProperty> properties = nodeEdit.properties();
        List<String> messages = new ArrayList<>();

        if (properties == null) {
            messages.add(
                "its definition could not be read, so parameter names and dependent parameters were not checked");
        } else {
            boolean clusterElement = workflowNode.kind() == WorkflowNodeKind.CLUSTER_ELEMENT;

            if (clusterElement || isComponentOperation(workflowNode)) {
                messages.addAll(
                    UndeclaredParameters.find(
                        properties, getParameters(workflowNode), nodeEdit.previousParametersJsonNode(),
                        clusterElement ? TOOL_PARAMETERS : Set.of()));
            }

            messages.addAll(getDependentParameterMessages(getParameters(workflowNode), nodeEdit, properties));
        }

        return messages.stream()
            .map(message -> workflowNode.name() + ": " + message)
            .toList();
    }

    private static List<String> getDependentParameterMessages(
        JsonNode parametersJsonNode, NodeEdit nodeEdit, List<? extends BaseProperty> properties) {

        DependentParameters dependentParameters = DependentParameters.of(properties, parametersJsonNode);
        List<String> messages = new ArrayList<>();

        for (WorkflowParameterPath lookupPath : dependentParameters.getLookupPaths()) {
            JsonNode previousLookupJsonNode = lookupPath.getValue(nodeEdit.previousParametersJsonNode());

            if (hasSameValue(previousLookupJsonNode, lookupPath.getValue(parametersJsonNode))) {
                continue;
            }

            for (WorkflowParameterPath dependentPath : dependentParameters.find(lookupPath)) {
                JsonNode dependentJsonNode = dependentPath.getValue(parametersJsonNode);

                if (dependentJsonNode != null && !dependentJsonNode.isNull() && !nodeEdit.isEdited(dependentPath)) {
                    messages.add(
                        "'" + lookupPath + "' changed; check '" + dependentPath + "', which depends on it");
                }
            }
        }

        return messages;
    }

    private static boolean isComponentOperation(WorkflowNode workflowNode) {
        if (workflowNode.kind() == WorkflowNodeKind.TRIGGER) {
            return true;
        }

        String type = workflowNode.jsonNode()
            .path("type")
            .asString();

        return workflowNode.kind() == WorkflowNodeKind.TASK && type.split("/").length > 2;
    }

    private void deleteParameters(
        JsonNode definitionJsonNode, DeleteParameters deleteParameters, Map<String, NodeEdit> nodeEdits) {

        WorkflowNode workflowNode = WorkflowNodes.locate(definitionJsonNode, deleteParameters.node());

        NodeEdit nodeEdit = getNodeEdit(workflowNode, nodeEdits);
        JsonNode parametersJsonNode = getParameters(workflowNode);
        TreeSet<WorkflowParameterPath> workflowParameterPaths = new TreeSet<>();

        for (String path : deleteParameters.paths()) {
            WorkflowParameterPath workflowParameterPath = parsePath(workflowNode, path);

            if (!workflowParameterPath.isSet(parametersJsonNode)) {
                throw notSetException(workflowNode, path, workflowParameterPath.findQuotedPath(parametersJsonNode));
            }

            workflowParameterPaths.add(workflowParameterPath);
        }

        for (WorkflowParameterPath workflowParameterPath : workflowParameterPaths.descendingSet()) {
            workflowParameterPath.delete(parametersJsonNode);

            nodeEdit.editedPaths()
                .add(workflowParameterPath.toDeletedPath());
        }
    }

    private static IllegalArgumentException notSetException(
        WorkflowNode workflowNode, String path, @Nullable String quotedPath) {

        return new IllegalArgumentException(
            "'" + path + "' of '" + workflowNode.name() + "' is not set" +
                (quotedPath == null ? "" : "; did you mean \"" + quotedPath + "\"?"));
    }

    private @Nullable List<? extends BaseProperty> getProperties(WorkflowNode workflowNode) {
        JsonNode nodeJsonNode = workflowNode.jsonNode();

        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(
                nodeJsonNode.path("type")
                    .asString());

            String name = workflowNodeType.name();
            int version = workflowNodeType.version();
            String operation = workflowNodeType.operation();

            if (workflowNode.kind() == WorkflowNodeKind.TASK && operation == null) {
                TaskDispatcherDefinition taskDispatcherDefinition =
                    taskDispatcherDefinitionService.getTaskDispatcherDefinition(name, version);

                return taskDispatcherDefinition.getProperties();
            }

            return switch (workflowNode.kind()) {
                case TRIGGER -> triggerDefinitionService.getTriggerDefinition(name, version, operation)
                    .getProperties();
                case TASK -> actionDefinitionService.getActionDefinition(name, version, operation)
                    .getProperties();
                case CLUSTER_ELEMENT -> clusterElementDefinitionService
                    .getClusterElementDefinition(name, version, operation)
                    .getProperties();
            };
        } catch (RuntimeException exception) {
            log.warn("Cannot read the definition of node '{}'", workflowNode.name(), exception);

            return null;
        }
    }

    private static JsonNode getParameters(WorkflowNode workflowNode) {
        JsonNode nodeJsonNode = workflowNode.jsonNode();

        return nodeJsonNode.path(PARAMETERS);
    }

    private static WorkflowParameterPath parsePath(WorkflowNode workflowNode, String path) {
        WorkflowParameterPath workflowParameterPath = WorkflowParameterPath.parse(path);

        if (workflowNode.kind() == WorkflowNodeKind.TASK && holdsNestedTasks(workflowNode, workflowParameterPath)) {
            throw new IllegalArgumentException(
                "'" + path + "' of '" + workflowNode.name() +
                    "' holds nested tasks; add or replace one with PUT_TASK, remove one with REMOVE_NODE");
        }

        return workflowParameterPath;
    }

    private static boolean holdsNestedTasks(WorkflowNode workflowNode, WorkflowParameterPath workflowParameterPath) {
        JsonNode typeJsonNode = workflowNode.jsonNode()
            .get("type");

        if (typeJsonNode == null || !typeJsonNode.isString()) {
            return false;
        }

        for (NestedTaskSlot nestedTaskSlot : NestedTaskSlots.slotsOf(typeJsonNode.asString())) {
            if (workflowParameterPath.startsWith(nestedTaskSlot.name()) &&
                (nestedTaskSlot.shape() != NestedTaskSlotShape.CASE_TASK_ARRAYS ||
                    !workflowParameterPath.isFieldOfItemOtherThan("tasks"))) {

                return true;
            }
        }

        return false;
    }

    private ObjectNode readDefinition(String definition) {
        JsonNode definitionJsonNode;

        try {
            definitionJsonNode = exactObjectReader.readTree(definition);
        } catch (JacksonException exception) {
            throw notJsonException(exception);
        }

        if (definitionJsonNode instanceof ObjectNode definitionObjectNode) {
            return definitionObjectNode;
        }

        throw notJsonException(null);
    }

    private static IllegalArgumentException notJsonException(@Nullable JacksonException exception) {
        return new IllegalArgumentException(
            "operations need a JSON workflow; send the whole definition instead", exception);
    }

    private record NodeEdit(
        JsonNode previousParametersJsonNode, @Nullable List<? extends BaseProperty> properties,
        Set<WorkflowParameterPath> editedPaths) {

        boolean isEdited(WorkflowParameterPath path) {
            return editedPaths.stream()
                .anyMatch(editedPath -> editedPath.contains(path) || path.contains(editedPath));
        }
    }
}
