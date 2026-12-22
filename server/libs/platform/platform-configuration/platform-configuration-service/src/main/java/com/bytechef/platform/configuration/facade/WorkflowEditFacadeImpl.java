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
    private final ObjectReader exactObjectReader;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TriggerDefinitionService triggerDefinitionService;

    @SuppressFBWarnings("EI")
    public WorkflowEditFacadeImpl(
        ActionDefinitionService actionDefinitionService,
        ClusterElementDefinitionService clusterElementDefinitionService, ObjectMapper objectMapper,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TriggerDefinitionService triggerDefinitionService) {

        this.actionDefinitionService = actionDefinitionService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.exactObjectReader = objectMapper.reader()
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.triggerDefinitionService = triggerDefinitionService;
    }

    @Override
    public WorkflowEditResult applyOperations(String definition, List<? extends WorkflowOperation> operations) {
        JsonNode definitionJsonNode = readDefinition(definition);
        Map<String, NodeEdit> nodeEdits = new LinkedHashMap<>();

        for (int index = 0; index < operations.size(); index++) {
            WorkflowOperation workflowOperation = operations.get(index);

            try {
                applyOperation(definitionJsonNode, workflowOperation, nodeEdits);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                    "operations[" + index + "]: " + exception.getMessage(), exception);
            }
        }

        List<String> warnings = new ArrayList<>();

        for (NodeEdit nodeEdit : nodeEdits.values()) {
            if (nodeEdit.isChanged()) {
                warnings.addAll(getWarnings(nodeEdit));
            }
        }

        return new WorkflowEditResult(
            JsonUtils.writeWithDefaultPrettyPrinter(definitionJsonNode), getChangedNames(nodeEdits), warnings);
    }

    private static List<String> getChangedNames(Map<String, NodeEdit> nodeEdits) {
        return nodeEdits.entrySet()
            .stream()
            .filter(entry -> {
                NodeEdit nodeEdit = entry.getValue();

                return nodeEdit.isChanged();
            })
            .map(Map.Entry::getKey)
            .toList();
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

    private void applyOperation(
        JsonNode definitionJsonNode, WorkflowOperation workflowOperation, Map<String, NodeEdit> nodeEdits) {

        WorkflowNode workflowNode = WorkflowNodes.locate(definitionJsonNode, workflowOperation.node());

        NodeEdit nodeEdit = nodeEdits.computeIfAbsent(
            workflowNode.name(), nodeName -> new NodeEdit(
                workflowNode, getParameters(workflowNode).deepCopy(), getProperties(workflowNode),
                new LinkedHashSet<>()));

        switch (workflowOperation) {
            case SetParameters setParameters -> {
                Map<String, ?> values = setParameters.values();

                for (Map.Entry<String, ?> entry : values.entrySet()) {
                    setParameter(nodeEdit, entry.getKey(), entry.getValue());
                }
            }
            case DeleteParameters deleteParameters -> {
                deleteParameters(nodeEdit, deleteParameters.paths());
            }
        }
    }

    private void setParameter(NodeEdit nodeEdit, String path, @Nullable Object value) {
        WorkflowNode workflowNode = nodeEdit.workflowNode();
        WorkflowParameterPath workflowParameterPath = parsePath(workflowNode, path);

        if (value == null) {
            throw new IllegalArgumentException("'" + path + "' has no value; delete it instead");
        }

        String quotedPath = workflowParameterPath.findQuotedPath(getParameters(workflowNode));

        if (quotedPath != null) {
            throw notSetException(workflowNode, path, quotedPath);
        }

        checkTaskSlot(workflowNode, workflowParameterPath.firstName());
        checkParameterExists(nodeEdit, workflowParameterPath.firstName());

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

    private static void checkParameterExists(NodeEdit nodeEdit, String name) {
        WorkflowNode workflowNode = nodeEdit.workflowNode();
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

    private static List<String> getWarnings(NodeEdit nodeEdit) {
        WorkflowNode workflowNode = nodeEdit.workflowNode();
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

            messages.addAll(getDependentParameterMessages(nodeEdit, properties));
        }

        return messages.stream()
            .map(message -> workflowNode.name() + ": " + message)
            .toList();
    }

    private static List<String> getDependentParameterMessages(
        NodeEdit nodeEdit, List<? extends BaseProperty> properties) {

        JsonNode parametersJsonNode = getParameters(nodeEdit.workflowNode());
        DependentParameters dependentParameters = DependentParameters.of(properties, parametersJsonNode);
        List<String> messages = new ArrayList<>();

        for (WorkflowParameterPath lookupPath : dependentParameters.getLookupPaths()) {
            if (!nodeEdit.isChanged(lookupPath)) {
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

    private static void deleteParameters(NodeEdit nodeEdit, List<String> paths) {
        WorkflowNode workflowNode = nodeEdit.workflowNode();
        JsonNode parametersJsonNode = getParameters(workflowNode);
        TreeSet<WorkflowParameterPath> workflowParameterPaths = new TreeSet<>();

        for (String path : paths) {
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
                    "' holds nested tasks; send the whole definition to change them");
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

    private JsonNode readDefinition(String definition) {
        JsonNode definitionJsonNode;

        try {
            definitionJsonNode = exactObjectReader.readTree(definition);
        } catch (JacksonException exception) {
            throw notJsonException(exception);
        }

        if (definitionJsonNode == null || !definitionJsonNode.isObject()) {
            throw notJsonException(null);
        }

        return definitionJsonNode;
    }

    private static IllegalArgumentException notJsonException(@Nullable JacksonException exception) {
        return new IllegalArgumentException(
            "operations need a JSON workflow; send the whole definition instead", exception);
    }

    private record NodeEdit(
        WorkflowNode workflowNode, JsonNode previousParametersJsonNode,
        @Nullable List<? extends BaseProperty> properties, Set<WorkflowParameterPath> editedPaths) {

        boolean isChanged() {
            return editedPaths.stream()
                .anyMatch(this::isChanged);
        }

        boolean isChanged(WorkflowParameterPath path) {
            return !hasSameValue(
                path.getValue(previousParametersJsonNode), path.getValue(getParameters(workflowNode)));
        }

        boolean isEdited(WorkflowParameterPath path) {
            return editedPaths.stream()
                .anyMatch(editedPath -> editedPath.contains(path) || path.contains(editedPath));
        }
    }
}
