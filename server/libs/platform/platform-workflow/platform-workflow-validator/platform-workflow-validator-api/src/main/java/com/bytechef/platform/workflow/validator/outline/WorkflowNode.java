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
import tools.jackson.databind.JsonNode;

/**
 * @param name     the name of the node
 * @param kind     what the node is
 * @param taskName the name of the task that holds the cluster element, or the node's own name when it is not one
 * @param jsonNode the JSON of the node
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowNode(String name, WorkflowNodeKind kind, String taskName, JsonNode jsonNode) {
}
