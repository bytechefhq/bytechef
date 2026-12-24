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

import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * @author Ivica Cardic
 */
public record WorkflowTaskPositionInput(
    @ToolParam(
        required = false, description = "The task or trigger to add it after") @Nullable String after,
    @ToolParam(required = false, description = "The task to add it before") @Nullable String before,
    @ToolParam(required = false, description = "The dispatcher to add it into, with slot") @Nullable String parent,
    @ToolParam(
        required = false,
        description = "The slot of parent, such as caseTrue, iteratee or nodes") @Nullable String slot,
    @ToolParam(required = false, description = "The index in the slot; omit it for the end") @Nullable Integer index,
    @ToolParam(required = false, description = "Slot cases: the key of the case") @Nullable String caseKey,
    @ToolParam(
        required = false, description = "Slot branches: the index of the branch") @Nullable Integer branchIndex) {
}
