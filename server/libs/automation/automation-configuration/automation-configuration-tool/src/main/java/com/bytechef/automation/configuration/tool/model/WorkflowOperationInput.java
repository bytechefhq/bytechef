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
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowOperationInput(
    @ToolParam(description = "SET_PARAMETERS, DELETE_PARAMETERS or REMOVE_NODE") WorkflowOperationType op,
    @ToolParam(
        description = "The name of the trigger, task or cluster element to change, or of the task or cluster element to remove") String node,
    @ToolParam(
        required = false,
        description = "SET_PARAMETERS: the new values by parameter path. Quote a key that contains a dot: headers['X.Y']") @Nullable Map<String, Object> values,
    @ToolParam(
        required = false,
        description = "DELETE_PARAMETERS: the parameter paths to delete") @Nullable List<String> paths) {
}
