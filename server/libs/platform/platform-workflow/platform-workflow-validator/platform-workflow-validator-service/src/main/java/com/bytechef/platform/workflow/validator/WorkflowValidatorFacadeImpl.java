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

package com.bytechef.platform.workflow.validator;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.FileEntryProperty;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.OptionsDataSourceAware;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowNodeTestOutput;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.BaseOption;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.map.MapDataSource;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.platform.workflow.validator.WorkflowDeploymentConnectionResolver.WorkflowNodeConnection;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;

/**
 * @author Marko Kriskovic
 */
@Service
public class WorkflowValidatorFacadeImpl implements WorkflowValidatorFacade {

    private static final Logger log = LoggerFactory.getLogger(WorkflowValidatorFacadeImpl.class);

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final ActionDefinitionService actionDefinitionService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionService connectionService;
    private final Evaluator evaluator;
    private final Map<ResourceType, ResourceReferenceResolver> resourceReferenceResolverMap;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final List<WorkflowDeploymentConnectionResolver> workflowDeploymentConnectionResolvers;
    private final WorkflowNodeTestOutputService workflowNodeTestOutputService;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    private final WorkflowValidator.ClusterTypesProvider clusterTypesProvider =
        new WorkflowValidator.ClusterTypesProvider() {

            @Override
            @Nullable
            public List<String> getClusterElementTypes(String taskType) {
                return getClusterElementTypeKeys(taskType, false);
            }

            @Override
            @Nullable
            public List<String> getRequiredClusterElementTypes(String taskType) {
                return getClusterElementTypeKeys(taskType, true);
            }

            @Override
            public Set<String> getClusterElementSlotKeys(String clusterElementType) {
                return findClusterElementSlotKeys(clusterElementType);
            }
        };

    @SuppressFBWarnings("EI2")
    public WorkflowValidatorFacadeImpl(
        ActionDefinitionFacade actionDefinitionFacade, ActionDefinitionService actionDefinitionService,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        Evaluator evaluator, TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TriggerDefinitionFacade triggerDefinitionFacade, TriggerDefinitionService triggerDefinitionService,
        WorkflowNodeTestOutputService workflowNodeTestOutputService, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService,
        List<ResourceReferenceResolver> resourceReferenceResolvers,
        List<WorkflowDeploymentConnectionResolver> workflowDeploymentConnectionResolvers) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.actionDefinitionService = actionDefinitionService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.connectionService = connectionService;
        this.evaluator = evaluator;
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.triggerDefinitionService = triggerDefinitionService;
        this.workflowDeploymentConnectionResolvers = workflowDeploymentConnectionResolvers;
        this.workflowNodeTestOutputService = workflowNodeTestOutputService;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
        this.resourceReferenceResolverMap = resourceReferenceResolvers.stream()
            .collect(Collectors.toMap(ResourceReferenceResolver::getResourceType, Function.identity()));
    }

    @Override
    public WorkflowValidationResult validateWorkflow(String workflow) {
        return validateWorkflow(workflow, Environment.DEVELOPMENT.ordinal());
    }

    @Override
    public WorkflowValidationResult validateWorkflow(String workflow, long environmentId) {
        return validateWorkflow(workflow, null, environmentId);
    }

    @Override
    public WorkflowValidationResult validateWorkflow(
        String workflow, @Nullable String workflowId, long environmentId) {

        StringBuilder errors = new StringBuilder();
        StringBuilder warnings = new StringBuilder();

        NodeOutputMaps nodeOutputMaps = buildNodeOutputMaps(workflow, workflowId, environmentId);

        WorkflowValidator.validateWorkflow(
            workflow, this::getTaskProperties, this::getTaskOutputProperty, clusterTypesProvider,
            createResourceReferenceProvider(resourceReferenceResolverMap, environmentId, workflowId),
            new HashMap<>(), new HashMap<>(), nodeOutputMaps.outputMap(), nodeOutputMaps.variableOutputMap(),
            new HashMap<>(), errors, warnings);

        appendMissingDefinitions(workflow, errors);
        appendFormulaErrors(workflow, errors);

        if (workflowId != null) {
            appendMissingConnections(workflow, workflowId, environmentId, errors);
        }

        Set<String> disabledNodeLinePrefixes = getDisabledTaskNames(workflow).stream()
            .map(disabledTaskName -> "[" + disabledTaskName + "] ")
            .collect(Collectors.toSet());

        String errorsString = errors.toString();

        List<String> errorList = Arrays.stream(errorsString.split("\n"))
            .filter(line -> !line.isBlank())
            .filter(line -> !isDisabledNodeLine(line, disabledNodeLinePrefixes))
            .toList();

        String warningsString = warnings.toString();

        List<String> warningList = Arrays.stream(warningsString.split("\n"))
            .filter(line -> !line.isBlank())
            .filter(line -> !isDisabledNodeLine(line, disabledNodeLinePrefixes))
            .toList();

        return new WorkflowValidationResult(
            errorList, warningList, NodeValidationIssueParser.parse(errorList, warningList));
    }

    @Override
    public WorkflowValidationResult validateWorkflowById(String workflowId) {
        return validateWorkflowById(workflowId, Environment.DEVELOPMENT.ordinal());
    }

    @Override
    public WorkflowValidationResult validateWorkflowById(String workflowId, long environmentId) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        return validateWorkflow(workflow.getDefinition(), workflowId, environmentId);
    }

    private static List<String> getDisabledTaskNames(String workflow) {
        try {
            Workflow parsedWorkflow = new Workflow(workflow, Workflow.Format.JSON);

            return WorkflowTaskUtils.getDisabledTaskNames(parsedWorkflow.getTasks());
        } catch (RuntimeException runtimeException) {
            if (log.isDebugEnabled()) {
                log.debug("Disabled tasks of the workflow could not be read: {}", runtimeException.getMessage());
            }

            return List.of();
        }
    }

    private static boolean isDisabledNodeLine(String line, Set<String> disabledNodeLinePrefixes) {
        return disabledNodeLinePrefixes.stream()
            .anyMatch(line::startsWith);
    }

    static WorkflowValidator.ResourceReferenceProvider createResourceReferenceProvider(
        Map<ResourceType, ResourceReferenceResolver> resourceReferenceResolverMap, long environmentId,
        @Nullable String workflowId) {

        return (resourceType, reference) -> {
            ResourceReferenceResolver resourceReferenceResolver =
                resourceReferenceResolverMap.get(ResourceType.valueOf(resourceType));

            return resourceReferenceResolver == null
                ? null : resourceReferenceResolver.findProblem(reference, environmentId, workflowId);
        };
    }

    @Override
    public boolean hasNoEnabledTrigger(String workflow) {
        return WorkflowValidator.hasNoEnabledTrigger(workflow);
    }

    @Override
    public List<String> getDuplicateNodeNames(String workflow) {
        return WorkflowValidator.getDuplicateNodeNames(workflow);
    }

    @Override
    public List<String> getInvalidInputNames(String workflow) {
        return WorkflowValidator.getInvalidInputNames(workflow);
    }

    @Override
    public List<String> getReservedNodeNames(String workflow) {
        return WorkflowValidator.getReservedNodeNames(workflow);
    }

    private List<PropertyInfo> getTaskProperties(String taskType, String kind) {
        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(taskType);

            if ("trigger".equals(kind)) {
                TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                    workflowNodeType.name(), workflowNodeType.version(),
                    Objects.requireNonNull(workflowNodeType.operation()));

                return triggerDefinition.getProperties()
                    .stream()
                    .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                    .toList();
            } else if ("clusterElement".equals(kind)) {
                com.bytechef.platform.component.domain.ClusterElementDefinition clusterElementDefinition =
                    clusterElementDefinitionService.getClusterElementDefinition(
                        workflowNodeType.name(), workflowNodeType.version(),
                        Objects.requireNonNull(workflowNodeType.operation()));

                return clusterElementDefinition.getProperties()
                    .stream()
                    .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                    .toList();
            } else if (workflowNodeType.operation() != null) {
                ActionDefinition actionDefinition = actionDefinitionService.getActionDefinition(
                    workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());

                return actionDefinition.getProperties()
                    .stream()
                    .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                    .toList();
            } else {
                TaskDispatcherDefinition taskDispatcherDefinition =
                    taskDispatcherDefinitionService.getTaskDispatcherDefinition(
                        workflowNodeType.name(), workflowNodeType.version());

                return Stream.concat(
                    CollectionUtils.stream(taskDispatcherDefinition.getProperties()),
                    CollectionUtils.stream(taskDispatcherDefinition.getTaskProperties()))
                    .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                    .toList();
            }
        } catch (Exception e) {
            return List.of();
        }
    }

    @Nullable
    private PropertyInfo getTaskOutputProperty(String taskType, String kind, StringBuilder warnings) {
        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(taskType);

            OutputResponse outputResponse;

            if ("trigger".equals(kind)) {
                TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                    workflowNodeType.name(), workflowNodeType.version(),
                    Objects.requireNonNull(workflowNodeType.operation()));

                outputResponse = triggerDefinition.getOutputResponse();
            } else if ("clusterElement".equals(kind)) {
                com.bytechef.platform.component.domain.ClusterElementDefinition clusterElementDefinition =
                    clusterElementDefinitionService.getClusterElementDefinition(
                        workflowNodeType.name(), workflowNodeType.version(),
                        Objects.requireNonNull(workflowNodeType.operation()));

                outputResponse = clusterElementDefinition.getOutputResponse();
            } else if (workflowNodeType.operation() != null) {
                ActionDefinition actionDefinition = actionDefinitionService.getActionDefinition(
                    workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());

                outputResponse = actionDefinition.getOutputResponse();
            } else {
                TaskDispatcherDefinition taskDispatcherDefinition =
                    taskDispatcherDefinitionService.getTaskDispatcherDefinition(
                        workflowNodeType.name(), workflowNodeType.version());

                outputResponse = taskDispatcherDefinition.getOutputResponse();
            }

            BaseProperty outputSchema = outputResponse == null ? null : outputResponse.outputSchema();

            if (outputSchema != null) {
                return toPropertyInfo(outputSchema);
            }

            return null;
        } catch (Exception e) {
            warnings.append("Could not retrieve output for task type: ")
                .append(taskType)
                .append("\n");

            return null;
        }
    }

    private void appendFormulaErrors(String workflow, StringBuilder errors) {
        try {
            JsonNode workflowJsonNode = JsonUtils.readTree(workflow);

            appendNodesFormulaErrors(workflowJsonNode.get("triggers"), errors);
            appendNodesFormulaErrors(workflowJsonNode.get("tasks"), errors);
        } catch (Exception e) {
            log.debug("Failed to check the formulas of the workflow", e);
        }
    }

    private void appendNodesFormulaErrors(@Nullable JsonNode nodesJsonNode, StringBuilder errors) {
        if (nodesJsonNode == null || !nodesJsonNode.isArray()) {
            return;
        }

        for (JsonNode nodeJsonNode : nodesJsonNode) {
            appendNodeFormulaErrors(nodeJsonNode, errors);
        }
    }

    private void appendNodeFormulaErrors(JsonNode nodeJsonNode, StringBuilder errors) {
        if (!nodeJsonNode.isObject() || !nodeJsonNode.has("name")) {
            return;
        }

        JsonNode nameJsonNode = nodeJsonNode.get("name");
        JsonNode parametersJsonNode = nodeJsonNode.get("parameters");

        appendFormulaErrors(parametersJsonNode, "", nameJsonNode.asString(), errors);

        NestedTaskSlots.forEachNestedTask(
            parametersJsonNode, nestedTaskJsonNode -> appendNodeFormulaErrors(nestedTaskJsonNode, errors));
    }

    private void appendFormulaErrors(
        @Nullable JsonNode jsonNode, String propertyPath, String nodeName, StringBuilder errors) {

        if (jsonNode == null) {
            return;
        }

        if (jsonNode.isObject()) {
            if (!propertyPath.isEmpty() && jsonNode.has("name") && jsonNode.has("type")) {
                return;
            }

            for (Map.Entry<String, JsonNode> entry : jsonNode.properties()) {
                String fieldName = entry.getKey();

                appendFormulaErrors(
                    entry.getValue(), propertyPath.isEmpty() ? fieldName : propertyPath + "." + fieldName, nodeName,
                    errors);
            }
        } else if (jsonNode.isArray()) {
            for (int index = 0; index < jsonNode.size(); index++) {
                appendFormulaErrors(jsonNode.get(index), propertyPath + "[" + index + "]", nodeName, errors);
            }
        } else if (jsonNode.isString()) {
            String formulaSyntaxError = evaluator.findFormulaSyntaxError(jsonNode.asString());

            if (formulaSyntaxError != null) {
                StringUtils.appendWithNewline(
                    "[" + nodeName + "] " + ValidationErrorUtils.invalidFormula(propertyPath, formulaSyntaxError),
                    errors);
            }

            List<String> unknownFunctionNames = evaluator.getUnknownFunctionNames(jsonNode.asString());

            if (!unknownFunctionNames.isEmpty()) {
                StringUtils.appendWithNewline(
                    "[" + nodeName + "] " + ValidationErrorUtils.unknownFunctions(propertyPath, unknownFunctionNames),
                    errors);
            }
        }
    }

    private void appendMissingDefinitions(String workflow, StringBuilder errors) {
        try {
            JsonNode workflowJsonNode = JsonUtils.readTree(workflow);

            appendMissingNodeDefinitions(workflowJsonNode.get("triggers"), true, errors);
            appendMissingNodeDefinitions(workflowJsonNode.get("tasks"), false, errors);
        } catch (Exception e) {
            log.debug("Failed to check the node definitions of the workflow", e);
        }
    }

    private void appendMissingNodeDefinitions(@Nullable JsonNode nodesJsonNode, boolean trigger, StringBuilder errors) {
        if (nodesJsonNode == null) {
            return;
        }

        if (!nodesJsonNode.isArray()) {
            appendMissingNodeDefinition(nodesJsonNode, trigger, errors);

            return;
        }

        for (JsonNode nodeJsonNode : nodesJsonNode) {
            appendMissingNodeDefinition(nodeJsonNode, trigger, errors);
        }
    }

    private void appendMissingNodeDefinition(JsonNode nodeJsonNode, boolean trigger, StringBuilder errors) {
        if (!nodeJsonNode.isObject() || !nodeJsonNode.has("name") || !nodeJsonNode.has("type")) {
            return;
        }

        String name = nodeJsonNode.get("name")
            .asString();
        String type = nodeJsonNode.get("type")
            .asString();

        String missingDefinitionMessage = getMissingDefinitionMessage(type, trigger ? "trigger" : "task");

        if (missingDefinitionMessage != null) {
            StringUtils.appendWithNewline("[" + name + "] " + missingDefinitionMessage, errors);
        }

        appendMissingClusterElementDefinitions(nodeJsonNode.get("clusterElements"), errors);

        NestedTaskSlots.forEachNestedTask(
            nodeJsonNode.get("parameters"),
            nestedTaskJsonNode -> appendMissingNodeDefinition(nestedTaskJsonNode, false, errors));
    }

    private void appendMissingClusterElementDefinitions(
        @Nullable JsonNode clusterElementsJsonNode, StringBuilder errors) {

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (JsonNode clusterElementJsonNode : clusterElementsJsonNode.values()) {
            if (clusterElementJsonNode.isArray()) {
                for (JsonNode elementJsonNode : clusterElementJsonNode) {
                    appendMissingClusterElementDefinition(elementJsonNode, errors);
                }
            } else {
                appendMissingClusterElementDefinition(clusterElementJsonNode, errors);
            }
        }
    }

    private void appendMissingClusterElementDefinition(JsonNode elementJsonNode, StringBuilder errors) {
        if (!elementJsonNode.isObject() || !elementJsonNode.has("name") || !elementJsonNode.has("type")) {
            return;
        }

        String missingDefinitionMessage = getMissingDefinitionMessage(
            elementJsonNode.get("type")
                .asString(),
            "clusterElement");

        if (missingDefinitionMessage != null) {
            StringUtils.appendWithNewline(
                "[" + elementJsonNode.get("name")
                    .asString() + "] " + missingDefinitionMessage,
                errors);
        }

        appendMissingClusterElementDefinitions(elementJsonNode.get("clusterElements"), errors);
    }

    private @Nullable String getMissingDefinitionMessage(String type, String kind) {
        WorkflowNodeType workflowNodeType;

        try {
            workflowNodeType = WorkflowNodeType.ofType(type);
        } catch (RuntimeException runtimeException) {
            log.debug("Failed to parse the node type '{}'", type, runtimeException);

            return null;
        }

        String name = workflowNodeType.name();
        int version = workflowNodeType.version();
        String operation = workflowNodeType.operation();

        if (operation == null) {
            try {
                taskDispatcherDefinitionService.getTaskDispatcherDefinition(name, version);

                return null;
            } catch (IllegalArgumentException illegalArgumentException) {
                return ValidationErrorUtils.missingTaskDispatcher(name, version);
            }
        }

        if (!componentDefinitionService.hasComponentDefinition(name, version)) {
            return ValidationErrorUtils.missingComponent(name, version);
        }

        try {
            switch (kind) {
                case "trigger" -> triggerDefinitionService.getTriggerDefinition(name, version, operation);
                case "clusterElement" -> clusterElementDefinitionService.getClusterElementDefinition(
                    name, version, operation);
                default -> actionDefinitionService.getActionDefinition(name, version, operation);
            }

            return null;
        } catch (IllegalArgumentException illegalArgumentException) {
            String operationLabel = switch (kind) {
                case "trigger" -> "Trigger";
                case "clusterElement" -> "Cluster element";
                default -> "Action";
            };

            return ValidationErrorUtils.missingOperation(operationLabel, operation, name, version);
        }
    }

    private void
        appendMissingConnections(String workflow, String workflowId, long environmentId, StringBuilder errors) {
        try {
            JsonNode workflowJsonNode = JsonUtils.readTree(workflow);

            appendMissingNodeConnections(workflowJsonNode.get("triggers"), workflowId, environmentId, errors);
            appendMissingNodeConnections(workflowJsonNode.get("tasks"), workflowId, environmentId, errors);
        } catch (Exception e) {
            log.debug("Failed to check the connections of workflow '{}'", workflowId, e);
        }
    }

    private void appendMissingNodeConnections(
        @Nullable JsonNode nodesJsonNode, String workflowId, long environmentId, StringBuilder errors) {

        if (nodesJsonNode == null) {
            return;
        }

        if (!nodesJsonNode.isArray()) {
            appendMissingNodeConnection(nodesJsonNode, workflowId, environmentId, errors);

            return;
        }

        for (JsonNode nodeJsonNode : nodesJsonNode) {
            appendMissingNodeConnection(nodeJsonNode, workflowId, environmentId, errors);
        }
    }

    private void appendMissingNodeConnection(
        JsonNode nodeJsonNode, String workflowId, long environmentId, StringBuilder errors) {

        if (!nodeJsonNode.isObject() || !nodeJsonNode.has("name") || !nodeJsonNode.has("type")) {
            return;
        }

        String name = nodeJsonNode.get("name")
            .asString();
        String type = nodeJsonNode.get("type")
            .asString();

        List<WorkflowNodeConnection> connections = getWorkflowNodeConnections(workflowId, name, environmentId);

        String componentTitle = getTitleOfComponentRequiringConnection(type);
        Set<String> nodeConnectionKeys = getNodeConnectionKeys(nodeJsonNode, type);

        if (componentTitle != null && !isConnected(connections, nodeConnectionKeys)) {
            StringUtils.appendWithNewline(
                "[" + name + "] " + ValidationErrorUtils.missingConnection(componentTitle), errors);
        }

        appendInvalidConnections(name, connections, nodeConnectionKeys, errors);

        appendMissingClusterElementConnections(nodeJsonNode.get("clusterElements"), connections, errors);

        NestedTaskSlots.forEachNestedTask(
            nodeJsonNode.get("parameters"),
            nestedTaskJsonNode -> appendMissingNodeConnection(nestedTaskJsonNode, workflowId, environmentId, errors));
    }

    private static Set<String> getNodeConnectionKeys(JsonNode nodeJsonNode, String type) {
        Set<String> connectionKeys = new HashSet<>();

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        connectionKeys.add(workflowNodeType.name());

        JsonNode connectionsJsonNode = nodeJsonNode.get("connections");

        if (connectionsJsonNode == null) {
            return connectionKeys;
        }

        if (connectionsJsonNode.isObject()) {
            connectionKeys.addAll(connectionsJsonNode.propertyNames());
        } else if (connectionsJsonNode.isArray()) {
            for (JsonNode connectionJsonNode : connectionsJsonNode) {
                JsonNode keyJsonNode = connectionJsonNode.get("key");

                if (keyJsonNode != null && keyJsonNode.isString()) {
                    connectionKeys.add(keyJsonNode.asString());
                }
            }
        }

        return connectionKeys;
    }

    private static boolean isConnected(
        List<WorkflowNodeConnection> connections, Set<String> connectionKeys) {

        return connections.stream()
            .anyMatch(connection -> connectionKeys.contains(connection.workflowConnectionKey()));
    }

    private boolean isClusterElementConnected(
        List<WorkflowNodeConnection> connections, String elementName, String elementType) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(elementType);

        return connections.stream()
            .filter(connection -> elementName.equals(connection.workflowConnectionKey()))
            .anyMatch(connection -> isConnectionOfComponent(connection.connectionId(), workflowNodeType.name()));
    }

    private boolean isConnectionOfComponent(@Nullable Long connectionId, String componentName) {
        if (connectionId == null) {
            return true;
        }

        try {
            Connection connection = connectionService.getConnection(connectionId);

            String connectionComponentName = connection.getComponentName();

            return connectionComponentName == null || connectionComponentName.equals(componentName);
        } catch (Exception e) {
            log.debug("Failed to read the component of connection '{}'", connectionId, e);

            return true;
        }
    }

    private void appendMissingClusterElementConnections(
        @Nullable JsonNode clusterElementsJsonNode, List<WorkflowNodeConnection> connections,
        StringBuilder errors) {

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (JsonNode clusterElementJsonNode : clusterElementsJsonNode.values()) {
            if (clusterElementJsonNode.isArray()) {
                for (JsonNode elementJsonNode : clusterElementJsonNode) {
                    appendMissingClusterElementConnection(elementJsonNode, connections, errors);
                }
            } else {
                appendMissingClusterElementConnection(clusterElementJsonNode, connections, errors);
            }
        }
    }

    private void appendMissingClusterElementConnection(
        JsonNode elementJsonNode, List<WorkflowNodeConnection> connections, StringBuilder errors) {

        if (!elementJsonNode.isObject() || !elementJsonNode.has("name") || !elementJsonNode.has("type")) {
            return;
        }

        String elementName = elementJsonNode.get("name")
            .asString();
        String elementType = elementJsonNode.get("type")
            .asString();

        String componentTitle = getTitleOfComponentRequiringConnection(elementType);

        if (componentTitle != null && !isClusterElementConnected(connections, elementName, elementType)) {
            StringUtils.appendWithNewline(
                "[" + elementName + "] " + ValidationErrorUtils.missingConnection(componentTitle), errors);
        }

        appendInvalidConnections(elementName, connections, Set.of(elementName), errors);

        appendMissingClusterElementConnections(elementJsonNode.get("clusterElements"), connections, errors);
    }

    private void appendInvalidConnections(
        String nodeName, List<WorkflowNodeConnection> connections, Set<String> connectionKeys,
        StringBuilder errors) {

        for (WorkflowNodeConnection connection : connections) {
            Long connectionId = connection.connectionId();

            if (connectionId == null || !connectionKeys.contains(connection.workflowConnectionKey())) {
                continue;
            }

            String invalidConnectionName = getInvalidConnectionName(connectionId);

            if (invalidConnectionName != null) {
                StringUtils.appendWithNewline(
                    "[" + nodeName + "] " + ValidationErrorUtils.invalidConnection(invalidConnectionName), errors);
            }
        }
    }

    private @Nullable String getInvalidConnectionName(long connectionId) {
        try {
            Connection connection = connectionService.getConnection(connectionId);

            if (connection.getCredentialStatus() == Connection.CredentialStatus.INVALID) {
                return connection.getName();
            }
        } catch (Exception e) {
            log.debug("Failed to read the credential status of connection '{}'", connectionId, e);
        }

        return null;
    }

    private List<WorkflowNodeConnection> getWorkflowNodeConnections(
        String workflowId, String workflowNodeName, long environmentId) {

        List<WorkflowNodeConnection> workflowNodeConnections = new ArrayList<>();

        for (WorkflowTestConfigurationConnection workflowTestConfigurationConnection : getTestConfigurationConnections(
            workflowId, workflowNodeName, environmentId)) {

            workflowNodeConnections.add(
                new WorkflowNodeConnection(
                    workflowTestConfigurationConnection.getConnectionId(),
                    workflowTestConfigurationConnection.getWorkflowConnectionKey()));
        }

        for (WorkflowDeploymentConnectionResolver workflowDeploymentConnectionResolver : workflowDeploymentConnectionResolvers) {
            try {
                workflowNodeConnections.addAll(
                    workflowDeploymentConnectionResolver.getWorkflowNodeConnections(
                        workflowId, workflowNodeName, environmentId));
            } catch (Exception e) {
                log.warn("Failed to read the deployment connections of node '{}'", workflowNodeName, e);
            }
        }

        return workflowNodeConnections;
    }

    private List<WorkflowTestConfigurationConnection> getTestConfigurationConnections(
        String workflowId, String workflowNodeName, long environmentId) {

        try {
            return workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);
        } catch (Exception e) {
            log.debug("Failed to read the test connections of node '{}'", workflowNodeName, e);

            return List.of();
        }
    }

    private @Nullable String getTitleOfComponentRequiringConnection(String type) {
        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            if (workflowNodeType.operation() == null) {
                return null;
            }

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());

            if (!componentDefinition.isConnectionRequired()) {
                return null;
            }

            String title = componentDefinition.getTitle();

            return title == null ? componentDefinition.getName() : title;
        } catch (Exception e) {
            log.debug("Failed to resolve the component of node type '{}'", type, e);

            return null;
        }
    }

    private NodeOutputMaps buildNodeOutputMaps(String workflow, @Nullable String workflowId, long environmentId) {
        Map<String, PropertyInfo> nodeOutputMap = new HashMap<>();
        Map<String, PropertyInfo> nodeVariableOutputMap = new HashMap<>();

        try {
            JsonNode workflowJsonNode = JsonUtils.readTree(workflow);
            Map<String, Object> sampleOutputContext = buildSampleOutputContext(workflowId, environmentId);

            addNodeOutputs(
                workflowJsonNode.get("triggers"), true, workflowId, environmentId, nodeOutputMap,
                nodeVariableOutputMap, sampleOutputContext);
            addNodeOutputs(
                workflowJsonNode.get("tasks"), false, workflowId, environmentId, nodeOutputMap,
                nodeVariableOutputMap, sampleOutputContext);
        } catch (Exception e) {
            log.debug("Failed to build config-aware node output map; falling back to static validation", e);
        }

        return new NodeOutputMaps(nodeOutputMap, nodeVariableOutputMap);
    }

    private Map<String, Object> buildSampleOutputContext(@Nullable String workflowId, long environmentId) {
        Map<String, Object> sampleOutputContext = new HashMap<>();

        if (workflowId == null) {
            return sampleOutputContext;
        }

        try {
            sampleOutputContext.putAll(
                workflowTestConfigurationService.getWorkflowTestConfigurationInputs(workflowId, environmentId));
        } catch (Exception e) {
            log.debug("Failed to read the test configuration inputs of workflow '{}'", workflowId, e);
        }

        return sampleOutputContext;
    }

    private void addNodeOutputs(
        @Nullable JsonNode nodesJsonNode, boolean trigger, @Nullable String workflowId, long environmentId,
        Map<String, PropertyInfo> outputMap, Map<String, PropertyInfo> variableOutputMap,
        Map<String, Object> sampleOutputContext) {

        if (nodesJsonNode == null || !nodesJsonNode.isArray()) {
            return;
        }

        for (JsonNode nodeJsonNode : nodesJsonNode) {
            addNodeOutput(
                nodeJsonNode, trigger, workflowId, environmentId, outputMap, variableOutputMap, sampleOutputContext);
        }
    }

    private void addNodeOutput(
        JsonNode nodeJsonNode, boolean trigger, @Nullable String workflowId, long environmentId,
        Map<String, PropertyInfo> outputMap, Map<String, PropertyInfo> variableOutputMap,
        Map<String, Object> sampleOutputContext) {

        if (!nodeJsonNode.isObject() || !nodeJsonNode.has("name") || !nodeJsonNode.has("type")) {
            return;
        }

        String name = nodeJsonNode.get("name")
            .asString();
        String type = nodeJsonNode.get("type")
            .asString();
        Map<String, ?> inputParameters = toInputParameters(nodeJsonNode.get("parameters"));

        WorkflowNodeTestOutput workflowNodeTestOutput = fetchTestOutput(name, type, workflowId, environmentId);

        PropertyInfo outputProperty = resolveTestOutput(name, type, workflowNodeTestOutput);

        if (outputProperty == null) {
            outputProperty = resolveDynamicOutput(type, trigger, inputParameters, workflowId, environmentId);
        }

        if (outputProperty != null) {
            outputMap.put(name, outputProperty);
        }

        PropertyInfo variableOutputProperty = resolveVariableOutput(
            type, trigger, inputParameters, sampleOutputContext);

        if (variableOutputProperty != null) {
            variableOutputMap.put(name, variableOutputProperty);
        }

        Object sampleOutput = workflowNodeTestOutput == null ? null : workflowNodeTestOutput.getSampleOutput();

        if (sampleOutput != null) {
            sampleOutputContext.put(name, sampleOutput);
        }

        if (!trigger) {
            addNestedNodeOutputs(
                nodeJsonNode, workflowId, environmentId, outputMap, variableOutputMap, sampleOutputContext);
        }
    }

    private void addNestedNodeOutputs(
        JsonNode nodeJsonNode, @Nullable String workflowId, long environmentId, Map<String, PropertyInfo> outputMap,
        Map<String, PropertyInfo> variableOutputMap, Map<String, Object> sampleOutputContext) {

        JsonNode parametersJsonNode = nodeJsonNode.get("parameters");

        if (parametersJsonNode == null || !parametersJsonNode.isObject()) {
            return;
        }

        NestedTaskSlots.forEachNestedTask(
            parametersJsonNode,
            nestedTaskJsonNode -> addNodeOutput(
                nestedTaskJsonNode, false, workflowId, environmentId, outputMap, variableOutputMap,
                sampleOutputContext));
    }

    private @Nullable WorkflowNodeTestOutput fetchTestOutput(
        String name, String type, @Nullable String workflowId, long environmentId) {

        if (workflowId == null) {
            return null;
        }

        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            return workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(workflowId, name, environmentId)
                .filter(workflowNodeTestOutput -> isOfType(workflowNodeTestOutput, workflowNodeType))
                .orElse(null);
        } catch (Exception e) {
            log.debug("Failed to read the test output of node '{}'", name, e);
        }

        return null;
    }

    private static @Nullable PropertyInfo resolveTestOutput(
        String name, String type, @Nullable WorkflowNodeTestOutput workflowNodeTestOutput) {

        if (workflowNodeTestOutput == null) {
            return null;
        }

        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            Class<? extends BaseProperty> typeClass = workflowNodeType.operation() == null
                ? com.bytechef.platform.workflow.task.dispatcher.domain.Property.class : Property.class;

            return toOutputPropertyInfo(workflowNodeTestOutput.getOutput(typeClass));
        } catch (Exception e) {
            log.debug("Failed to read the test output of node '{}'", name, e);
        }

        return null;
    }

    private static boolean isOfType(WorkflowNodeTestOutput workflowNodeTestOutput, WorkflowNodeType workflowNodeType) {
        return Objects.equals(workflowNodeTestOutput.getTypeName(), workflowNodeType.name()) &&
            workflowNodeTestOutput.getTypeVersion() == workflowNodeType.version() &&
            Objects.equals(workflowNodeTestOutput.getTypeOperationName(), workflowNodeType.operation());
    }

    private @Nullable PropertyInfo resolveDynamicOutput(
        String type, boolean trigger, Map<String, ?> inputParameters, @Nullable String workflowId,
        long environmentId) {

        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            OutputResponse outputResponse;

            if (trigger) {
                outputResponse = triggerDefinitionFacade.executeOutput(
                    workflowNodeType.name(), workflowNodeType.version(),
                    Objects.requireNonNull(workflowNodeType.operation()), inputParameters, null, workflowId);
            } else if (workflowNodeType.operation() != null) {
                outputResponse = actionDefinitionFacade.executeOutput(
                    workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), inputParameters,
                    Map.of(), workflowId);
            } else {
                Map<String, Object> outputInputParameters = new HashMap<>(inputParameters);

                outputInputParameters.put(MapDataSource.ENVIRONMENT_ID, environmentId);

                if (workflowId != null) {
                    outputInputParameters.put(MapDataSource.WORKFLOW_ID, workflowId);
                }

                outputResponse = taskDispatcherDefinitionService.executeOutput(
                    workflowNodeType.name(), workflowNodeType.version(), outputInputParameters);
            }

            return toOutputPropertyInfo(outputResponse);
        } catch (Exception e) {
            // Best-effort: connection-needed or otherwise unresolvable dynamic output → fall back to the static path.
            log.debug("Failed to resolve dynamic output for node type '{}'; falling back to the static path", type, e);
        }

        return null;
    }

    private @Nullable PropertyInfo resolveVariableOutput(
        String type, boolean trigger, Map<String, ?> inputParameters, Map<String, Object> sampleOutputContext) {

        if (trigger) {
            return null;
        }

        try {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

            if (workflowNodeType.operation() != null) {
                return null;
            }

            OutputResponse outputResponse = taskDispatcherDefinitionService.executeVariableProperties(
                workflowNodeType.name(), workflowNodeType.version(),
                evaluateParameters(inputParameters, sampleOutputContext));

            return toOutputPropertyInfo(outputResponse);
        } catch (Exception e) {
            log.debug("Failed to resolve variable output for node type '{}'", type, e);
        }

        return null;
    }

    private Map<String, ?> evaluateParameters(Map<String, ?> inputParameters, Map<String, Object> sampleOutputContext) {
        if (sampleOutputContext.isEmpty()) {
            return inputParameters;
        }

        try {
            return evaluator.evaluate(inputParameters, sampleOutputContext);
        } catch (Exception e) {
            log.debug("Failed to evaluate the parameters against the previous node sample outputs", e);
        }

        return inputParameters;
    }

    private static @Nullable PropertyInfo toOutputPropertyInfo(@Nullable OutputResponse outputResponse) {
        BaseProperty outputSchema = outputResponse == null ? null : outputResponse.outputSchema();

        if (outputSchema == null) {
            return null;
        }

        PropertyInfo propertyInfo = toPropertyInfo(outputSchema);

        List<PropertyInfo> nestedPropertyInfos = propertyInfo.nestedProperties();

        if ("OBJECT".equals(propertyInfo.type()) && (nestedPropertyInfos == null || nestedPropertyInfos.isEmpty())) {
            return null;
        }

        return propertyInfo;
    }

    private static Map<String, ?> toInputParameters(@Nullable JsonNode parametersJsonNode) {
        if (parametersJsonNode == null || !parametersJsonNode.isObject()) {
            return Map.of();
        }

        return JsonUtils.read(JsonUtils.write(parametersJsonNode), new TypeReference<Map<String, Object>>() {});
    }

    @Nullable
    private List<String> getClusterElementTypeKeys(String taskType, boolean requiredOnly) {
        WorkflowNodeType workflowNodeType;

        try {
            workflowNodeType = WorkflowNodeType.ofType(taskType);
        } catch (IllegalArgumentException exception) {
            return null;
        }

        String operation = workflowNodeType.operation();

        if (operation == null) {
            return null;
        }

        Optional<ComponentDefinition> componentDefinitionOptional = componentDefinitionService.fetchComponentDefinition(
            workflowNodeType.name(), workflowNodeType.version());

        if (componentDefinitionOptional.isEmpty()) {
            return null;
        }

        ComponentDefinition componentDefinition = componentDefinitionOptional.get();

        if (componentDefinition.isClusterElement()) {
            return requiredOnly
                ? toRequiredClusterElementTypeKeys(componentDefinition, operation)
                : toClusterElementTypeKeys(componentDefinition.getClusterElementTypes(), false);
        }

        return componentDefinition.isClusterRoot(operation) ? null : List.of();
    }

    private Set<String> findClusterElementSlotKeys(String clusterElementType) {
        WorkflowNodeType workflowNodeType;

        try {
            workflowNodeType = WorkflowNodeType.ofType(clusterElementType);
        } catch (IllegalArgumentException exception) {
            return Set.of();
        }

        String clusterElementName = workflowNodeType.operation();

        if (clusterElementName == null) {
            return Set.of();
        }

        ComponentDefinition componentDefinition;

        try {
            componentDefinition = componentDefinitionService.getComponentDefinition(
                workflowNodeType.name(), workflowNodeType.version());
        } catch (IllegalArgumentException exception) {
            return Set.of();
        }

        return componentDefinition.getClusterElements()
            .stream()
            .filter(clusterElementDefinition -> clusterElementName.equals(clusterElementDefinition.getName()))
            .map(clusterElementDefinition -> clusterElementDefinition.getType()
                .key())
            .collect(Collectors.toSet());
    }

    static List<String> toRequiredClusterElementTypeKeys(ComponentDefinition componentDefinition, String operation) {
        List<ClusterElementDefinition.ClusterElementType> clusterElementTypes =
            componentDefinition.getClusterElementTypes();
        List<String> operationClusterElementTypes = getOperationClusterElementTypes(componentDefinition, operation);

        if (operationClusterElementTypes == null) {
            return toClusterElementTypeKeys(clusterElementTypes, true);
        }

        List<ClusterElementDefinition.ClusterElementType> matchingClusterElementTypes = clusterElementTypes.stream()
            .filter(clusterElementType -> operationClusterElementTypes.contains(clusterElementType.name()) ||
                operationClusterElementTypes.contains(clusterElementType.key()))
            .toList();

        return toClusterElementTypeKeys(matchingClusterElementTypes, true);
    }

    private static @Nullable List<String> getOperationClusterElementTypes(
        ComponentDefinition componentDefinition, String operation) {

        Map<String, List<String>> actionClusterElementTypes = componentDefinition.getActionClusterElementTypes();

        if (actionClusterElementTypes != null && actionClusterElementTypes.containsKey(operation)) {
            return actionClusterElementTypes.get(operation);
        }

        Map<String, List<String>> elementClusterElementTypes =
            componentDefinition.getClusterElementClusterElementTypes();

        return elementClusterElementTypes == null ? null : elementClusterElementTypes.get(operation);
    }

    static List<String> toClusterElementTypeKeys(
        List<ClusterElementDefinition.ClusterElementType> clusterElementTypes, boolean requiredOnly) {

        return clusterElementTypes.stream()
            .filter(clusterElementType -> !requiredOnly || clusterElementType.required())
            .map(ClusterElementDefinition.ClusterElementType::key)
            .toList();
    }

    private static PropertyInfo toPropertyInfo(BaseProperty baseProperty) {
        String type;
        List<PropertyInfo> nestedPropertyInfos = null;
        String resourceType = null;

        switch (baseProperty) {
            case ObjectProperty objectProperty -> {
                type = "OBJECT";
                List<? extends Property> properties = objectProperty.getProperties();

                if (properties != null && !properties.isEmpty()) {
                    nestedPropertyInfos = properties.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case ArrayProperty arrayProperty -> {
                type = "ARRAY";
                List<? extends Property> items = arrayProperty.getItems();

                if (items != null && !items.isEmpty()) {
                    nestedPropertyInfos = items.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case FileEntryProperty fileEntryProperty -> {
                type = "FILE_ENTRY";
                List<? extends Property> properties = fileEntryProperty.getProperties();

                if (properties != null && !properties.isEmpty()) {
                    nestedPropertyInfos = properties.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case Property property -> {
                com.bytechef.component.definition.Property.Type propertyType = property.getType();

                type = propertyType.name();

                ResourceType propertyResourceType = property.getResourceType();

                if (propertyResourceType != null) {
                    resourceType = propertyResourceType.name();
                }
            }
            case com.bytechef.platform.workflow.task.dispatcher.domain.ArrayProperty arrayProperty -> {
                type = "ARRAY";
                List<? extends com.bytechef.platform.workflow.task.dispatcher.domain.Property> items = arrayProperty
                    .getItems();

                if (items != null && !items.isEmpty()) {
                    nestedPropertyInfos = items.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case com.bytechef.platform.workflow.task.dispatcher.domain.FileEntryProperty fileEntryProperty -> {
                type = "FILE_ENTRY";
                List<? extends com.bytechef.platform.workflow.task.dispatcher.domain.ValueProperty<?>> properties =
                    fileEntryProperty.getProperties();

                if (properties != null && !properties.isEmpty()) {
                    nestedPropertyInfos = properties.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case com.bytechef.platform.workflow.task.dispatcher.domain.ObjectProperty objectProperty -> {
                type = "OBJECT";
                List<? extends com.bytechef.platform.workflow.task.dispatcher.domain.Property> properties =
                    objectProperty.getProperties();

                if (properties != null && !properties.isEmpty()) {
                    nestedPropertyInfos = properties.stream()
                        .map(WorkflowValidatorFacadeImpl::toPropertyInfo)
                        .toList();
                }
            }
            case com.bytechef.platform.workflow.task.dispatcher.domain.Property property -> {
                com.bytechef.platform.workflow.task.dispatcher.definition.Property.Type propertyType =
                    property.getType();

                type = propertyType.name();
            }
            default -> type = "OBJECT";
        }

        return new PropertyInfo(
            baseProperty.getName(), type, baseProperty.getDescription(), baseProperty.getRequired(),
            baseProperty.getExpressionEnabled(), baseProperty.getDisplayCondition(), null, nestedPropertyInfos,
            resourceType, getFixedOptionValues(baseProperty));
    }

    @Nullable
    private static List<Object> getFixedOptionValues(BaseProperty baseProperty) {
        boolean optionsDataSourcePresent = baseProperty instanceof OptionsDataSourceAware optionsDataSourceAware &&
            optionsDataSourceAware.getOptionsDataSource() != null;

        List<? extends BaseOption> options = switch (baseProperty) {
            case ArrayProperty arrayProperty -> arrayProperty.getOptions();
            case com.bytechef.platform.component.domain.BooleanProperty booleanProperty ->
                booleanProperty.getOptions();
            case com.bytechef.platform.component.domain.IntegerProperty integerProperty ->
                integerProperty.getOptions();
            case com.bytechef.platform.component.domain.NumberProperty numberProperty -> numberProperty.getOptions();
            case com.bytechef.platform.component.domain.StringProperty stringProperty -> stringProperty.getOptions();
            case com.bytechef.platform.workflow.task.dispatcher.domain.ArrayProperty arrayProperty ->
                arrayProperty.getOptions();
            case com.bytechef.platform.workflow.task.dispatcher.domain.BooleanProperty booleanProperty ->
                booleanProperty.getOptions();
            case com.bytechef.platform.workflow.task.dispatcher.domain.IntegerProperty integerProperty ->
                integerProperty.getOptions();
            case com.bytechef.platform.workflow.task.dispatcher.domain.NumberProperty numberProperty ->
                numberProperty.getOptions();
            case com.bytechef.platform.workflow.task.dispatcher.domain.StringProperty stringProperty ->
                stringProperty.getOptions();
            default -> List.of();
        };

        return PropertyInfo.toFixedOptionValues(options, optionsDataSourcePresent);
    }

    private record NodeOutputMaps(Map<String, PropertyInfo> outputMap, Map<String, PropertyInfo> variableOutputMap) {
    }
}
