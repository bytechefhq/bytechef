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

import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Marko Kriskovic
 */
public class WorkflowValidator {

    private static final Pattern VARIABLE_REFERENCE_PATTERN = Pattern.compile("\\$\\{\\s*vars\\b");

    static final List<String> VALID_INPUT_TYPES = List.of(
        "boolean", "date", "date_time", "time", "integer", "number", "string");

    private static final Pattern INPUT_NAME_PATTERN = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*");

    /**
     * Validates task parameters against a single PropertyInfo task definition.
     *
     * @param taskParameters             the current task parameters JSON
     * @param taskDefinitionPropertyInfo the PropertyInfo representing the task definition
     * @param errors                     StringBuilder to collect validation errors
     * @param warnings                   StringBuilder to collect validation warnings
     */
    public static void validateTaskParameters(
        String taskParameters, @Nullable PropertyInfo taskDefinitionPropertyInfo, StringBuilder errors,
        StringBuilder warnings) {

        if (taskDefinitionPropertyInfo == null) {
            errors.append("Task definition must not be null");

            return;
        }

        if (!"OBJECT".equalsIgnoreCase(taskDefinitionPropertyInfo.type())) {
            errors.append("Task definition must be an object");

            return;
        }

        List<PropertyInfo> taskDefinitionList = List.of(taskDefinitionPropertyInfo);

        TaskValidator.validateTaskParameters(taskParameters, taskDefinitionList, errors, warnings);
    }

    /**
     * Validates a complete workflow including structure, tasks, and parameters.
     *
     * @param workflow               the workflow JSON string to validate
     * @param taskDefinitionProvider function to get task definitions for a given task type and kind
     * @param taskOutputProvider     function to get task output properties for a given task type and kind
     * @param errors                 StringBuilder to collect validation errors
     * @param warnings               StringBuilder to collect validation warnings
     */
    public static void validateWorkflow(
        String workflow, TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        @Nullable ClusterTypesProvider clusterTypesProvider, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        StringBuilder errors, StringBuilder warnings) {

        validateWorkflow(
            workflow, taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, taskDefinitionMap,
            taskOutputMap, Map.of(), clusterTypesMap, errors, warnings);
    }

    /**
     * Same as {@link #validateWorkflow}, plus a config-aware per-node output map (node name to the schema the node
     * produces for its configured input parameters) used to hard-fail references that don't exist in a dynamic output's
     * config-resolved shape.
     */
    public static void validateWorkflow(
        String workflow, TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        @Nullable ClusterTypesProvider clusterTypesProvider, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, PropertyInfo> taskOutputMap, Map<String, PropertyInfo> nodeOutputMap,
        Map<String, List<String>> clusterTypesMap, StringBuilder errors, StringBuilder warnings) {

        validateWorkflow(
            workflow, taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, NO_RESOURCE_REFERENCE_PROVIDER,
            taskDefinitionMap, taskOutputMap, nodeOutputMap, clusterTypesMap, errors, warnings);
    }

    public static void validateWorkflow(
        String workflow, TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        @Nullable ClusterTypesProvider clusterTypesProvider, ResourceReferenceProvider resourceReferenceProvider,
        Map<String, List<PropertyInfo>> taskDefinitionMap, Map<String, PropertyInfo> taskOutputMap,
        Map<String, PropertyInfo> nodeOutputMap, Map<String, List<String>> clusterTypesMap, StringBuilder errors,
        StringBuilder warnings) {

        validateWorkflow(
            workflow, taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, resourceReferenceProvider,
            taskDefinitionMap, taskOutputMap, nodeOutputMap, Map.of(), clusterTypesMap, errors, warnings);
    }

    /**
     * Same as {@link #validateWorkflow}, plus a per-node variable output map (node name to the schema a task dispatcher
     * exposes to the tasks nested inside it, such as the current item of a loop or map).
     */
    public static void validateWorkflow(
        String workflow, TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        @Nullable ClusterTypesProvider clusterTypesProvider, ResourceReferenceProvider resourceReferenceProvider,
        Map<String, List<PropertyInfo>> taskDefinitionMap, Map<String, PropertyInfo> taskOutputMap,
        Map<String, PropertyInfo> nodeOutputMap, Map<String, PropertyInfo> nodeVariableOutputMap,
        Map<String, List<String>> clusterTypesMap, StringBuilder errors, StringBuilder warnings) {

        try {
            validateWorkflowStructure(workflow, errors, warnings);

            JsonNode workflowJsonNode = com.bytechef.commons.util.JsonUtils.readTree(workflow);

            DefinitionFieldValidator.validate(workflowJsonNode, errors, warnings);

            for (String duplicateNodeName : getDuplicateNodeNames(workflowJsonNode)) {
                StringUtils.appendWithNewline(
                    "Node names must be unique. Duplicate node name: " + duplicateNodeName, errors);
            }

            validateTriggerEnablement(workflowJsonNode, errors, warnings);
            validateNoTriggerVariables(workflowJsonNode, errors);

            List<JsonNode> inputJsonNodes = new ArrayList<>();
            List<JsonNode> taskJsonNodes = new ArrayList<>();

            processInputs(taskOutputMap, workflowJsonNode, inputJsonNodes, errors, warnings);
            processTriggers(
                taskDefinitionProvider, taskOutputProvider, taskDefinitionMap, taskOutputMap, warnings,
                workflowJsonNode, taskJsonNodes);
            processTasks(
                taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, taskDefinitionMap,
                taskOutputMap, clusterTypesMap, workflowJsonNode, taskJsonNodes, errors, warnings);
            validateChatOnlyApprovalChannels(workflowJsonNode, taskJsonNodes, warnings);
            validateMissingApprovalChannels(taskJsonNodes, warnings);
            validateApprovalGatePlacement(taskJsonNodes, errors);
            validateMcpToolPermissions(taskJsonNodes, warnings);
            validateWorkflowTasks(
                taskJsonNodes, inputJsonNodes, taskDefinitionMap, taskOutputMap, nodeOutputMap, nodeVariableOutputMap,
                clusterTypesMap, clusterTypesProvider, resourceReferenceProvider, errors, warnings);
        } catch (Exception e) {
            errors.append("Failed to validate workflow: ");
            errors.append(e.getMessage()
                .replace("\n", " "));
        }
    }

    /**
     * Validates all tasks in a workflow, including their structure, parameters, and data pill references.
     *
     * @param taskJsonNodes     list of task JsonNodes to validate
     * @param taskDefinitionMap map of task types to their definitions
     * @param taskOutput        map of task types to their output PropertyInfo
     * @param errors            StringBuilder to collect validation errors
     * @param warnings          StringBuilder to collect validation warnings
     */
    public static void validateWorkflowTasks(
        List<JsonNode> taskJsonNodes, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, PropertyInfo> taskOutput, Map<String, List<String>> clusterTypesProviderMap, StringBuilder errors,
        StringBuilder warnings) {

        validateWorkflowTasks(
            taskJsonNodes, taskDefinitionMap, taskOutput, Map.of(), clusterTypesProviderMap, errors, warnings);
    }

    public static void validateWorkflowTasks(
        List<JsonNode> taskJsonNodes, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, PropertyInfo> taskOutput, Map<String, PropertyInfo> nodeOutputMap,
        Map<String, List<String>> clusterTypesProviderMap, StringBuilder errors, StringBuilder warnings) {

        validateWorkflowTasks(
            taskJsonNodes, List.of(), taskDefinitionMap, taskOutput, nodeOutputMap, Map.of(), clusterTypesProviderMap,
            null, NO_RESOURCE_REFERENCE_PROVIDER, errors, warnings);
    }

    private static void validateWorkflowTasks(
        List<JsonNode> taskJsonNodes, List<JsonNode> inputJsonNodes, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, PropertyInfo> taskOutput, Map<String, PropertyInfo> nodeOutputMap,
        Map<String, PropertyInfo> nodeVariableOutputMap, Map<String, List<String>> clusterTypesProviderMap,
        @Nullable ClusterTypesProvider clusterTypesProvider, ResourceReferenceProvider resourceReferenceProvider,
        StringBuilder errors, StringBuilder warnings) {

        ValidationContext context = ValidationContext.of(
            taskJsonNodes, inputJsonNodes, taskDefinitionMap, taskOutput, nodeOutputMap, nodeVariableOutputMap,
            clusterTypesProviderMap, clusterTypesProvider, resourceReferenceProvider, errors, warnings);

        TaskValidator.validateAllTasks(context);
    }

    /**
     * Validates a single task including structure and parameters.
     *
     * @param task                   the task JSON string to validate
     * @param taskDefinitionProvider function to get task definitions for a given task type and kind
     * @param errors                 StringBuilder to collect validation errors
     * @param warnings               StringBuilder to collect validation warnings
     */
    public static void validateSingleTask(
        String task, TaskDefinitionProvider taskDefinitionProvider, StringBuilder errors, StringBuilder warnings) {

        try {
            TaskValidator.validateTaskStructure(task, errors);

            JsonNode taskJsonNode = com.bytechef.commons.util.JsonUtils.readTree(task);

            String taskName = "";

            if (taskJsonNode.has("name")) {
                JsonNode nameJsonNode = taskJsonNode.get("name");

                if (nameJsonNode.isString()) {
                    taskName = nameJsonNode.asString();
                }
            }

            JsonNode typeJsonNode = taskJsonNode.get("type");

            String type = typeJsonNode.asString();

            List<PropertyInfo> taskDefinition = taskDefinitionProvider.getTaskProperties(type, "");

            String taskParameters = "{}";
            JsonNode parametersJsonNode = taskJsonNode.get("parameters");

            if (parametersJsonNode != null && parametersJsonNode.isObject()) {
                taskParameters = com.bytechef.commons.util.JsonUtils.write(parametersJsonNode);
            }

            TaskValidator.validateTaskParameters(taskName, taskParameters, taskDefinition, errors, warnings);

        } catch (Exception e) {
            errors.append("Failed to validate task: ");
            errors.append(e.getMessage());
        }
    }

    /**
     * Discovers nested tasks by looking for common patterns in JSON structure when task definitions are not available.
     */
    private static void discoverNestedTasksFromJsonStructure(
        JsonNode parametersJsonNode, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        List<JsonNode> taskJsonNodes, TaskDefinitionProvider taskDefinitionProvider,
        TaskOutputProvider taskOutputProvider, ClusterTypesProvider clusterTypesProvider, StringBuilder errors,
        StringBuilder warnings) {

        NestedTaskSlots.forEachNestedTask(
            parametersJsonNode,
            nestedTaskJsonNode -> discoverNestedTask(
                nestedTaskJsonNode, taskDefinitionMap, taskOutputMap, clusterTypesMap, taskJsonNodes,
                taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, errors, warnings));
    }

    private static void discoverNestedTask(
        JsonNode nestedTaskJsonNode, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        List<JsonNode> taskJsonNodes, TaskDefinitionProvider taskDefinitionProvider,
        TaskOutputProvider taskOutputProvider, ClusterTypesProvider clusterTypesProvider, StringBuilder errors,
        StringBuilder warnings) {

        if (!nestedTaskJsonNode.isObject() || !nestedTaskJsonNode.has("type")) {
            return;
        }

        String type = getType(
            taskDefinitionMap, taskOutputMap, taskJsonNodes, taskDefinitionProvider, taskOutputProvider, errors,
            warnings, nestedTaskJsonNode);

        addClusterElementTypes(type, clusterTypesProvider, clusterTypesMap);

        if (nestedTaskJsonNode.has("clusterElements")) {
            processClusterElements(
                nestedTaskJsonNode, taskDefinitionMap, taskOutputMap, clusterTypesMap, taskDefinitionProvider,
                taskOutputProvider, clusterTypesProvider, warnings);
        }

        if (!nestedTaskJsonNode.has("parameters")) {
            return;
        }

        List<PropertyInfo> nestedTaskDefinition = taskDefinitionMap.get(type);

        if (nestedTaskDefinition != null && !nestedTaskDefinition.isEmpty()) {
            extractNestedTasksFromParameters(
                nestedTaskJsonNode.get("parameters"), nestedTaskDefinition, taskDefinitionMap, taskOutputMap,
                taskJsonNodes, taskDefinitionProvider, taskOutputProvider, errors, warnings);
        } else {
            // Recursively discover more nested tasks
            discoverNestedTasksFromJsonStructure(
                nestedTaskJsonNode.get("parameters"), taskDefinitionMap, taskOutputMap, clusterTypesMap,
                taskJsonNodes, taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, errors, warnings);
        }
    }

    /**
     * Recursively extracts and processes nested tasks from parameters that have TASK type properties.
     */
    private static void extractNestedTasksFromParameters(
        JsonNode parametersJsonNode, List<PropertyInfo> taskDefinition,
        Map<String, List<PropertyInfo>> taskDefinitionMap, Map<String, @Nullable PropertyInfo> taskOutputMap,
        List<JsonNode> taskJsonNodes, TaskDefinitionProvider taskDefinitionProvider,
        TaskOutputProvider taskOutputProvider, StringBuilder errors, StringBuilder warnings) {

        for (PropertyInfo propertyInfo : taskDefinition) {
            JsonNode jsonNode = parametersJsonNode.get(propertyInfo.name());

            if (jsonNode == null) {
                continue;
            }

            if (!PropertyUtils.isNestedTaskProperty(propertyInfo)) {
                List<PropertyInfo> itemPropertyInfos = PropertyUtils.getObjectItemProperties(propertyInfo);

                if (itemPropertyInfos != null && jsonNode.isArray()) {
                    for (JsonNode itemJsonNode : jsonNode) {
                        if (itemJsonNode.isObject()) {
                            extractNestedTasksFromParameters(
                                itemJsonNode, itemPropertyInfos, taskDefinitionMap, taskOutputMap, taskJsonNodes,
                                taskDefinitionProvider, taskOutputProvider, errors, warnings);
                        }
                    }
                }

                continue;
            }

            if (jsonNode.isArray()) {
                for (int i = 0; i < jsonNode.size(); i++) {
                    extractNestedTask(
                        jsonNode.get(i), taskDefinitionMap, taskOutputMap, taskJsonNodes, taskDefinitionProvider,
                        taskOutputProvider, errors, warnings);
                }
            } else if (jsonNode.isObject()) {
                extractNestedTask(
                    jsonNode, taskDefinitionMap, taskOutputMap, taskJsonNodes, taskDefinitionProvider,
                    taskOutputProvider, errors, warnings);
            }
        }
    }

    private static void extractNestedTask(
        JsonNode nestedTaskJsonNode, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, List<JsonNode> taskJsonNodes,
        TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider, StringBuilder errors,
        StringBuilder warnings) {

        if (!nestedTaskJsonNode.has("type")) {
            return;
        }

        String type = getType(
            taskDefinitionMap, taskOutputMap, taskJsonNodes, taskDefinitionProvider, taskOutputProvider, errors,
            warnings, nestedTaskJsonNode);

        if (!nestedTaskJsonNode.has("parameters")) {
            return;
        }

        List<PropertyInfo> nestedTaskDefinition = taskDefinitionMap.get(type);

        if (nestedTaskDefinition != null) {
            extractNestedTasksFromParameters(
                nestedTaskJsonNode.get("parameters"), nestedTaskDefinition, taskDefinitionMap, taskOutputMap,
                taskJsonNodes, taskDefinitionProvider, taskOutputProvider, errors, warnings);
        }
    }

    private static String getType(
        Map<String, List<PropertyInfo>> allTaskDefinitionPropertyInfosMap,
        Map<String, @Nullable PropertyInfo> taskOutputPropertyInfoMap, List<JsonNode> allTaskJsonNodes,
        TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider, StringBuilder errors,
        StringBuilder warnings, JsonNode nestedTaskJsonNode) {

        JsonNode typeJsonNode = nestedTaskJsonNode.get("type");

        String type = typeJsonNode.asString();

        allTaskJsonNodes.add(nestedTaskJsonNode);

        if (!allTaskDefinitionPropertyInfosMap.containsKey(type)) {
            List<PropertyInfo> nestedTaskProperties = taskDefinitionProvider.getTaskProperties(type, "");

            allTaskDefinitionPropertyInfosMap.put(type, nestedTaskProperties);
        }

        if (!taskOutputPropertyInfoMap.containsKey(type)) {
            PropertyInfo nestedTaskOutput = taskOutputProvider.getTaskOutputProperty(type, "", warnings);

            taskOutputPropertyInfoMap.put(type, nestedTaskOutput);
        }

        TaskValidator.validateTaskStructure(nestedTaskJsonNode.toString(), errors);

        return type;
    }

    private static void addClusterElementTypes(
        String taskType, @Nullable ClusterTypesProvider clusterTypesProvider,
        Map<String, List<String>> clusterTypesMap) {

        if (clusterTypesProvider == null || clusterTypesMap.containsKey(taskType)) {
            return;
        }

        List<String> clusterElementTypes = clusterTypesProvider.getClusterElementTypes(taskType);

        if (clusterElementTypes != null) {
            clusterTypesMap.put(taskType, clusterElementTypes);
        }
    }

    private static void processClusterElements(
        JsonNode taskJsonNode, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        ClusterTypesProvider clusterTypesProvider, StringBuilder warnings) {

        if (!taskJsonNode.has("clusterElements")) {
            return;
        }

        JsonNode clusterElementsJsonNode = taskJsonNode.get("clusterElements");

        if (!clusterElementsJsonNode.isObject()) {
            return;
        }

        for (String fieldName : clusterElementsJsonNode.propertyNames()) {
            JsonNode clusterElementJsonNode = clusterElementsJsonNode.get(fieldName);

            if (clusterElementJsonNode == null) {
                continue;
            }

            if (clusterElementJsonNode.isArray()) {
                for (int i = 0; i < clusterElementJsonNode.size(); i++) {
                    JsonNode arrayItemJsonNode = clusterElementJsonNode.get(i);

                    if (arrayItemJsonNode.isObject() && arrayItemJsonNode.has("type")) {
                        JsonNode typeJsonNode = arrayItemJsonNode.get("type");

                        String type = typeJsonNode.asString();

                        taskDefinitionMap.putIfAbsent(type,
                            taskDefinitionProvider.getTaskProperties(type, "clusterElement"));
                        taskOutputMap.putIfAbsent(type,
                            taskOutputProvider.getTaskOutputProperty(type, "clusterElement", warnings));
                    }
                }
            } else if (clusterElementJsonNode.isObject() && clusterElementJsonNode.has("type")) {
                JsonNode typeJsonNode = clusterElementJsonNode.get("type");

                String type = typeJsonNode.asString();

                taskDefinitionMap.putIfAbsent(type, taskDefinitionProvider.getTaskProperties(type, "clusterElement"));
                taskOutputMap.putIfAbsent(
                    type, taskOutputProvider.getTaskOutputProperty(type, "clusterElement", warnings));

                if (!clusterElementJsonNode.has("clusterElements")) {
                    continue;
                }

                List<String> clusterElementTypes = clusterTypesProvider.getClusterElementTypes(type);

                if (clusterElementTypes != null) {
                    clusterTypesMap.putIfAbsent(type, clusterElementTypes);
                }

                processClusterElements(
                    clusterElementJsonNode, taskDefinitionMap, taskOutputMap, clusterTypesMap, taskDefinitionProvider,
                    taskOutputProvider, clusterTypesProvider, warnings);
            }
        }
    }

    private static void processNestedTasks(
        JsonNode taskJsonNode, Map<String, List<PropertyInfo>> taskDefinitionsMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        List<JsonNode> taskJsonNodes, TaskDefinitionProvider taskDefinitionProvider,
        TaskOutputProvider taskOutputProvider, ClusterTypesProvider clusterTypesProvider,
        StringBuilder errors, StringBuilder warnings) {

        processClusterElements(taskJsonNode, taskDefinitionsMap, taskOutputMap, clusterTypesMap,
            taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, warnings);

        if (!taskJsonNode.has("parameters")) {
            return;
        }

        JsonNode parametersJsonNode = taskJsonNode.get("parameters");

        discoverNestedTasksFromJsonStructure(
            parametersJsonNode, taskDefinitionsMap, taskOutputMap, clusterTypesMap, taskJsonNodes,
            taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, errors, warnings);
    }

    private static void processTasks(
        TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        @Nullable ClusterTypesProvider clusterTypesProvider, Map<String, List<PropertyInfo>> taskDefinitionMap,
        Map<String, @Nullable PropertyInfo> taskOutputMap, Map<String, List<String>> clusterTypesMap,
        JsonNode workflowJsonNode, List<JsonNode> taskJsonNodes, StringBuilder errors, StringBuilder warnings) {

        JsonNode tasksJsonNode = workflowJsonNode.get("tasks");

        if (tasksJsonNode != null && tasksJsonNode.isArray()) {
            Iterator<JsonNode> iterator = tasksJsonNode.iterator();

            iterator.forEachRemaining(taskJsonNode -> {
                taskJsonNodes.add(taskJsonNode);

                JsonNode typeJsonNode = taskJsonNode.get("type");

                String type = typeJsonNode.asString();

                taskDefinitionMap.putIfAbsent(type, taskDefinitionProvider.getTaskProperties(type, ""));
                taskOutputMap.putIfAbsent(type, taskOutputProvider.getTaskOutputProperty(type, "", warnings));

                addClusterElementTypes(type, clusterTypesProvider, clusterTypesMap);

                processNestedTasks(
                    taskJsonNode, taskDefinitionMap, taskOutputMap, clusterTypesMap, taskJsonNodes,
                    taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, errors, warnings);
            });
        }
    }

    private static void processInputs(
        Map<String, @Nullable PropertyInfo> taskOutputMap, JsonNode workflowJsonNode, List<JsonNode> inputJsonNodes,
        StringBuilder errors, StringBuilder warnings) {

        JsonNode inputsJsonNode = workflowJsonNode.get("inputs");

        if (inputsJsonNode == null) {
            return;
        }

        if (!inputsJsonNode.isArray()) {
            StringUtils.appendWithNewline("Field 'inputs' must be an array", errors);

            return;
        }

        for (JsonNode inputJsonNode : inputsJsonNode) {
            if (!inputJsonNode.isObject()) {
                StringUtils.appendWithNewline("Input must be an object", errors);

                continue;
            }

            inputJsonNodes.add(inputJsonNode);

            validateInputFields(inputJsonNode, errors, warnings);

            JsonNode typeJsonNode = inputJsonNode.get("type");
            JsonNode nameJsonNode = inputJsonNode.get("name");

            if (typeJsonNode != null && typeJsonNode.isString() && nameJsonNode != null && nameJsonNode.isString()) {
                String type = typeJsonNode.asString();
                String name = nameJsonNode.asString();

                JsonNode requiredJsonNode = inputJsonNode.get("required");
                boolean required = requiredJsonNode != null && requiredJsonNode.isBoolean() &&
                    requiredJsonNode.asBoolean();

                taskOutputMap.putIfAbsent(name, new PropertyInfo(name, type.toUpperCase(), null, required, false,
                    null, null));
            }
        }
    }

    private static void validateInputFields(
        JsonNode inputJsonNode, StringBuilder errors, StringBuilder warnings) {

        String name = "";

        if (inputJsonNode.has("name")) {
            JsonNode nameJsonNode = inputJsonNode.get("name");

            if (nameJsonNode.isString()) {
                name = nameJsonNode.asString();
            }
        }

        String prefix = name.isEmpty() ? "" : "[" + name + "] ";

        FieldValidator.validateRequiredStringField(inputJsonNode, "name", errors);
        FieldValidator.validateOptionalStringField(inputJsonNode, "label", errors, warnings);

        if (!name.isEmpty() && !isValidInputName(name)) {
            StringUtils.appendWithNewline(
                prefix +
                    "Field 'name' must start with a letter or underscore and contain only letters, digits and " +
                    "underscores",
                errors);
        }

        if (!inputJsonNode.has("type")) {
            if (!hasComponentReference(inputJsonNode)) {
                StringUtils.appendWithNewline(prefix + "Missing required field: type", errors);
            }
        } else {
            JsonNode typeJsonNode = inputJsonNode.get("type");

            if (!typeJsonNode.isString()) {
                StringUtils.appendWithNewline(prefix + "Field 'type' must be a string", errors);
            } else if (!VALID_INPUT_TYPES.contains(typeJsonNode.asString())) {
                StringUtils.appendWithNewline(
                    prefix + "Field 'type' must be one of: " + String.join(", ", VALID_INPUT_TYPES), errors);
            }
        }
    }

    private static boolean hasComponentReference(JsonNode inputJsonNode) {
        JsonNode componentNameJsonNode = inputJsonNode.get("componentName");
        JsonNode componentVersionJsonNode = inputJsonNode.get("componentVersion");
        JsonNode groupNameJsonNode = inputJsonNode.get("groupName");

        return componentNameJsonNode != null && componentNameJsonNode.isString() &&
            componentVersionJsonNode != null && componentVersionJsonNode.isIntegralNumber() &&
            groupNameJsonNode != null && groupNameJsonNode.isString();
    }

    private static void processTriggers(
        TaskDefinitionProvider taskDefinitionProvider, TaskOutputProvider taskOutputProvider,
        Map<String, List<PropertyInfo>> taskDefinitionPropertyInfosMap,
        Map<String, @Nullable PropertyInfo> taskOutputPropertyInfoMap, StringBuilder warnings,
        JsonNode workflowJsonNode, List<JsonNode> taskJsonNodes) {

        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (triggersJsonNode != null && triggersJsonNode.isArray()) {
            Iterator<JsonNode> iterator = triggersJsonNode.iterator();

            iterator.forEachRemaining(triggerJsonNode -> {
                taskJsonNodes.add(triggerJsonNode);

                JsonNode typeJsonNode = triggerJsonNode.get("type");

                String type = typeJsonNode.asString();

                taskDefinitionPropertyInfosMap.putIfAbsent(
                    type, taskDefinitionProvider.getTaskProperties(type, "trigger"));
                taskOutputPropertyInfoMap.putIfAbsent(
                    type, taskOutputProvider.getTaskOutputProperty(type, "trigger", warnings));
            });
        }
    }

    public static List<String> getInvalidInputNames(String workflow) {
        try {
            return getInvalidInputNames(com.bytechef.commons.util.JsonUtils.readTree(workflow));
        } catch (Exception e) {
            return List.of();
        }
    }

    static List<String> getInvalidInputNames(JsonNode workflowJsonNode) {
        List<String> invalidInputNames = new ArrayList<>();

        JsonNode inputsJsonNode = workflowJsonNode.get("inputs");

        if (inputsJsonNode == null || !inputsJsonNode.isArray()) {
            return invalidInputNames;
        }

        for (JsonNode inputJsonNode : inputsJsonNode) {
            if (!inputJsonNode.isObject() || !inputJsonNode.has("name")) {
                continue;
            }

            JsonNode nameJsonNode = inputJsonNode.get("name");

            if (!nameJsonNode.isString()) {
                continue;
            }

            String name = nameJsonNode.asString();

            if (!name.isBlank() && !isValidInputName(name)) {
                invalidInputNames.add(name);
            }
        }

        return invalidInputNames;
    }

    private static boolean isValidInputName(String name) {
        return INPUT_NAME_PATTERN.matcher(name)
            .matches();
    }

    private static void validateChatOnlyApprovalChannels(
        JsonNode workflowJsonNode, List<JsonNode> taskJsonNodes, StringBuilder warnings) {

        if (hasChatCapableTrigger(workflowJsonNode)) {
            return;
        }

        for (JsonNode taskJsonNode : taskJsonNodes) {
            if (!taskJsonNode.isObject() || !taskJsonNode.has("clusterElements")) {
                continue;
            }

            JsonNode clusterElementsJsonNode = taskJsonNode.get("clusterElements");

            if (!clusterElementsJsonNode.isObject()) {
                continue;
            }

            List<String> approvalChannelTypes = getApprovalChannelTypes(clusterElementsJsonNode);

            if (!approvalChannelTypes.isEmpty() && isChatOnly(approvalChannelTypes)) {
                appendChatOnlyWarning(getNodeName(taskJsonNode), "This task", false, warnings);
            }

            for (JsonNode approvalGateJsonNode : getApprovalGates(clusterElementsJsonNode)) {
                List<String> gateApprovalChannelTypes = getApprovalChannelTypes(
                    approvalGateJsonNode.get("clusterElements"));

                boolean implicitChatDefault = gateApprovalChannelTypes.isEmpty();

                if (implicitChatDefault || isChatOnly(gateApprovalChannelTypes)) {
                    appendChatOnlyWarning(
                        getNodeName(approvalGateJsonNode),
                        "Approval gate '" + getNodeName(approvalGateJsonNode) + "' in task '" +
                            getNodeName(taskJsonNode) + "'",
                        implicitChatDefault, warnings);
                }
            }
        }
    }

    private static void validateMissingApprovalChannels(List<JsonNode> taskJsonNodes, StringBuilder warnings) {
        for (JsonNode taskJsonNode : taskJsonNodes) {
            if (!taskJsonNode.isObject() || !isApprovalChannelsRequired(taskJsonNode)) {
                continue;
            }

            List<String> approvalChannelTypes = getApprovalChannelTypes(taskJsonNode.get("clusterElements"));

            if (approvalChannelTypes.isEmpty()) {
                StringUtils.appendWithNewline(
                    "[" + getNodeName(taskJsonNode) + "] This step has no channel, so it cannot ask anyone and " +
                        "fails when the workflow runs. Add at least one channel, such as Slack, email or approval task.",
                    warnings);
            }
        }
    }

    private static boolean isApprovalChannelsRequired(JsonNode taskJsonNode) {
        JsonNode typeJsonNode = taskJsonNode.get("type");

        if (typeJsonNode == null || !typeJsonNode.isString()) {
            return false;
        }

        String[] typeParts = typeJsonNode.asString()
            .split("/");

        return typeParts.length == 3 &&
            ("approval".equals(typeParts[0]) && "requestApproval".equals(typeParts[2]) ||
                "wait".equals(typeParts[0]) && "askAndWait".equals(typeParts[2]));
    }

    private static void validateApprovalGatePlacement(List<JsonNode> taskJsonNodes, StringBuilder errors) {
        Set<String> placementErrors = new LinkedHashSet<>();

        for (JsonNode taskJsonNode : taskJsonNodes) {
            if (taskJsonNode.isObject()) {
                validateApprovalGatePlacement(taskJsonNode.get("clusterElements"), placementErrors);
            }
        }

        for (String placementError : placementErrors) {
            StringUtils.appendWithNewline(placementError, errors);
        }
    }

    private static void validateApprovalGatePlacement(
        @Nullable JsonNode clusterElementsJsonNode, Set<String> placementErrors) {

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (Map.Entry<String, JsonNode> clusterElementEntry : clusterElementsJsonNode.properties()) {
            for (JsonNode clusterElementJsonNode : toClusterElementJsonNodes(clusterElementEntry.getValue())) {
                if (isClusterElementName(clusterElementJsonNode, "approvalToolGate")) {
                    validateApprovalGateTools(clusterElementJsonNode, placementErrors);
                }

                if (isClusterElementName(clusterElementJsonNode, "taskTool")) {
                    validateSubagentTools(clusterElementJsonNode, placementErrors);
                }

                validateApprovalGatePlacement(clusterElementJsonNode.get("clusterElements"), placementErrors);
            }
        }
    }

    private static void validateMcpToolPermissions(List<JsonNode> taskJsonNodes, StringBuilder warnings) {
        Set<String> permissionWarnings = new LinkedHashSet<>();

        for (JsonNode taskJsonNode : taskJsonNodes) {
            if (taskJsonNode.isObject()) {
                validateMcpToolPermissions(taskJsonNode.get("clusterElements"), false, false, permissionWarnings);
            }
        }

        for (String permissionWarning : permissionWarnings) {
            StringUtils.appendWithNewline(permissionWarning, warnings);
        }
    }

    private static void validateMcpToolPermissions(
        @Nullable JsonNode clusterElementsJsonNode, boolean gated, boolean underSubagent,
        Set<String> permissionWarnings) {

        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return;
        }

        for (Map.Entry<String, JsonNode> clusterElementEntry : clusterElementsJsonNode.properties()) {
            boolean subagent = underSubagent || "subagent".equals(clusterElementEntry.getKey());

            for (JsonNode clusterElementJsonNode : toClusterElementJsonNodes(clusterElementEntry.getValue())) {
                if (isClusterElementType(
                    clusterElementJsonNode, McpToolPermissions.MCP_CLIENT_COMPONENT_NAME,
                    McpToolPermissions.MCP_TOOLS_ELEMENT_NAME)) {

                    validateMcpToolPermissions(clusterElementJsonNode, gated && !subagent, permissionWarnings);
                }

                validateMcpToolPermissions(
                    clusterElementJsonNode.get("clusterElements"),
                    gated || isClusterElementName(clusterElementJsonNode, "approvalToolGate"), subagent,
                    permissionWarnings);
            }
        }
    }

    private static void validateMcpToolPermissions(
        JsonNode mcpToolsJsonNode, boolean gated, Set<String> permissionWarnings) {

        JsonNode parametersJsonNode = mcpToolsJsonNode.get("parameters");

        if (parametersJsonNode == null || !parametersJsonNode.isObject()) {
            return;
        }

        Map<String, ?> parameters = com.bytechef.commons.util.JsonUtils.readMap(parametersJsonNode.toString());

        if (!McpToolPermissions.isPermissionsMode(parameters)) {
            return;
        }

        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(parameters);

        if (mcpToolPermissions.canAsk() && !gated) {
            permissionWarnings.add(
                "[" + getNodeName(mcpToolsJsonNode) + "] Tools set to Ask first are not available to the agent, " +
                    "because this element is not in an approval gate.");
        } else if (!mcpToolPermissions.canAsk() && gated) {
            permissionWarnings.add(
                "[" + getNodeName(mcpToolsJsonNode) + "] This element is in an approval gate, but none of its tools " +
                    "is set to Ask first, so nothing asks for approval.");
        }
    }

    private static void validateSubagentTools(JsonNode taskToolJsonNode, Set<String> placementErrors) {
        for (JsonNode subagentJsonNode : getChildClusterElementJsonNodes(taskToolJsonNode, "subagent")) {
            for (JsonNode toolJsonNode : getChildClusterElementJsonNodes(subagentJsonNode, "tools")) {
                if (isClusterElementName(toolJsonNode, "approvalToolGate")) {
                    placementErrors.add(
                        "[" + getNodeName(toolJsonNode) + "] An approval gate cannot be placed under a subagent: a " +
                            "subagent cannot pause for an approval, so the gated tool would never run. Attach the " +
                            "gate directly to the agent.");
                }

                if (isClusterElementType(toolJsonNode, "approval", "requestApproval")) {
                    placementErrors.add(
                        "[" + getNodeName(toolJsonNode) + "] 'requestApproval' cannot be attached to subagent '" +
                            getNodeName(subagentJsonNode) + "': a subagent cannot pause for an approval. Attach it " +
                            "directly to the agent instead.");
                }

                if (isClusterElementName(toolJsonNode, "taskTool")) {
                    validateSubagentTools(toolJsonNode, placementErrors);
                }
            }
        }
    }

    private static void validateApprovalGateTools(JsonNode approvalGateJsonNode, Set<String> placementErrors) {
        for (JsonNode toolJsonNode : getChildClusterElementJsonNodes(approvalGateJsonNode, "tools")) {
            if (isClusterElementType(toolJsonNode, "approval", "requestApproval")) {
                placementErrors.add(
                    "[" + getNodeName(toolJsonNode) + "] 'requestApproval' cannot be attached to an approval gate - " +
                        "it already raises an approval of its own. Attach it directly to the agent instead.");
            } else if (isClusterElementType(toolJsonNode, "aiAgentUtils", "askUserQuestionTool")) {
                placementErrors.add(
                    "[" + getNodeName(toolJsonNode) + "] 'askUserQuestionTool' cannot be attached to an approval " +
                        "gate: an approved call runs when the approval resolves, outside the turn its " +
                        "questions are asked in. Attach it directly to the agent instead.");
            } else if (isClusterElementType(toolJsonNode, "aiAgentUtils", "approvalToolGate")) {
                placementErrors.add(
                    "[" + getNodeName(toolJsonNode) + "] An approval gate cannot be attached to another approval " +
                        "gate. Attach the tools to one gate.");
            }
        }
    }

    private static List<JsonNode> getChildClusterElementJsonNodes(JsonNode clusterElementJsonNode, String key) {
        JsonNode childClusterElementsJsonNode = clusterElementJsonNode.get("clusterElements");

        if (childClusterElementsJsonNode == null || !childClusterElementsJsonNode.isObject()) {
            return List.of();
        }

        return toClusterElementJsonNodes(childClusterElementsJsonNode.get(key));
    }

    private static boolean isClusterElementName(JsonNode clusterElementJsonNode, String elementName) {
        JsonNode typeJsonNode = clusterElementJsonNode.get("type");

        if (typeJsonNode == null || !typeJsonNode.isString()) {
            return false;
        }

        String[] typeParts = typeJsonNode.asString()
            .split("/");

        return typeParts.length == 3 && elementName.equals(typeParts[2]);
    }

    private static List<JsonNode> toClusterElementJsonNodes(@Nullable JsonNode jsonNode) {
        if (jsonNode == null) {
            return List.of();
        }

        if (jsonNode.isObject()) {
            return List.of(jsonNode);
        }

        List<JsonNode> clusterElementJsonNodes = new ArrayList<>();

        if (jsonNode.isArray()) {
            for (JsonNode elementJsonNode : jsonNode) {
                if (elementJsonNode.isObject()) {
                    clusterElementJsonNodes.add(elementJsonNode);
                }
            }
        }

        return clusterElementJsonNodes;
    }

    private static boolean isClusterElementType(
        JsonNode clusterElementJsonNode, String componentName, String elementName) {

        JsonNode typeJsonNode = clusterElementJsonNode.get("type");

        if (typeJsonNode == null || !typeJsonNode.isString()) {
            return false;
        }

        String[] typeParts = typeJsonNode.asString()
            .split("/");

        return typeParts.length == 3 && componentName.equals(typeParts[0]) && elementName.equals(typeParts[2]);
    }

    private static boolean hasChatCapableTrigger(JsonNode workflowJsonNode) {
        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (triggersJsonNode == null || !triggersJsonNode.isArray()) {
            return false;
        }

        for (JsonNode triggerJsonNode : triggersJsonNode) {
            if (!triggerJsonNode.isObject() || !triggerJsonNode.has("type")) {
                continue;
            }

            JsonNode typeJsonNode = triggerJsonNode.get("type");

            String type = typeJsonNode.asString();

            if (type.startsWith("chat/") && isTriggerEnabled(triggerJsonNode)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isChatOnly(List<String> approvalChannelTypes) {
        return approvalChannelTypes.stream()
            .allMatch(WorkflowValidator::isChatApprovalChannelType);
    }

    private static void appendChatOnlyWarning(
        String nodeName, String subject, boolean implicitChatDefault, StringBuilder warnings) {

        StringUtils.appendWithNewline(
            "[" + nodeName + "] " + subject + " delivers approval requests only to the chat channel" +
                (implicitChatDefault ? " (the default when no approval channels are configured)" : "") +
                ", but the workflow does not start from a chat trigger. The chat channel fails on runs that " +
                "are not started from a chat conversation, so those runs fail at this step because no channel " +
                "can deliver the approval request. Configure a fallback approval channel (Slack, email, " +
                "approval task) or use a chat trigger.",
            warnings);
    }

    private static List<JsonNode> getApprovalGates(JsonNode clusterElementsJsonNode) {
        JsonNode toolsJsonNode = clusterElementsJsonNode.get("tools");

        if (toolsJsonNode == null || !toolsJsonNode.isArray()) {
            return List.of();
        }

        List<JsonNode> approvalGateJsonNodes = new ArrayList<>();

        for (JsonNode toolJsonNode : toolsJsonNode) {
            if (!toolJsonNode.isObject() || !toolJsonNode.has("type")) {
                continue;
            }

            JsonNode typeJsonNode = toolJsonNode.get("type");

            String[] typeParts = typeJsonNode.asString()
                .split("/");

            if (typeParts.length == 3 && "approvalToolGate".equals(typeParts[2])) {
                approvalGateJsonNodes.add(toolJsonNode);
            }
        }

        return approvalGateJsonNodes;
    }

    private static List<String> getApprovalChannelTypes(@Nullable JsonNode clusterElementsJsonNode) {
        if (clusterElementsJsonNode == null || !clusterElementsJsonNode.isObject()) {
            return List.of();
        }

        JsonNode approvalChannelsJsonNode = clusterElementsJsonNode.get("approvalChannels");

        if (approvalChannelsJsonNode == null || !approvalChannelsJsonNode.isArray()) {
            return List.of();
        }

        List<String> approvalChannelTypes = new ArrayList<>();

        for (JsonNode approvalChannelJsonNode : approvalChannelsJsonNode) {
            if (approvalChannelJsonNode.isObject() && approvalChannelJsonNode.has("type")) {
                JsonNode typeJsonNode = approvalChannelJsonNode.get("type");

                approvalChannelTypes.add(typeJsonNode.asString());
            }
        }

        return approvalChannelTypes;
    }

    private static boolean isChatApprovalChannelType(String type) {
        String[] typeParts = type.split("/");

        return typeParts.length == 3 && "chat".equals(typeParts[0]) && "chat".equals(typeParts[2]);
    }

    private static String getNodeName(JsonNode taskJsonNode) {
        JsonNode nameJsonNode = taskJsonNode.get("name");

        if (nameJsonNode != null && nameJsonNode.isString()) {
            return nameJsonNode.asString();
        }

        JsonNode typeJsonNode = taskJsonNode.get("type");

        return typeJsonNode != null ? typeJsonNode.asString() : "unknown";
    }

    private static void validateTriggerEnablement(
        JsonNode workflowJsonNode, StringBuilder errors, StringBuilder warnings) {

        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (triggersJsonNode == null || !triggersJsonNode.isArray() || triggersJsonNode.isEmpty()) {
            return;
        }

        boolean anyEnabled = false;
        String firstTriggerName = null;

        for (JsonNode triggerJsonNode : triggersJsonNode) {
            if (!triggerJsonNode.isObject()) {
                continue;
            }

            JsonNode nameJsonNode = triggerJsonNode.get("name");

            if (firstTriggerName == null && nameJsonNode != null && nameJsonNode.isString()) {
                firstTriggerName = nameJsonNode.asString();
            }

            if (isTriggerEnabled(triggerJsonNode)) {
                anyEnabled = true;
            }

            if (isDisabledFlagSet(triggerJsonNode) && isManualTrigger(triggerJsonNode)) {
                StringUtils.appendWithNewline(
                    "[" + (nameJsonNode != null && nameJsonNode.isString() ? nameJsonNode.asString() : "trigger") +
                        "] Manual triggers cannot be disabled; the disabled flag is ignored.",
                    warnings);
            }
        }

        if (!anyEnabled) {
            StringUtils.appendWithNewline(
                "[" + (firstTriggerName == null ? "trigger" : firstTriggerName) +
                    "] A workflow must have at least one enabled trigger.",
                errors);
        }
    }

    private static void validateNoTriggerVariables(JsonNode workflowJsonNode, StringBuilder errors) {
        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (triggersJsonNode == null || !triggersJsonNode.isArray()) {
            return;
        }

        for (JsonNode triggerJsonNode : triggersJsonNode) {
            JsonNode parametersJsonNode = triggerJsonNode.get("parameters");

            if (parametersJsonNode == null ||
                !VARIABLE_REFERENCE_PATTERN.matcher(parametersJsonNode.toString())
                    .find()) {

                continue;
            }

            JsonNode nameJsonNode = triggerJsonNode.get("name");

            StringUtils.appendWithNewline(
                "[" + (nameJsonNode != null && nameJsonNode.isString() ? nameJsonNode.asString() : "trigger") +
                    "] Workflow variables cannot be used in trigger parameters.",
                errors);
        }
    }

    private static boolean isDisabledFlagSet(JsonNode triggerJsonNode) {
        JsonNode disabledJsonNode = triggerJsonNode.get("disabled");

        if (disabledJsonNode == null) {
            return false;
        }

        if (disabledJsonNode.isBoolean()) {
            return disabledJsonNode.asBoolean();
        }

        return disabledJsonNode.isString() && "true".equalsIgnoreCase(disabledJsonNode.asString());
    }

    private static boolean isManualTrigger(JsonNode triggerJsonNode) {
        JsonNode typeJsonNode = triggerJsonNode.get("type");

        if (typeJsonNode == null || !typeJsonNode.isString()) {
            return false;
        }

        String type = typeJsonNode.asString();

        int separatorIndex = type.indexOf('/');

        String componentName = separatorIndex < 0 ? type : type.substring(0, separatorIndex);

        return "manual".equals(componentName);
    }

    private static boolean isTriggerEnabled(JsonNode triggerJsonNode) {
        return !isDisabledFlagSet(triggerJsonNode) || isManualTrigger(triggerJsonNode);
    }

    public static boolean hasNoEnabledTrigger(String workflow) {
        try {
            JsonNode workflowJsonNode = com.bytechef.commons.util.JsonUtils.readTree(workflow);
            JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

            if (triggersJsonNode == null || !triggersJsonNode.isArray() || triggersJsonNode.isEmpty()) {
                return false;
            }

            for (JsonNode triggerJsonNode : triggersJsonNode) {
                if (triggerJsonNode.isObject() && isTriggerEnabled(triggerJsonNode)) {
                    return false;
                }
            }

            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static List<String> getDuplicateNodeNames(String workflow) {
        try {
            return getDuplicateNodeNames(com.bytechef.commons.util.JsonUtils.readTree(workflow));
        } catch (Exception e) {
            return List.of();
        }
    }

    static List<String> getDuplicateNodeNames(JsonNode workflowJsonNode) {
        List<String> nodeNames = new ArrayList<>();

        JsonNode inputsJsonNode = workflowJsonNode.get("inputs");

        if (inputsJsonNode != null && inputsJsonNode.isArray()) {
            for (JsonNode inputJsonNode : inputsJsonNode) {
                if (inputJsonNode.isObject()) {
                    collectNodeName(inputJsonNode, nodeNames);
                }
            }
        }

        collectTriggerAndTaskNames(workflowJsonNode, nodeNames);

        Set<String> seenNames = new HashSet<>();
        Set<String> duplicateNames = new LinkedHashSet<>();

        for (String nodeName : nodeNames) {
            if (!seenNames.add(nodeName)) {
                duplicateNames.add(nodeName);
            }
        }

        return new ArrayList<>(duplicateNames);
    }

    public static List<String> getReservedNodeNames(String workflow) {
        try {
            JsonMapper jsonMapper = JsonMapper.builder()
                .build();

            return getReservedNodeNames(jsonMapper.readTree(workflow));
        } catch (Exception e) {
            return List.of();
        }
    }

    static List<String> getReservedNodeNames(JsonNode workflowJsonNode) {
        List<String> nodeNames = new ArrayList<>();

        collectTriggerAndTaskNames(workflowJsonNode, nodeNames);

        return nodeNames.stream()
            .filter(WorkflowValidatorFacade::isReservedName)
            .toList();
    }

    private static void collectTriggerAndTaskNames(JsonNode workflowJsonNode, List<String> nodeNames) {
        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (triggersJsonNode != null && triggersJsonNode.isArray()) {
            for (JsonNode triggerJsonNode : triggersJsonNode) {
                collectNodeName(triggerJsonNode, nodeNames);
            }
        }

        JsonNode tasksJsonNode = workflowJsonNode.get("tasks");

        if (tasksJsonNode != null && tasksJsonNode.isArray()) {
            collectTaskNames(tasksJsonNode, nodeNames);
        }
    }

    /**
     * Recursively collects the names of the given tasks and of any tasks nested within their parameters.
     */
    private static void collectTaskNames(JsonNode tasksJsonNode, List<String> nodeNames) {
        for (JsonNode taskJsonNode : tasksJsonNode) {
            collectTaskName(taskJsonNode, nodeNames);
        }
    }

    private static void collectTaskName(JsonNode taskJsonNode, List<String> nodeNames) {
        if (!taskJsonNode.isObject()) {
            return;
        }

        collectNodeName(taskJsonNode, nodeNames);

        JsonNode parametersJsonNode = taskJsonNode.get("parameters");

        if (parametersJsonNode != null && parametersJsonNode.isObject()) {
            collectNestedTaskNames(parametersJsonNode, nodeNames);
        }

        JsonNode clusterElementsJsonNode = taskJsonNode.get("clusterElements");

        if (clusterElementsJsonNode != null && clusterElementsJsonNode.isObject()) {
            for (JsonNode clusterElementJsonNode : clusterElementsJsonNode) {
                if (clusterElementJsonNode.isArray()) {
                    collectTaskNames(clusterElementJsonNode, nodeNames);
                } else {
                    collectTaskName(clusterElementJsonNode, nodeNames);
                }
            }
        }
    }

    /**
     * Collects task names from the task-dispatcher nesting shapes: condition caseTrue/caseFalse, branch default/cases,
     * parallel/on-error task arrays, loop/each/map iteratee (array or single object) and fork-join branches.
     */
    private static void collectNestedTaskNames(JsonNode parametersJsonNode, List<String> nodeNames) {
        NestedTaskSlots.forEachNestedTask(parametersJsonNode, taskJsonNode -> collectTaskName(taskJsonNode, nodeNames));
    }

    private static void collectNodeName(JsonNode nodeJsonNode, List<String> nodeNames) {
        JsonNode nameJsonNode = nodeJsonNode.get("name");

        if (nameJsonNode != null && nameJsonNode.isString()) {
            nodeNames.add(nameJsonNode.asString());
        }
    }

    /**
     * Validates that a required array field exists and is of the correct type.
     */
    private static void validateRequiredArrayField(JsonNode jsonNode, StringBuilder errors) {
        if (!jsonNode.has("tasks")) {
            StringUtils.appendWithNewline("Missing required field: " + "tasks", errors);
        } else {
            JsonNode fieldJsonNode = jsonNode.get("tasks");

            if (!fieldJsonNode.isArray()) {
                StringUtils.appendWithNewline("Field '" + "tasks" + "' must be an array", errors);
            }
        }
    }

    /**
     * Validates the overall structure of a workflow JSON.
     *
     * @param workflow the workflow JSON string to validate
     * @param errors   StringBuilder to collect validation errors
     * @param warnings StringBuilder to collect validation warnings
     */
    static void validateWorkflowStructure(String workflow, StringBuilder errors, StringBuilder warnings) {
        JsonNode workflowJsonNode = JsonNodeUtils.parseJsonWithErrorHandling(workflow, errors);

        if (workflowJsonNode == null) {
            return;
        }

        if (!JsonNodeUtils.appendErrorNodeIsObject(workflowJsonNode, "Workflow", errors)) {
            return;
        }

        FieldValidator.validateOptionalStringField(workflowJsonNode, "label", errors, warnings);
        FieldValidator.validateRequiredStringField(workflowJsonNode, "description", errors);
        validateWorkflowTriggerFields(workflowJsonNode, errors);
        validateRequiredArrayField(workflowJsonNode, errors);

    }

    /**
     * Validates workflow triggers field structure and constraints.
     */
    private static void validateWorkflowTriggerFields(JsonNode workflowJsonNode, StringBuilder errors) {
        if (!workflowJsonNode.has("triggers")) {
            return;
        }

        JsonNode triggersJsonNode = workflowJsonNode.get("triggers");

        if (!triggersJsonNode.isArray()) {
            StringUtils.appendWithNewline("Field 'triggers' must be an array", errors);
        } else {
            for (JsonNode triggerJsonNode : triggersJsonNode) {
                if (!triggerJsonNode.isObject()) {
                    StringUtils.appendWithNewline("Trigger must be an object", errors);
                }
            }
        }
    }

    /**
     * Functional interface for providing task definitions.
     */
    @FunctionalInterface
    public interface TaskDefinitionProvider {
        List<PropertyInfo> getTaskProperties(String taskType, String kind);
    }

    /**
     * Functional interface for providing task output properties.
     */
    @FunctionalInterface
    public interface TaskOutputProvider {
        @Nullable
        PropertyInfo getTaskOutputProperty(String taskType, String kind, StringBuilder warnings);
    }

    @FunctionalInterface
    public interface ClusterTypesProvider {
        @Nullable
        List<String> getClusterElementTypes(String taskType);

        @Nullable
        default List<String> getRequiredClusterElementTypes(String taskType) {
            return getClusterElementTypes(taskType);
        }

        @Nullable
        default Set<String> getClusterElementSlotKeys(String clusterElementType) {
            return null;
        }
    }

    @FunctionalInterface
    public interface ResourceReferenceProvider {

        @Nullable
        String findProblem(String resourceType, String reference);
    }

    public static final ResourceReferenceProvider NO_RESOURCE_REFERENCE_PROVIDER = (resourceType, reference) -> null;
}
