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

package com.bytechef.automation.configuration.tool.model;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowOperationInput(
    @ToolParam(
        description = "SET_PARAMETERS, DELETE_PARAMETERS, REMOVE_NODE, PUT_TASK or PUT_CLUSTER_ELEMENT") WorkflowOperationType op,
    @ToolParam(
        required = false,
        description = "The name of the trigger, task or cluster element to change, of the task or cluster element to remove, or, for PUT_CLUSTER_ELEMENT, of the node that holds the element. Not for PUT_TASK") @Nullable String node,
    @ToolParam(
        required = false,
        description = "SET_PARAMETERS: the new values by parameter path. Quote a key that contains a dot: headers['X.Y']") @Nullable Map<String, Object> values,
    @ToolParam(
        required = false,
        description = "DELETE_PARAMETERS: the parameter paths to delete") @Nullable List<String> paths,
    @ToolParam(
        required = false,
        description = "PUT_TASK: the task with type and parameters. With the name of an existing task it replaces that task; otherwise it is added") @Nullable LinkedHashMap<String, Object> task,
    @ToolParam(
        required = false,
        description = "PUT_TASK: where a new task goes: after, before, or parent with slot. Omit it to add at the end") @Nullable WorkflowTaskPositionInput position,
    @ToolParam(
        required = false,
        description = "PUT_CLUSTER_ELEMENT: the slot of node, such as model, tools or chatMemory") @Nullable String clusterElementType,
    @ToolParam(
        required = false,
        description = "PUT_CLUSTER_ELEMENT: the cluster element with type and parameters. With the name of an existing element of that slot it replaces it; otherwise it is added") @Nullable SequencedMap<String, Object> element) {
}
