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

import com.bytechef.automation.configuration.tool.model.WorkflowOperationInput;
import com.bytechef.automation.configuration.tool.model.WorkflowOperationType;
import com.bytechef.automation.configuration.tool.model.WorkflowTaskPositionInput;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.DeleteParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutClusterElement;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.PutTask;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.RemoveNode;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.SetParameters;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.TaskPosition;
import com.bytechef.platform.configuration.facade.WorkflowEditFacade.WorkflowOperation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class WorkflowOperationInputs {

    private static final Pattern ARRAY_INDEX_PATTERN = Pattern.compile("\\[\\d+]");
    private static final TaskPosition EMPTY_TASK_POSITION = new TaskPosition(
        null, null, null, null, null, null, null);

    private WorkflowOperationInputs() {
    }

    static List<WorkflowOperation> toOperations(List<WorkflowOperationInput> workflowOperationInputs) {
        List<WorkflowOperation> workflowOperations = new ArrayList<>();

        for (int index = 0; index < workflowOperationInputs.size(); index++) {
            workflowOperations.add(toOperation(index, workflowOperationInputs.get(index)));
        }

        return workflowOperations;
    }

    static List<String> getNodesWithArrayIndex(List<WorkflowOperationInput> workflowOperationInputs) {
        return workflowOperationInputs.stream()
            .filter(Objects::nonNull)
            .map(WorkflowOperationInputs::getNodeWithArrayIndex)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    private static @Nullable String getNodeWithArrayIndex(WorkflowOperationInput workflowOperationInput) {
        WorkflowTaskPositionInput workflowTaskPositionInput = workflowOperationInput.position();

        if (workflowTaskPositionInput != null &&
            (workflowTaskPositionInput.index() != null || workflowTaskPositionInput.branchIndex() != null)) {

            return workflowTaskPositionInput.parent();
        }

        return hasArrayIndex(workflowOperationInput) ? workflowOperationInput.node() : null;
    }

    private static boolean hasArrayIndex(WorkflowOperationInput workflowOperationInput) {
        Map<String, Object> values = workflowOperationInput.values();
        List<String> paths = workflowOperationInput.paths();

        return hasArrayIndex(values == null ? Set.of() : values.keySet()) ||
            hasArrayIndex(paths == null ? List.of() : paths);
    }

    private static boolean hasArrayIndex(Collection<String> paths) {
        return paths.stream()
            .filter(Objects::nonNull)
            .map(ARRAY_INDEX_PATTERN::matcher)
            .anyMatch(Matcher::find);
    }

    private static WorkflowOperation toOperation(int index, @Nullable WorkflowOperationInput workflowOperationInput) {
        if (workflowOperationInput == null || workflowOperationInput.op() == null) {
            throw invalidOperationException(index, "needs op");
        }

        String node = workflowOperationInput.node();
        Map<String, Object> values = workflowOperationInput.values();
        List<String> paths = workflowOperationInput.paths();

        if (workflowOperationInput.op() != WorkflowOperationType.PUT_CLUSTER_ELEMENT &&
            (blankToNull(workflowOperationInput.clusterElementType()) != null ||
                !isEmpty(workflowOperationInput.element()))) {

            throw invalidOperationException(
                index, workflowOperationInput.op() +
                    " takes no clusterElementType or element; use PUT_CLUSTER_ELEMENT");
        }

        if (workflowOperationInput.op() == WorkflowOperationType.PUT_TASK) {
            return toPutTask(index, workflowOperationInput);
        }

        if (node == null || node.isBlank()) {
            throw invalidOperationException(
                index,
                workflowOperationInput.op() == WorkflowOperationType.PUT_CLUSTER_ELEMENT
                    ? "PUT_CLUSTER_ELEMENT needs node, the task or cluster element that holds the element"
                    : "needs node");
        }

        if (!isEmpty(workflowOperationInput.task()) || toTaskPosition(workflowOperationInput.position()) != null) {
            throw invalidOperationException(
                index, workflowOperationInput.op() + " takes no task or position; use PUT_TASK");
        }

        return switch (workflowOperationInput.op()) {
            case SET_PARAMETERS -> {
                if (values == null || values.isEmpty()) {
                    throw invalidOperationException(index, "SET_PARAMETERS needs values");
                }

                if (paths != null && !paths.isEmpty()) {
                    throw invalidOperationException(
                        index,
                        "SET_PARAMETERS takes values, not paths; delete parameters with a separate DELETE_PARAMETERS " +
                            "operation");
                }

                yield new SetParameters(node, values);
            }
            case DELETE_PARAMETERS -> {
                if (paths == null || paths.isEmpty()) {
                    throw invalidOperationException(index, "DELETE_PARAMETERS needs paths");
                }

                if (values != null && !values.isEmpty()) {
                    throw invalidOperationException(
                        index,
                        "DELETE_PARAMETERS takes paths, not values; set parameters with a separate SET_PARAMETERS " +
                            "operation");
                }

                if (paths.stream()
                    .anyMatch(Objects::isNull)) {

                    throw invalidOperationException(index, "DELETE_PARAMETERS has an empty path");
                }

                yield new DeleteParameters(node, paths);
            }
            case REMOVE_NODE -> {
                if ((values != null && !values.isEmpty()) || (paths != null && !paths.isEmpty())) {
                    throw invalidOperationException(
                        index, "REMOVE_NODE takes only node; it removes the whole node");
                }

                yield new RemoveNode(node);
            }
            case PUT_TASK -> toPutTask(index, workflowOperationInput);
            case PUT_CLUSTER_ELEMENT -> toPutClusterElement(index, node, workflowOperationInput);
        };
    }

    private static PutTask toPutTask(int index, WorkflowOperationInput workflowOperationInput) {
        Map<String, Object> task = workflowOperationInput.task();
        String node = workflowOperationInput.node();
        List<String> paths = workflowOperationInput.paths();

        if (!isEmpty(workflowOperationInput.values()) || (paths != null && !paths.isEmpty())) {
            throw invalidOperationException(
                index, "PUT_TASK takes task and position, not values or paths; parameters go in task");
        }

        if (task == null || task.isEmpty()) {
            throw invalidOperationException(index, "PUT_TASK needs task");
        }

        if (node != null && !node.isBlank() && !node.equals(task.get("name"))) {
            throw invalidOperationException(
                index,
                "PUT_TASK takes no node; the name goes in task, and the place of a new task in position");
        }

        return new PutTask(task, toTaskPosition(workflowOperationInput.position()));
    }

    private static PutClusterElement toPutClusterElement(
        int index, String node, WorkflowOperationInput workflowOperationInput) {

        String clusterElementType = blankToNull(workflowOperationInput.clusterElementType());
        Map<String, Object> element = workflowOperationInput.element();
        List<String> paths = workflowOperationInput.paths();

        if (!isEmpty(workflowOperationInput.values()) || (paths != null && !paths.isEmpty())) {
            throw invalidOperationException(
                index,
                "PUT_CLUSTER_ELEMENT takes node, clusterElementType and element, not values or paths; parameters go " +
                    "in element");
        }

        if (clusterElementType == null) {
            throw invalidOperationException(
                index, "PUT_CLUSTER_ELEMENT needs clusterElementType, such as model or tools");
        }

        if (element == null || element.isEmpty()) {
            throw invalidOperationException(index, "PUT_CLUSTER_ELEMENT needs element");
        }

        return new PutClusterElement(node, clusterElementType, element);
    }

    private static @Nullable TaskPosition toTaskPosition(
        @Nullable WorkflowTaskPositionInput workflowTaskPositionInput) {

        if (workflowTaskPositionInput == null) {
            return null;
        }

        TaskPosition taskPosition = new TaskPosition(
            blankToNull(workflowTaskPositionInput.after()), blankToNull(workflowTaskPositionInput.before()),
            blankToNull(workflowTaskPositionInput.parent()), blankToNull(workflowTaskPositionInput.slot()),
            workflowTaskPositionInput.index(), blankToNull(workflowTaskPositionInput.caseKey()),
            workflowTaskPositionInput.branchIndex());

        return taskPosition.equals(EMPTY_TASK_POSITION) ? null : taskPosition;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static boolean isEmpty(@Nullable Map<String, Object> map) {
        return map == null || map.isEmpty();
    }

    private static IllegalArgumentException invalidOperationException(int index, String message) {
        return new IllegalArgumentException("operations[" + index + "]: " + message);
    }
}
