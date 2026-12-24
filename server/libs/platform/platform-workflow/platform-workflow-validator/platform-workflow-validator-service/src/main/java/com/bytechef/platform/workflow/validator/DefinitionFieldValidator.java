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

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.workflow.contributor.WorkflowReservedWords;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.workflow.validator.outline.NestedTaskGroup;
import com.bytechef.platform.workflow.validator.outline.NestedTaskSlots;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Reports the definition fields that saving a workflow refuses as errors, and unknown fields of nested tasks, which the
 * save keeps and a run ignores, as warnings.
 *
 * @author Ivica Cardic
 */
class DefinitionFieldValidator {

    private DefinitionFieldValidator() {
    }

    static void validate(JsonNode workflowJsonNode, StringBuilder errors, StringBuilder warnings) {
        if (!workflowJsonNode.isObject()) {
            return;
        }

        validateFields(workflowJsonNode, "", errors);

        for (JsonNode taskJsonNode : workflowJsonNode.path(WorkflowConstants.TASKS)) {
            validateNestedTasks(taskJsonNode, warnings);
        }
    }

    private static void validateNestedTasks(JsonNode taskJsonNode, StringBuilder warnings) {
        JsonNode typeJsonNode = taskJsonNode.path(WorkflowConstants.TYPE);

        List<NestedTaskGroup> nestedTaskGroups = NestedTaskSlots.nestedTaskGroups(
            typeJsonNode.asString(""), taskJsonNode.get(WorkflowConstants.PARAMETERS));

        for (NestedTaskGroup nestedTaskGroup : nestedTaskGroups) {
            for (JsonNode nestedTaskJsonNode : nestedTaskGroup.tasks()) {
                for (String fieldName : nestedTaskJsonNode.propertyNames()) {
                    if (!WorkflowReservedWords.contains(fieldName)) {
                        StringUtils.appendWithNewline(
                            getUnknownFieldMessage(nestedTaskJsonNode, fieldName, nestedTaskGroup.label()), warnings);
                    }
                }

                validateNestedTasks(nestedTaskJsonNode, warnings);
            }
        }
    }

    private static void validateFields(JsonNode jsonNode, String path, StringBuilder errors) {
        for (String fieldName : jsonNode.propertyNames()) {
            if (!WorkflowReservedWords.contains(fieldName)) {
                StringUtils.appendWithNewline(getUnknownFieldMessage(jsonNode, fieldName, path), errors);
            }

            JsonNode fieldJsonNode = jsonNode.get(fieldName);

            boolean outputs = WorkflowConstants.OUTPUTS.equals(fieldName);

            if (!fieldJsonNode.isArray()) {
                if (outputs && !fieldJsonNode.isNull()) {
                    StringUtils.appendWithNewline(
                        "Field '" + PropertyUtils.buildPropertyPath(path, fieldName) + "' must be an array", errors);
                }

                continue;
            }

            for (int i = 0; i < fieldJsonNode.size(); i++) {
                JsonNode itemJsonNode = fieldJsonNode.get(i);

                String itemPath = PropertyUtils.buildPropertyPath(path, fieldName + "[" + i + "]");

                if (!itemJsonNode.isObject()) {
                    if (outputs) {
                        StringUtils.appendWithNewline("Field '" + itemPath + "' must be an object", errors);
                    }

                    continue;
                }

                if (outputs) {
                    validateOutputField(itemJsonNode, WorkflowConstants.NAME, itemPath, errors);
                    validateOutputField(itemJsonNode, WorkflowConstants.VALUE, itemPath, errors);
                }

                validateFields(itemJsonNode, itemPath, errors);
            }
        }
    }

    private static void validateOutputField(
        JsonNode outputJsonNode, String fieldName, String path, StringBuilder errors) {

        if (!outputJsonNode.hasNonNull(fieldName)) {
            StringUtils.appendWithNewline(
                ValidationErrorUtils.missingDefinitionField(fieldName, path), errors);
        }
    }

    private static String getUnknownFieldMessage(JsonNode jsonNode, String fieldName, String path) {
        if (path.isEmpty()) {
            return ValidationErrorUtils.unknownWorkflowField(fieldName);
        }

        JsonNode nameJsonNode = jsonNode.path(WorkflowConstants.NAME);
        JsonNode typeJsonNode = jsonNode.path(WorkflowConstants.TYPE);

        if (nameJsonNode.isString() && typeJsonNode.isString() && !path.startsWith(WorkflowConstants.INPUTS)) {
            return ValidationErrorUtils.unknownNodeField(
                nameJsonNode.asString(), typeJsonNode.asString(), fieldName);
        }

        return ValidationErrorUtils.unknownDefinitionField(fieldName, path);
    }
}
