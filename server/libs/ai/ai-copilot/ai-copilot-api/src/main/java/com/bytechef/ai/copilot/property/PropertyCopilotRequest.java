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

package com.bytechef.ai.copilot.property;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record PropertyCopilotRequest(
    String prompt,
    PropertyCopilotMode mode,
    String workflowId,
    String workflowNodeName,
    String propertyPath,
    @Nullable String propertyType,
    boolean dynamic,
    long environmentId,
    @Nullable String currentValue) {

    public PropertyCopilotRequest(
        String prompt, PropertyCopilotMode mode, String workflowId, String workflowNodeName, String propertyPath,
        @Nullable String propertyType, boolean dynamic, long environmentId) {

        this(
            prompt, mode, workflowId, workflowNodeName, propertyPath, propertyType, dynamic, environmentId, null);
    }

    public PropertyCopilotRequest {
        Objects.requireNonNull(prompt, "prompt");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(workflowId, "workflowId");
        Objects.requireNonNull(workflowNodeName, "workflowNodeName");
        Objects.requireNonNull(propertyPath, "propertyPath");
    }

    public PropertyCopilotRequest withEnvironmentId(long environmentId) {
        return new PropertyCopilotRequest(
            prompt, mode, workflowId, workflowNodeName, propertyPath, propertyType, dynamic, environmentId,
            currentValue);
    }

    public boolean hasCurrentValue() {
        return currentValue != null && !currentValue.isBlank();
    }
}
