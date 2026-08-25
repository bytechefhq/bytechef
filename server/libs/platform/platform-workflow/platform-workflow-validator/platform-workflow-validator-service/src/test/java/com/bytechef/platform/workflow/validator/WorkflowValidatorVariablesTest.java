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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class WorkflowValidatorVariablesTest {

    private static final Map<String, List<PropertyInfo>> TASK_DEFINITION_MAP = Map.of(
        "component/v1/action1", List.of(
            new PropertyInfo("name", "STRING", null, false, true, null, null),
            new PropertyInfo("surname", "STRING", null, false, false, null, null)),
        "manual/v1/manual", List.of());

    private static final Map<String, PropertyInfo> TASK_OUTPUT_MAP = Map.of(
        "component/v1/action1", new PropertyInfo("actionResult", "STRING", null, false, false, null, null),
        "manual/v1/manual", new PropertyInfo("triggerResult", "STRING", null, false, false, null, null));

    @BeforeAll
    public static void beforeAll() {
        JsonUtils.setObjectMapper(
            JsonMapper.builder()
                .build());
    }

    @Test
    void testVariablePillsAreValidReferences() {
        String workflow = """
            {
                "label": "Test Workflow",
                "description": "Uses variables",
                "triggers": [
                    {
                        "label": "Manual Trigger",
                        "name": "trigger_1",
                        "type": "manual/v1/manual",
                        "parameters": {}
                    }
                ],
                "tasks": [
                    {
                        "label": "First Task",
                        "name": "task_1",
                        "type": "component/v1/action1",
                        "parameters": {
                            "name": "${vars.API_URL}"
                        }
                    },
                    {
                        "label": "Second Task",
                        "name": "task_2",
                        "type": "component/v1/action1",
                        "parameters": {
                            "name": "${vars.API_URL}",
                            "surname": "Bearer ${vars.API_TOKEN} for ${task_1.actionResult}"
                        }
                    }
                ]
            }
            """;

        StringBuilder errors = new StringBuilder();
        StringBuilder warnings = new StringBuilder();

        validate(workflow, errors, warnings);

        assertEquals("", errors.toString());
        assertEquals("", warnings.toString());
    }

    @Test
    void testBareVarsReferenceIsStillReported() {
        String workflow = """
            {
                "label": "Test Workflow",
                "description": "Uses variables",
                "tasks": [
                    {
                        "label": "First Task",
                        "name": "task_1",
                        "type": "component/v1/action1",
                        "parameters": {
                            "name": "${vars}"
                        }
                    }
                ]
            }
            """;

        StringBuilder errors = new StringBuilder();

        validate(workflow, errors, new StringBuilder());

        assertNotEquals("", errors.toString());
    }

    @Test
    void testVariablePillsInTriggerParametersAreReported() {
        String workflow = """
            {
                "label": "Test Workflow",
                "description": "Uses variables",
                "triggers": [
                    {
                        "label": "Manual Trigger",
                        "name": "trigger_1",
                        "type": "manual/v1/manual",
                        "parameters": {
                            "channel": "${vars.CHANNEL}"
                        }
                    }
                ]
            }
            """;

        StringBuilder errors = new StringBuilder();

        validate(workflow, errors, new StringBuilder());

        assertTrue(
            errors.toString()
                .contains("[trigger_1] Workflow variables cannot be used in trigger parameters."));
    }

    private static void validate(String workflow, StringBuilder errors, StringBuilder warnings) {
        WorkflowValidator.TaskDefinitionProvider taskDefinitionProvider =
            (taskType, kind) -> TASK_DEFINITION_MAP.get(taskType);
        WorkflowValidator.TaskOutputProvider taskOutputProvider =
            (taskType, kind, warningsBuilder) -> TASK_OUTPUT_MAP.get(taskType);
        WorkflowValidator.ClusterTypesProvider clusterTypesProvider = taskType -> List.of();

        WorkflowValidator.validateWorkflow(
            workflow, taskDefinitionProvider, taskOutputProvider, clusterTypesProvider, new HashMap<>(),
            new HashMap<>(), new HashMap<>(), errors, warnings);
    }
}
