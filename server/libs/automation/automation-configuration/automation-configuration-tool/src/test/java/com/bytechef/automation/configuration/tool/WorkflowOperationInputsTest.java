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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationType;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.DeleteParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkflowOperationInputsTest {

    private static final WorkflowOperationInput SET = new WorkflowOperationInput(
        WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null);

    @Test
    void testMapsEveryKind() {
        assertThat(
            WorkflowOperationInputs.toOperations(
                List.of(
                    SET,
                    new WorkflowOperationInput(
                        WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, List.of("channel")),
                    new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "gmail_1", Map.of(), List.of()))))
                        .containsExactly(
                            new SetParameters("slack_1", Map.of("text", "Hi")),
                            new DeleteParameters("slack_1", List.of("channel")), new RemoveNode("gmail_1"));
    }

    @Test
    void testNamesTheMissingField() {
        assertRefused(
            "operations[0]: SET_PARAMETERS needs values",
            new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of(), null));
        assertRefused(
            "operations[1]: DELETE_PARAMETERS needs paths", SET,
            new WorkflowOperationInput(WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, null));
        assertRefused("operations[0]: needs op", new WorkflowOperationInput(null, "slack_1", null, null));
        assertRefused(
            "operations[0]: needs node",
            new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, " ", Map.of("text", "Hi"), null));
        assertRefused(
            "operations[0]: needs node",
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, null, null, null));
        assertRefused("operations[1]: needs op", SET, null);
    }

    @Test
    void testRefusesTheFieldOfTheOtherOperation() {
        assertRefused(
            "operations[0]: SET_PARAMETERS takes values, not paths; delete parameters with a separate " +
                "DELETE_PARAMETERS operation",
            new WorkflowOperationInput(
                WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of("channel")));
        assertRefused(
            "operations[0]: DELETE_PARAMETERS takes paths, not values; set parameters with a separate " +
                "SET_PARAMETERS operation",
            new WorkflowOperationInput(
                WorkflowOperationType.DELETE_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of("channel")));
    }

    @Test
    void testRefusesValuesAndPathsOfARemoval() {
        String message = "operations[0]: REMOVE_NODE takes only node; it removes the whole node";

        assertRefused(
            message,
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "slack_1", Map.of("text", "Hi"), null));
        assertRefused(
            message,
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "slack_1", null, List.of("text")));
    }

    @Test
    void testAcceptsAnEmptyFieldOfTheOtherOperation() {
        assertThat(
            WorkflowOperationInputs.toOperations(
                List.of(
                    new WorkflowOperationInput(
                        WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of()))))
                            .containsExactly(new SetParameters("slack_1", Map.of("text", "Hi")));
    }

    @Test
    void testRefusesAnEmptyPath() {
        assertRefused(
            "operations[0]: DELETE_PARAMETERS has an empty path",
            new WorkflowOperationInput(
                WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, Collections.singletonList(null)));
    }

    private static void assertRefused(String message, @Nullable WorkflowOperationInput... workflowOperationInputs) {
        assertThatThrownBy(() -> WorkflowOperationInputs.toOperations(Arrays.asList(workflowOperationInputs)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(message);
    }
}
