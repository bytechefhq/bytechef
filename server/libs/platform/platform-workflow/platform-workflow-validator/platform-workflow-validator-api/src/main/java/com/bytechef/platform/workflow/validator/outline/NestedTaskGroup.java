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
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * @param label             the slot as the outline shows it, such as {@code caseTrue} or {@code branches[1]}
 * @param slotName          the label without the index of a branch
 * @param containerJsonNode the array that holds the tasks, or the parameters when the slot holds a single task
 * @param key               the name of the parameter that holds the single task, otherwise {@code null}
 * @param tasks             the tasks
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record NestedTaskGroup(
    String label, String slotName, JsonNode containerJsonNode, @Nullable String key, List<JsonNode> tasks) {

    public NestedTaskGroup {
        tasks = List.copyOf(tasks);
    }
}
