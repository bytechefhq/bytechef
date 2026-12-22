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

package com.bytechef.platform.workflow.validator.outline;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * Where a node sits in a workflow definition.
 *
 * @param workflowNode      the node
 * @param containerJsonNode the array that holds the node, or the object that holds it in the field {@code key}
 * @param key               the name of the field, or {@code null} when the container is an array
 * @param ownerJsonNode     the dispatcher or the node with the cluster element, or {@code null} for the top level
 * @param slotName          the slot of the owner, such as {@code caseTrue}, {@code cases[urgent]} or {@code tools}
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowNodeLocation(
    WorkflowNode workflowNode, JsonNode containerJsonNode, @Nullable String key, @Nullable JsonNode ownerJsonNode,
    @Nullable String slotName) {
}
