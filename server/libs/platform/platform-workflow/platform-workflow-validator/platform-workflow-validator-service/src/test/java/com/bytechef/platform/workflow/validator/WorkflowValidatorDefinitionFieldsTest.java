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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowValidatorDefinitionFieldsTest {

    @Test
    void testValidateWorkflowNamesTheUnknownFieldOfATask() {
        assertThat(validate("""
            {"description": "", "tasks": [{"name": "condition_1", "type": "condition/v1", "parameters": {},
                "slots": {"caseTrue": []}}]}
            """)).isEqualTo(
            "[condition_1] Unknown field 'slots'. Remove it, or move it into 'parameters' if it is a parameter of " +
                "'condition/v1'");
    }

    @Test
    void testValidateWorkflowNamesTheUnknownFieldOfATrigger() {
        assertThat(validate("""
            {"description": "", "triggers": [{"name": "trigger_1", "type": "manual/v1/manual", "interval": 5}],
                "tasks": []}
            """)).startsWith("[trigger_1] Unknown field 'interval'.");
    }

    @Test
    void testValidateWorkflowNamesTheUnknownFieldOfTheWorkflow() {
        assertThat(validate("""
            {"description": "", "tasks": [], "nodes": []}
            """)).isEqualTo("Unknown workflow field 'nodes'");
    }

    @Test
    void testValidateWorkflowNamesTheUnknownFieldOfAnInput() {
        assertThat(validate("""
            {"description": "", "inputs": [{"name": "email", "type": "string", "format": "email"}], "tasks": []}
            """)).isEqualTo("Unknown field 'format' in 'inputs[0]'");
    }

    @Test
    void testValidateWorkflowReportsAnOutputWithoutAName() {
        assertThat(validate("""
            {"description": "", "tasks": [], "outputs": [{"value": "1"}, {"name": "total"}]}
            """)).isEqualTo(
            "Missing required field 'name' in 'outputs[0]'\nMissing required field 'value' in 'outputs[1]'");
    }

    @Test
    void testValidateWorkflowReportsOutputsThatAreNoListOfObjects() {
        assertThat(validate("""
            {"description": "", "tasks": [], "outputs": {"total": "1"}}
            """)).isEqualTo("Field 'outputs' must be an array");
        assertThat(validate("""
            {"description": "", "tasks": [], "outputs": ["total", null]}
            """)).isEqualTo("Field 'outputs[0]' must be an object\nField 'outputs[1]' must be an object");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"description\": \"\", \"tasks\": []}",
        "{\"description\": \"\", \"tasks\": [], \"nodes\": []}",
        "{\"description\": \"\", \"tasks\": [], \"tags\": [\"a\"], \"category\": \"b\"}",
        "{\"description\": \"\", \"tasks\": [], \"metadata\": {\"any\": {\"thing\": 1}}}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": [{\"name\": \"a\"}]}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": null}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": {\"a\": 1}}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": [\"a\"]}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": [null]}",
        "{\"description\": \"\", \"tasks\": [\"a\"]}",
        "{\"description\": \"\", \"tasks\": [null]}",
        "{\"description\": \"\", \"tasks\": [], \"outputs\": [{\"name\": \"a\", \"value\": \"1\"}]}",
        "{\"description\": \"\", \"tasks\": [{\"name\": \"a_1\", \"type\": \"a/v1/b\", \"connections\": "
            + "{\"a\": {\"componentName\": \"a\", \"componentVersion\": 1}}, \"clusterElements\": {}, "
            + "\"maxRetries\": 1, \"timeout\": \"1m\", \"disabled\": false}]}",
        "{\"description\": \"\", \"tasks\": [{\"name\": \"a_1\", \"type\": \"a/v1/b\", \"connectionId\": 5}]}",
        "{\"description\": \"\", \"tasks\": [{\"name\": \"a_1\", \"type\": \"a/v1/b\", \"pre\": "
            + "[{\"name\": \"a_2\", \"type\": \"a/v1/b\", \"slots\": 1}]}]}"
    })
    void testValidateWorkflowRefusesTheFieldsTheSaveRefuses(String definition) {
        Throwable saveFailure = catchThrowable(() -> new Workflow(definition, Workflow.Format.JSON));

        assertThat(validate(definition).isEmpty()).isEqualTo(saveFailure == null);
    }

    private static String validate(String definition) {
        StringBuilder errors = new StringBuilder();

        WorkflowValidator.validateWorkflow(
            definition, (taskType, kind) -> List.of(), (taskType, kind, warnings) -> null, null, new HashMap<>(),
            new HashMap<>(), new HashMap<>(), errors, new StringBuilder());

        return errors.toString();
    }
}
