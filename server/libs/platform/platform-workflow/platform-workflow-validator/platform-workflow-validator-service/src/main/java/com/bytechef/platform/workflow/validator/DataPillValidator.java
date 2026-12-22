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
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * @author Marko Kriskovic
 */
@SuppressFBWarnings("REDOS")
class DataPillValidator {

    private static final Pattern DATA_PILL_PATTERN = Pattern.compile("\\$\\{([^}]+)}");
    private static final Set<String> INPUT_PREFIXES = Set.of("input", "inputs");
    private static final Pattern LOOP_ITEM_SEGMENT_PATTERN = Pattern.compile("\\.item(?!\\w)");

    private static final String INDEX_REGEX = "\\[(?:\\d+|'[^'\\\\{}\\r\\n]*')]";

    private static final Pattern ACCESSOR_PATH_PATTERN = Pattern.compile(
        "(?!T\\()[a-zA-Z_][a-zA-Z0-9_]*(?:" + INDEX_REGEX + ")*" +
            "(?:\\.(?:[a-zA-Z_][a-zA-Z0-9_]*(?:" + INDEX_REGEX + ")*|" + INDEX_REGEX + "))*");

    private DataPillValidator() {
    }

    public static void validateTaskDataPills(
        JsonNode taskJsonNode, ValidationContext context, List<PropertyInfo> taskDefinition,
        boolean skipTaskOrderValidation) {

        validateTaskDataPills(taskJsonNode, context, taskDefinition, skipTaskOrderValidation, Set.of());
    }

    /**
     * @param memberNames the names of the agents and groups inside the same task, which its cluster elements can refer
     *                    to although they are not tasks
     */
    public static void validateTaskDataPills(
        JsonNode taskJsonNode, ValidationContext context, List<PropertyInfo> taskDefinition,
        boolean skipTaskOrderValidation, Set<String> memberNames) {

        JsonNode parametersJsonNode = taskJsonNode.get("parameters");

        if (parametersJsonNode == null || !parametersJsonNode.isObject()) {
            return;
        }

        JsonNode nameJsonNode = taskJsonNode.get("name");

        String name = nameJsonNode.asString();

        TaskValidationContext taskContext = new TaskValidationContext();

        taskContext.skipTaskOrderValidation = skipTaskOrderValidation;
        taskContext.memberNames = memberNames;
        taskContext.nodeOutputMap = context.getNodeOutputMap();
        taskContext.nodeVariableOutputMap = context.getNodeVariableOutputMap();
        taskContext.currentTaskAncestors = context.getTaskAncestors(name);

        findDataPillsInNode(
            parametersJsonNode, "", name, context.getTaskOutputs(), context.getTaskNames(),
            context.getTaskNameToTypeMap(), context.getErrors(), context.getWarnings(), taskContext,
            context.getAllTasksMap(), taskDefinition, parametersJsonNode);

    }

    private static void findDataPillsInNode(
        JsonNode jsonNode, String currentPath, String currentTaskName, Map<String, PropertyInfo> taskOutput,
        List<String> taskNames, Map<String, String> taskNameToTypeMap, StringBuilder errors,
        StringBuilder warnings, TaskValidationContext context, Map<String, JsonNode> allTasksMap,
        List<PropertyInfo> taskDefinition, JsonNode rootParametersJsonNode) {

        if (isNestedTaskProperty(currentPath, taskDefinition)) {
            return;
        }

        if (jsonNode.isObject()) {
            Set<Map.Entry<String, JsonNode>> fields = jsonNode.properties();

            for (Map.Entry<String, JsonNode> field : fields) {
                if (context.stopProcessing) {
                    return;
                }

                String fieldName = field.getKey();
                JsonNode fieldValue = field.getValue();

                String newPath = currentPath.isEmpty() ? fieldName : currentPath + "." + fieldName;

                findDataPillsInNode(
                    fieldValue, newPath, currentTaskName, taskOutput, taskNames, taskNameToTypeMap, errors, warnings,
                    context, allTasksMap, taskDefinition, rootParametersJsonNode);
            }
        } else if (jsonNode.isArray()) {
            for (int i = 0; i < jsonNode.size(); i++) {
                if (context.stopProcessing) {
                    break;
                }

                findDataPillsInNode(
                    jsonNode.get(i), currentPath + "[" + i + "]", currentTaskName, taskOutput, taskNames,
                    taskNameToTypeMap, errors, warnings, context, allTasksMap, taskDefinition, rootParametersJsonNode);
            }
        } else if (jsonNode.isString() && !context.stopProcessing) {
            String textValue = jsonNode.asString();

            processDataPillsInText(
                textValue, currentPath, currentTaskName, taskOutput, taskNames, taskNameToTypeMap, errors, warnings,
                context, allTasksMap, taskDefinition, rootParametersJsonNode);
        }
    }

    @Nullable
    private static String getExpectedTypeFromDefinition(
        @Nullable String fieldPath, @Nullable List<PropertyInfo> taskDefinition,
        @Nullable JsonNode rootParametersJsonNode) {

        if (taskDefinition == null || fieldPath == null || fieldPath.isEmpty()) {
            return null;
        }

        String[] pathParts = fieldPath.split("\\.");

        List<PropertyInfo> currentProperties = taskDefinition;

        for (String part : pathParts) {
            PropertyInfo foundProperty = findActiveProperty(part, currentProperties, rootParametersJsonNode);

            if (foundProperty == null) {
                return null;
            }

            if (part.equals(pathParts[pathParts.length - 1])) {
                return foundProperty.type();
            }

            if ("OBJECT".equalsIgnoreCase(foundProperty.type()) && foundProperty.nestedProperties() != null) {
                currentProperties = foundProperty.nestedProperties();
            } else {
                return null;
            }
        }

        return null;
    }

    @Nullable
    private static PropertyInfo findActiveProperty(
        String name, List<PropertyInfo> properties, @Nullable JsonNode rootParametersJsonNode) {

        PropertyInfo fallback = null;

        for (PropertyInfo property : properties) {
            if (!name.equals(property.name())) {
                continue;
            }

            String displayCondition = property.displayCondition();

            if (displayCondition == null || displayCondition.isEmpty()) {
                if (fallback == null) {
                    fallback = property;
                }

                continue;
            }

            if (rootParametersJsonNode != null &&
                DisplayConditionEvaluator.evaluate(displayCondition, rootParametersJsonNode)
                    .shouldShow()) {

                return property;
            }
        }

        return fallback;
    }

    private static boolean isLoopTask(String taskName, Map<String, String> taskNameToTypeMap) {
        String taskType = taskNameToTypeMap.get(taskName);

        return taskType != null && taskType.startsWith("loop/");
    }

    private static boolean isDataPillOperandInFormula(String text, String dataPillExpression) {
        String trimmedText = text.trim();

        if (!trimmedText.startsWith("=")) {
            return false;
        }

        String formula = trimmedText.substring(1)
            .trim();

        return !formula.equals("${" + dataPillExpression + "}");
    }

    private static boolean isValidExpressionSyntax(String text) {
        boolean formula = text.trim()
            .startsWith("=");

        int index = text.indexOf("${");

        while (index >= 0) {
            int endIndex = text.indexOf('}', index + 2);

            if (endIndex < 0) {
                return false;
            }

            String content = text.substring(index + 2, endIndex);

            if (content.contains("${")) {
                return false;
            }

            if (!formula && !ACCESSOR_PATH_PATTERN.matcher(content)
                .matches()) {

                return false;
            }

            index = text.indexOf("${", endIndex + 1);
        }

        return true;
    }

    private static boolean isStringWithMultipleDataPills(String text) {
        Matcher matcher = DATA_PILL_PATTERN.matcher(text);
        int count = 0;

        while (matcher.find()) {
            count++;

            if (count > 1) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNestedTaskProperty(
        @Nullable String currentPath, @Nullable List<PropertyInfo> taskDefinition) {

        if (taskDefinition == null || currentPath == null || currentPath.isEmpty()) {
            return false;
        }

        String[] pathParts = currentPath.split("\\.");
        List<PropertyInfo> currentProperties = taskDefinition;

        for (String part : pathParts) {
            String propertyName = part.replaceAll("\\[\\d+]", "");

            PropertyInfo propertyInfo = null;

            for (PropertyInfo curPropertyInfo : currentProperties) {
                if (propertyName.equals(curPropertyInfo.name())) {
                    propertyInfo = curPropertyInfo;

                    break;
                }
            }

            if (propertyInfo == null) {
                return false;
            }

            if (isTaskContainerProperty(propertyInfo)) {
                return true;
            }

            List<PropertyInfo> propertyInfos = getChildProperties(propertyInfo);

            if (propertyInfos != null) {
                currentProperties = propertyInfos;
            } else {
                break;
            }
        }

        return false;
    }

    private static boolean isTaskContainerProperty(PropertyInfo propertyInfo) {
        if (PropertyUtils.isNestedTaskProperty(propertyInfo)) {
            return true;
        }

        PropertyInfo itemPropertyInfo = getArrayItemProperty(propertyInfo);

        return itemPropertyInfo != null && "ARRAY".equalsIgnoreCase(itemPropertyInfo.type()) &&
            isTaskContainerProperty(itemPropertyInfo);
    }

    @Nullable
    private static List<PropertyInfo> getChildProperties(PropertyInfo propertyInfo) {
        PropertyInfo itemPropertyInfo = getArrayItemProperty(propertyInfo);

        if (itemPropertyInfo != null && "OBJECT".equalsIgnoreCase(itemPropertyInfo.type())) {
            return itemPropertyInfo.nestedProperties();
        }

        return propertyInfo.nestedProperties();
    }

    @Nullable
    private static PropertyInfo getArrayItemProperty(PropertyInfo propertyInfo) {
        List<PropertyInfo> propertyInfos = propertyInfo.nestedProperties();

        if (!"ARRAY".equalsIgnoreCase(propertyInfo.type()) || propertyInfos == null || propertyInfos.size() != 1) {
            return null;
        }

        return propertyInfos.getFirst();
    }

    private static boolean isTypeCompatible(String expectedType, @Nullable String actualType) {
        if (actualType == null) {
            return true;
        }

        if (expectedType.equalsIgnoreCase(actualType)) {
            return true;
        }

        if ((expectedType.equalsIgnoreCase("integer") && actualType.equalsIgnoreCase("number")) ||
            (expectedType.equalsIgnoreCase("number") && actualType.equalsIgnoreCase("integer"))) {
            return true;
        }

        return expectedType.equalsIgnoreCase("string");
    }

    private static boolean isOpenObject(@Nullable PropertyInfo propertyInfo) {
        if (propertyInfo == null || !"object".equalsIgnoreCase(propertyInfo.type())) {
            return false;
        }

        List<PropertyInfo> nestedPropertyInfos = propertyInfo.nestedProperties();

        return nestedPropertyInfos == null || nestedPropertyInfos.isEmpty();
    }

    private static String mapTypeToString(@Nullable String propertyType) {
        if (propertyType == null) {
            return "unknown";
        }

        return propertyType.toLowerCase();
    }

    private static void processDataPillsInText(
        String text, String fieldPath, String currentTaskName, Map<String, PropertyInfo> taskOutput,
        List<String> taskNames, Map<String, String> taskNameToTypeMap, StringBuilder errors, StringBuilder warnings,
        TaskValidationContext context, Map<String, JsonNode> allTasksMap, List<PropertyInfo> taskDefinition,
        JsonNode rootParametersJsonNode) {

        if (Evaluator.isLiteral(text)) {
            return;
        }

        if (!isValidExpressionSyntax(text)) {
            StringUtils.appendWithNewline(
                "Property '" + fieldPath + "' has an invalid expression: " + text, errors);

            return;
        }

        Matcher matcher = DATA_PILL_PATTERN.matcher(text);

        while (matcher.find()) {
            if (context.stopProcessing) {
                break;
            }

            String dataPillExpression = matcher.group(1);

            if (context.memberNames.contains(getReferencedTaskName(dataPillExpression))) {
                continue;
            }

            if (!getPropertyPath(dataPillExpression).isEmpty()) {
                validatePropertyReference(
                    dataPillExpression, fieldPath, currentTaskName, taskOutput, taskNames, taskNameToTypeMap, errors,
                    warnings, context, text, allTasksMap, taskDefinition, rootParametersJsonNode);
            } else {
                validateTaskReference(
                    dataPillExpression, fieldPath, taskOutput, allTasksMap, taskNameToTypeMap, errors, text,
                    taskDefinition, rootParametersJsonNode);
            }
        }
    }

    private static void validateLoopItemTypes(
        String dataPillExpression, String loopTaskName, @Nullable String expectedType,
        Map<String, JsonNode> allTasksMap, StringBuilder errors, String text, Map<String, PropertyInfo> taskOutput) {

        JsonNode loopTaskJsonNode = allTasksMap.get(loopTaskName);

        if (loopTaskJsonNode == null || !loopTaskJsonNode.has("parameters")) {
            return;
        }

        JsonNode parametersJsonNode = loopTaskJsonNode.get("parameters");

        if (!parametersJsonNode.has("items")) {
            return;
        }

        JsonNode itemsJsonNode = parametersJsonNode.get("items");

        if (expectedType == null || isDataPillOperandInFormula(text, dataPillExpression)) {
            return;
        }

        // Handle literal array items
        if (itemsJsonNode.isArray()) {
            // Check each item in the loop against the expected type
            for (int i = 0; i < itemsJsonNode.size(); i++) {
                JsonNode itemJsonNode = itemsJsonNode.get(i);

                String actualType = JsonNodeUtils.getJsonNodeType(itemJsonNode);

                if (!isTypeCompatible(expectedType, actualType)) {
                    // Allow any type to be converted to string in interpolation
                    if ("string".equalsIgnoreCase(expectedType) && isStringWithMultipleDataPills(text)) {
                        continue;
                    }

                    String indexedExpression = indexLoopItem(dataPillExpression, i);

                    String errorMessage = "Property '" + indexedExpression + "' in output of 'loop/v1' is of type " +
                        actualType.toLowerCase() + ", not " + expectedType.toLowerCase();

                    // Avoid duplicate errors
                    String errorsString = errors.toString();

                    if (!errorsString.contains(errorMessage)) {
                        StringUtils.appendWithNewline(errorMessage, errors);
                    }
                }
            }
        } else if (itemsJsonNode.isString()) {
            // Handle data pill references like "${task1.items}"
            String items = itemsJsonNode.asString();

            if (items.startsWith("${") && items.endsWith("}")) {
                validateLoopItemTypesFromDataPill(
                    dataPillExpression, items, expectedType, allTasksMap, errors, taskOutput);
            }
        }
    }

    private static String indexLoopItem(String dataPillExpression, int index) {
        Matcher matcher = LOOP_ITEM_SEGMENT_PATTERN.matcher(dataPillExpression);

        return matcher.replaceFirst(".item[" + index + "]");
    }

    private static void validateLoopItemTypesFromDataPill(
        String dataPillExpression, String itemsDataPill, String expectedType, Map<String, JsonNode> allTasksMap,
        StringBuilder errors, Map<String, PropertyInfo> taskOutput) {

        // Extract the data pill content (e.g., "task1.items" from "${task1.items}")
        String dataPillContent = itemsDataPill.substring(2, itemsDataPill.length() - 1);

        // Parse the task name (e.g., "task1" from "task1.items")
        String sourceTaskName = getReferencedTaskName(dataPillContent);
        String sourcePropertyName = getPropertyPath(dataPillContent); // e.g., "elements" from "task1.elements"

        JsonNode sourceTaskJsonNode = allTasksMap.get(sourceTaskName);

        if (sourceTaskJsonNode == null || !sourceTaskJsonNode.has("type")) {
            return;
        }

        // Get the source task's type and find its output definition
        JsonNode typeJsonNode = sourceTaskJsonNode.get("type");

        PropertyInfo sourceTaskOutput = taskOutput.get(typeJsonNode.asString());

        if (sourceTaskOutput == null) {
            return;
        }

        // Find the array property in the source task output (e.g., "elements")
        PropertyInfo arrayProperty = PropertyUtils.findPropertyByName(sourceTaskOutput, sourcePropertyName);

        if (arrayProperty != null) {
            List<PropertyInfo> propertyInfos = arrayProperty.nestedProperties();

            if (propertyInfos != null && !propertyInfos.isEmpty()) {
                // Get the array element definition (first nested property)
                PropertyInfo arrayElementPropertyInfo = propertyInfos.getFirst();

                // Extract the property name from the data pill expression
                // For example, from "loop1.item.propBool" we want "propBool"
                if (dataPillExpression.contains(".item.")) {
                    String[] itemParts = dataPillExpression.split("\\.item\\.");

                    if (itemParts.length > 1) {
                        String propertyName = itemParts[1];

                        if (arrayElementPropertyInfo.nestedProperties() != null) {
                            // Find the specific property within the array element
                            PropertyInfo targetProperty = PropertyUtils.findPropertyByName(
                                arrayElementPropertyInfo, propertyName);

                            if (targetProperty != null) {
                                String actualType = mapTypeToString(targetProperty.type());

                                if (!isTypeCompatible(expectedType, actualType)) {
                                    String errorMessage = String.format(
                                        "Property '%s' in output of 'loop/v1' is of type %s, not %s",
                                        indexLoopItem(dataPillExpression, 0), actualType, expectedType.toLowerCase());

                                    StringUtils.appendWithNewline(errorMessage, errors);
                                }
                            }
                        }
                    }
                } else if (dataPillExpression.endsWith(".item")) {
                    // Handle direct item references like "loop1.item"
                    // When referencing the item directly, we need to determine what type it represents
                    // For arrays of objects, we use the first property of the object as the default type
                    List<PropertyInfo> nestedPropertyInfos = arrayElementPropertyInfo.nestedProperties();

                    if (nestedPropertyInfos != null && !nestedPropertyInfos.isEmpty()) {
                        // Get the first property of the array element as the default type

                        PropertyInfo firstPropertyInfo = nestedPropertyInfos.getFirst();

                        String actualType = mapTypeToString(firstPropertyInfo.type());

                        if (!isTypeCompatible(expectedType, actualType)) {
                            String errorMessage = String.format(
                                "Property '%s' in output of 'loop/v1' is of type %s, not %s",
                                indexLoopItem(dataPillExpression, 0), actualType, expectedType.toLowerCase());

                            StringUtils.appendWithNewline(errorMessage, errors);
                        }
                    } else {
                        // For arrays of primitive types, use the array element type directly
                        String actualType = mapTypeToString(arrayElementPropertyInfo.type());

                        if (!isTypeCompatible(expectedType, actualType)) {
                            String errorMessage = String.format(
                                "Property '%s' in output of 'loop/v1' is of type %s, not %s",
                                indexLoopItem(dataPillExpression, 0), actualType, expectedType.toLowerCase());

                            StringUtils.appendWithNewline(errorMessage, errors);
                        }
                    }
                }
            }
        }
    }

    private static void validatePropertyReference(
        String dataPillExpression, String fieldPath, String currentTaskName,
        Map<String, PropertyInfo> taskOutputMap, List<String> taskNames, Map<String, String> taskNameToTypeMap,
        StringBuilder errors, StringBuilder warnings, TaskValidationContext context, String text,
        Map<String, JsonNode> allTasksMap, List<PropertyInfo> taskDefinition, JsonNode rootParametersJsonNode) {

        String referencedTaskName = getReferencedTaskName(dataPillExpression);
        String propertyName = getPropertyPath(dataPillExpression);

        if (!allTasksMap.containsKey(referencedTaskName) && isAccessorPath(dataPillExpression)) {
            appendUnknownNodeError(
                dataPillExpression, referencedTaskName, propertyName, allTasksMap, taskNameToTypeMap, errors);

            return;
        }

        // Skip task order validation for nested tasks (e.g., condition flow tasks)
        if (!context.skipTaskOrderValidation) {
            // Check task order
            int currentTaskIndex = taskNames.indexOf(currentTaskName);
            int referencedTaskIndex = taskNames.indexOf(referencedTaskName);

            // Special case: allow loop tasks to reference their own 'item' output within their iteratee
            // This handles the case where nested tasks inside a loop's iteratee can reference loop.item
            boolean isLoopItemReference = (propertyName.equals("item") || propertyName.startsWith("item.")) &&
                isLoopTask(referencedTaskName, taskNameToTypeMap);

            Optional<Boolean> graphReferenceAllowed = GraphReferenceUtils.isReferenceAllowed(
                currentTaskName, referencedTaskName, allTasksMap);

            boolean wrongTaskOrder = graphReferenceAllowed
                .map(allowed -> !allowed)
                .orElseGet(() -> referencedTaskIndex >= currentTaskIndex && !isLoopItemReference &&
                    !isVariablePropertyReference(referencedTaskName, propertyName, context) &&
                    !LoopReferenceUtils.isWithinSameLoopBody(currentTaskName, referencedTaskName, allTasksMap));

            if (wrongTaskOrder) {
                StringUtils.appendWithNewline(
                    "Wrong task order: You can't reference '" + dataPillExpression + "' in " + currentTaskName, errors);
                context.stopProcessing = true;

                return;
            }
        }

        String referencedTaskType = taskNameToTypeMap.get(referencedTaskName);

        if (referencedTaskType != null) {
            validatePropertyInOutput(
                dataPillExpression, referencedTaskType, propertyName, fieldPath, taskOutputMap,
                getNodeOutputInfo(referencedTaskName, context), getVariableOutputInfo(referencedTaskName, context),
                errors, warnings, text, referencedTaskName, allTasksMap, taskDefinition, rootParametersJsonNode);
        }
    }

    private static void appendUnknownNodeError(
        String dataPillExpression, String referencedTaskName, String propertyName, Map<String, JsonNode> allTasksMap,
        Map<String, String> taskNameToTypeMap, StringBuilder errors) {

        String inputName = getReferencedTaskName(propertyName);

        if (INPUT_PREFIXES.contains(referencedTaskName) && inputName.equals(propertyName) &&
            allTasksMap.containsKey(inputName) &&
            WorkflowValidator.VALID_INPUT_TYPES.contains(taskNameToTypeMap.get(inputName))) {

            StringUtils.appendWithNewline(
                "Input '" + inputName + "' is referenced as '${" + dataPillExpression + "}'; use '${" + inputName +
                    "}' instead.",
                errors);

            return;
        }

        StringUtils.appendWithNewline("Task '" + referencedTaskName + "' doesn't exist.", errors);
    }

    private static boolean isAccessorPath(String dataPillExpression) {
        Matcher matcher = ACCESSOR_PATH_PATTERN.matcher(dataPillExpression);

        return matcher.matches();
    }

    private static String getReferencedTaskName(String dataPillExpression) {
        int propertyPathIndex = getPropertyPathIndex(dataPillExpression);

        return propertyPathIndex < 0 ? dataPillExpression : dataPillExpression.substring(0, propertyPathIndex);
    }

    private static String getPropertyPath(String dataPillExpression) {
        int propertyPathIndex = getPropertyPathIndex(dataPillExpression);

        if (propertyPathIndex < 0) {
            return "";
        }

        if (dataPillExpression.charAt(propertyPathIndex) == '.') {
            return dataPillExpression.substring(propertyPathIndex + 1);
        }

        return dataPillExpression.substring(propertyPathIndex);
    }

    private static int getPropertyPathIndex(String dataPillExpression) {
        int dotIndex = dataPillExpression.indexOf('.');
        int bracketIndex = dataPillExpression.indexOf('[');

        if (dotIndex < 0) {
            return bracketIndex;
        }

        if (bracketIndex < 0) {
            return dotIndex;
        }

        return Math.min(dotIndex, bracketIndex);
    }

    private static boolean isVariablePropertyReference(
        String referencedTaskName, String propertyName, TaskValidationContext context) {

        PropertyInfo variableOutputInfo = getVariableOutputInfo(referencedTaskName, context);

        return variableOutputInfo != null && PropertyUtils.checkPropertyExists(variableOutputInfo, propertyName);
    }

    @Nullable
    private static PropertyInfo getNodeOutputInfo(String referencedTaskName, TaskValidationContext context) {
        if (context.currentTaskAncestors.contains(referencedTaskName)) {
            return null;
        }

        return context.nodeOutputMap.get(referencedTaskName);
    }

    @Nullable
    private static PropertyInfo getVariableOutputInfo(String referencedTaskName, TaskValidationContext context) {
        if (!context.currentTaskAncestors.contains(referencedTaskName)) {
            return null;
        }

        return context.nodeVariableOutputMap.get(referencedTaskName);
    }

    private static void validatePropertyInOutput(
        String dataPillExpression, String referencedTaskType, String propertyName, String fieldPath,
        Map<String, PropertyInfo> taskOutput, @Nullable PropertyInfo nodeOutputInfo,
        @Nullable PropertyInfo variableOutputInfo, StringBuilder errors, StringBuilder warnings, String text,
        String referencedTaskName, Map<String, JsonNode> allTasksMap, List<PropertyInfo> taskDefinition,
        JsonNode rootParametersJsonNode) {

        // Special handling for loop tasks - they auto-generate 'item' output based on the 'items' parameter
        if (referencedTaskType.startsWith("loop/") && propertyName.startsWith("item")) {
            // Get the expected type from task definition if available
            String expectedType = getExpectedTypeFromDefinition(fieldPath, taskDefinition, rootParametersJsonNode);

            validateLoopItemTypes(
                dataPillExpression, referencedTaskName, expectedType, allTasksMap, errors, text, taskOutput);

            return;
        }

        if (variableOutputInfo != null && PropertyUtils.checkPropertyExists(variableOutputInfo, propertyName)) {
            if (!isOpenObject(PropertyUtils.getProperty(variableOutputInfo, propertyName))) {
                validateTypeCompatibility(
                    dataPillExpression, referencedTaskType, propertyName, fieldPath, variableOutputInfo, errors, text,
                    taskDefinition, rootParametersJsonNode);
            }

            return;
        }

        if (nodeOutputInfo != null) {
            if (PropertyUtils.checkPropertyExists(nodeOutputInfo, propertyName)) {
                validateTypeCompatibility(
                    dataPillExpression, referencedTaskType, propertyName, fieldPath, nodeOutputInfo, errors, text,
                    taskDefinition, rootParametersJsonNode);
            } else {
                StringUtils.appendWithNewline(
                    "Property '" + dataPillExpression + "' does not exist in the output of '" + referencedTaskType +
                        "'",
                    errors);
            }

            return;
        }

        PropertyInfo outputInfo = taskOutput.get(referencedTaskType);
        if (outputInfo != null) {
            boolean propertyExists = PropertyUtils.checkPropertyExists(outputInfo, propertyName);

            if (!propertyExists) {
                StringUtils.appendWithNewline(
                    "Property '" + dataPillExpression + "' might not exist in the output of '" + referencedTaskType +
                        "'",
                    warnings);

                return;
            }

            validateTypeCompatibility(
                dataPillExpression, referencedTaskType, propertyName, fieldPath, outputInfo, errors, text,
                taskDefinition, rootParametersJsonNode);
        } else {
            StringUtils.appendWithNewline(
                "Property '" + dataPillExpression + "' might not exist in the output of '" + referencedTaskType + "'",
                warnings);
        }
    }

    private static void validateTaskReference(
        String dataPillExpression, String fieldPath, Map<String, PropertyInfo> taskOutput,
        Map<String, JsonNode> allTasksMap, Map<String, String> taskNameToTypeMap, StringBuilder errors, String text,
        List<PropertyInfo> taskDefinition, JsonNode rootParametersJsonNode) {

        if (!allTasksMap.containsKey(dataPillExpression)) {
            StringUtils.appendWithNewline("Task '" + dataPillExpression + "' doesn't exist.", errors);

            return;
        }

        String referencedType = taskNameToTypeMap.get(dataPillExpression);

        if (referencedType == null || !WorkflowValidator.VALID_INPUT_TYPES.contains(referencedType)) {
            return;
        }

        PropertyInfo outputInfo = taskOutput.get(dataPillExpression);

        if (outputInfo != null) {
            validateInputTypeCompatibility(
                dataPillExpression, fieldPath, outputInfo, errors, text, taskDefinition, rootParametersJsonNode);
        }
    }

    private static void validateInputTypeCompatibility(
        String dataPillExpression, String fieldPath, PropertyInfo outputInfo, StringBuilder errors, String text,
        List<PropertyInfo> taskDefinition, JsonNode rootParametersJsonNode) {

        String actualType = outputInfo.type();
        String expectedType = getExpectedTypeFromDefinition(fieldPath, taskDefinition, rootParametersJsonNode);

        if (expectedType == null || actualType == null || isDataPillOperandInFormula(text, dataPillExpression)) {
            return;
        }

        if (!isTypeCompatible(expectedType, actualType)) {
            StringUtils.appendWithNewline(
                "Input property '" + dataPillExpression + "' is of type " + actualType.toLowerCase() + ", not "
                    + expectedType.toLowerCase(),
                errors);
        }
    }

    private static void validateTypeCompatibility(
        String dataPillExpression, String referencedTaskType, String propertyName, String fieldPath,
        PropertyInfo outputInfo, StringBuilder errors, String text, List<PropertyInfo> taskDefinition,
        JsonNode rootParametersJsonNode) {

        PropertyInfo actualPropertyInfo = PropertyUtils.getProperty(outputInfo, propertyName);

        String actualType = actualPropertyInfo == null ? null : actualPropertyInfo.type();

        // Get the expected type from task definition if available
        String expectedType = getExpectedTypeFromDefinition(fieldPath, taskDefinition, rootParametersJsonNode);

        if (expectedType != null && actualType != null &&
            !isTypeCompatible(expectedType, actualType)) {

            if (isDataPillOperandInFormula(text, dataPillExpression)) {
                return;
            }

            if ("file_entry".equalsIgnoreCase(expectedType) && isOpenObject(actualPropertyInfo)) {
                return;
            }

            // Allow any type to be converted to string in interpolation
            if ("string".equalsIgnoreCase(expectedType) && isStringWithMultipleDataPills(text)) {
                return;
            }

            StringUtils.appendWithNewline(
                "Property '" + dataPillExpression + "' in output of '" + referencedTaskType +
                    "' is of type " + actualType.toLowerCase() + ", not " + expectedType.toLowerCase(),
                errors);
        }
    }

    private static class TaskValidationContext {
        boolean stopProcessing = false;
        boolean skipTaskOrderValidation = false;
        Map<String, PropertyInfo> nodeOutputMap = Map.of();
        Map<String, PropertyInfo> nodeVariableOutputMap = Map.of();
        Set<String> currentTaskAncestors = Set.of();
        Set<String> memberNames = Set.of();
    }
}
