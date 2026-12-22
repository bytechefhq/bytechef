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
import com.bytechef.automation.configuration.tool.model.WorkflowTaskPositionInput;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.DeleteParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutClusterElement;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutTask;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.TaskPosition;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkflowOperationInputsTest {

    private static final WorkflowOperationInput SET = new WorkflowOperationInput(
        WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null, null, null, null, null);

    @Test
    void testMapsEveryKind() {
        assertThat(
            WorkflowOperationInputs.toOperations(
                List.of(
                    SET,
                    new WorkflowOperationInput(
                        WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, List.of("channel"), null, null, null,
                        null),
                    new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "gmail_1", Map.of(), List.of(), null,
                        null, null, null))))
                            .containsExactly(
                                new SetParameters("slack_1", Map.of("text", "Hi")),
                                new DeleteParameters("slack_1", List.of("channel")), new RemoveNode("gmail_1"));
    }

    @Test
    void testNamesTheMissingField() {
        assertRefused(
            "operations[0]: SET_PARAMETERS needs values",
            new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of(), null, null, null,
                null, null));
        assertRefused(
            "operations[1]: DELETE_PARAMETERS needs paths", SET,
            new WorkflowOperationInput(WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, null, null, null, null,
                null));
        assertRefused("operations[0]: needs op",
            new WorkflowOperationInput(null, "slack_1", null, null, null, null, null, null));
        assertRefused(
            "operations[0]: needs node",
            new WorkflowOperationInput(WorkflowOperationType.SET_PARAMETERS, " ", Map.of("text", "Hi"), null, null,
                null, null, null));
        assertRefused(
            "operations[0]: needs node",
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, null, null, null, null, null, null, null));
        assertRefused("operations[1]: needs op", SET, null);
    }

    @Test
    void testRefusesTheFieldOfTheOtherOperation() {
        assertRefused(
            "operations[0]: SET_PARAMETERS takes values, not paths; delete parameters with a separate " +
                "DELETE_PARAMETERS operation",
            new WorkflowOperationInput(
                WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of("channel"), null, null,
                null, null));
        assertRefused(
            "operations[0]: DELETE_PARAMETERS takes paths, not values; set parameters with a separate " +
                "SET_PARAMETERS operation",
            new WorkflowOperationInput(
                WorkflowOperationType.DELETE_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of("channel"), null,
                null, null, null));
    }

    @Test
    void testRefusesValuesAndPathsOfARemoval() {
        String message = "operations[0]: REMOVE_NODE takes only node; it removes the whole node";

        assertRefused(
            message,
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "slack_1", Map.of("text", "Hi"), null, null,
                null, null, null));
        assertRefused(
            message,
            new WorkflowOperationInput(WorkflowOperationType.REMOVE_NODE, "slack_1", null, List.of("text"), null,
                null, null, null));
    }

    @Test
    void testMapsAPutTask() {
        Map<String, Object> task = Map.of("type", "slack/v1/send");

        assertThat(
            WorkflowOperationInputs.toOperations(
                List.of(
                    putTask(null, task, new WorkflowTaskPositionInput(null, null, "loop_1", "iteratee", 1, "a", 2)),
                    putTask(" ", task, new WorkflowTaskPositionInput(null, null, null, null, null, null, null)),
                    putTask("slack_1", Map.of("name", "slack_1", "type", "a"), null)))).containsExactly(
                        new PutTask(task, new TaskPosition(null, null, "loop_1", "iteratee", 1, "a", 2)),
                        new PutTask(task, null), new PutTask(Map.of("name", "slack_1", "type", "a"), null));
    }

    @Test
    void testRefusesABadPutTask() {
        Map<String, Object> task = Map.of("type", "slack/v1/send");

        assertRefused("operations[0]: PUT_TASK needs task", putTask(null, null, null));
        assertRefused("operations[0]: PUT_TASK needs task", putTask(null, Map.of(), null));
        assertRefused(
            "operations[0]: PUT_TASK takes no node; the name goes in task, and the place of a new task in position",
            putTask("slack_1", task, null));
        assertRefused(
            "operations[0]: PUT_TASK takes task and position, not values or paths; parameters go in task",
            new WorkflowOperationInput(
                WorkflowOperationType.PUT_TASK, null, Map.of("text", "Hi"), null, new LinkedHashMap<>(task), null, null,
                null));
        assertRefused(
            "operations[0]: SET_PARAMETERS takes no task or position; use PUT_TASK",
            new WorkflowOperationInput(
                WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null, new LinkedHashMap<>(task),
                null, null, null));
        assertRefused(
            "operations[0]: REMOVE_NODE takes no task or position; use PUT_TASK",
            new WorkflowOperationInput(
                WorkflowOperationType.REMOVE_NODE, "slack_1", null, null, null,
                new WorkflowTaskPositionInput("a", null, null, null, null, null, null), null, null));
    }

    @Test
    void testMapsAPutClusterElement() {
        Map<String, Object> element = Map.of("type", "slack/v1/sendMessage");

        assertThat(
            WorkflowOperationInputs.toOperations(List.of(putClusterElement("aiAgent_1", "tools", element))))
                .containsExactly(new PutClusterElement("aiAgent_1", "tools", element));
    }

    @Test
    void testRefusesABadPutClusterElement() {
        Map<String, Object> element = Map.of("type", "slack/v1/sendMessage");

        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT needs node, the task or cluster element that holds the element",
            putClusterElement(null, "tools", element));
        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT needs clusterElementType, such as model or tools",
            putClusterElement("aiAgent_1", " ", element));
        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT needs element", putClusterElement("aiAgent_1", "tools", null));
        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT needs element", putClusterElement("aiAgent_1", "tools", Map.of()));
        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT takes node, clusterElementType and element, not values or paths; " +
                "parameters go in element",
            new WorkflowOperationInput(
                WorkflowOperationType.PUT_CLUSTER_ELEMENT, "aiAgent_1", Map.of("text", "Hi"), null, null, null, "tools",
                new LinkedHashMap<>(element)));
        assertRefused(
            "operations[0]: PUT_CLUSTER_ELEMENT takes no task or position; use PUT_TASK",
            new WorkflowOperationInput(
                WorkflowOperationType.PUT_CLUSTER_ELEMENT, "aiAgent_1", null, null, new LinkedHashMap<>(element), null,
                "tools", null));
    }

    @Test
    void testRefusesAnElementOfAnotherOperation() {
        LinkedHashMap<String, Object> element = new LinkedHashMap<>(Map.of("type", "slack/v1/sendMessage"));

        assertRefused(
            "operations[0]: PUT_TASK takes no clusterElementType or element; use PUT_CLUSTER_ELEMENT",
            new WorkflowOperationInput(
                WorkflowOperationType.PUT_TASK, null, null, null, element, null, "tools", null));
        assertRefused(
            "operations[0]: SET_PARAMETERS takes no clusterElementType or element; use PUT_CLUSTER_ELEMENT",
            new WorkflowOperationInput(
                WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), null, null, null, null,
                element));
    }

    private static WorkflowOperationInput putClusterElement(
        @Nullable String node, @Nullable String clusterElementType, @Nullable Map<String, Object> element) {

        return new WorkflowOperationInput(
            WorkflowOperationType.PUT_CLUSTER_ELEMENT, node, null, null, null, null, clusterElementType,
            element == null ? null : new LinkedHashMap<>(element));
    }

    @Test
    void testNamesTheParentOfAPositionWithAnIndex() {
        Map<String, Object> task = Map.of("type", "slack/v1/send");

        assertThat(
            WorkflowOperationInputs.getNodesWithArrayIndex(
                List.of(
                    putTask(null, task, new WorkflowTaskPositionInput("a_1", null, null, null, null, null, null)),
                    putTask(null, task, new WorkflowTaskPositionInput(null, null, "loop_1", null, 0, null, null)),
                    putTask(
                        null, task, new WorkflowTaskPositionInput(null, null, "forkJoin_1", null, null, null, 1)))))
                            .containsExactly("loop_1", "forkJoin_1");
    }

    private static WorkflowOperationInput putTask(
        @Nullable String node, @Nullable Map<String, Object> task,
        @Nullable WorkflowTaskPositionInput workflowTaskPositionInput) {

        return new WorkflowOperationInput(
            WorkflowOperationType.PUT_TASK, node, null, null, task == null ? null : new LinkedHashMap<>(task),
            workflowTaskPositionInput, null, null);
    }

    @Test
    void testAcceptsAnEmptyFieldOfTheOtherOperation() {
        assertThat(
            WorkflowOperationInputs.toOperations(
                List.of(
                    new WorkflowOperationInput(
                        WorkflowOperationType.SET_PARAMETERS, "slack_1", Map.of("text", "Hi"), List.of(), null, null,
                        null, null))))
                            .containsExactly(new SetParameters("slack_1", Map.of("text", "Hi")));
    }

    @Test
    void testRefusesAnEmptyPath() {
        assertRefused(
            "operations[0]: DELETE_PARAMETERS has an empty path",
            new WorkflowOperationInput(
                WorkflowOperationType.DELETE_PARAMETERS, "slack_1", null, Collections.singletonList(null), null, null,
                null, null));
    }

    private static void assertRefused(String message, @Nullable WorkflowOperationInput... workflowOperationInputs) {
        assertThatThrownBy(() -> WorkflowOperationInputs.toOperations(Arrays.asList(workflowOperationInputs)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(message);
    }
}
