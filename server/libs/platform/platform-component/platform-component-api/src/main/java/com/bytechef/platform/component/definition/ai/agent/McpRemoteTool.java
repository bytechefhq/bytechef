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

package com.bytechef.platform.component.definition.ai.agent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record McpRemoteTool(
    String name, @Nullable String title, @Nullable String description, Map<String, Object> inputSchema,
    @Nullable Map<String, Object> outputSchema, @Nullable Map<String, Object> annotations) {

    public McpRemoteTool {
        Objects.requireNonNull(name, "name is required");

        inputSchema = Map.copyOf(withoutNullValues(inputSchema));

        if (outputSchema != null) {
            outputSchema = Map.copyOf(withoutNullValues(outputSchema));
        }

        if (annotations != null) {
            annotations = Map.copyOf(withoutNullValues(annotations));
        }
    }

    public McpRemoteTool(String name, @Nullable String description, Map<String, Object> inputSchema) {
        this(name, null, description, inputSchema, null, null);
    }

    @Override
    public @Nullable Map<String, Object> outputSchema() {
        return outputSchema == null ? null : Map.copyOf(outputSchema);
    }

    @Override
    public @Nullable Map<String, Object> annotations() {
        return annotations == null ? null : Map.copyOf(annotations);
    }

    private static Map<String, Object> withoutNullValues(@Nullable Map<String, Object> map) {
        Map<String, Object> nonNullMap = new HashMap<>();

        if (map != null) {
            map.forEach((key, value) -> {
                if (value != null) {
                    nonNullMap.put(key, value);
                }
            });
        }

        return nonNullMap;
    }
}
