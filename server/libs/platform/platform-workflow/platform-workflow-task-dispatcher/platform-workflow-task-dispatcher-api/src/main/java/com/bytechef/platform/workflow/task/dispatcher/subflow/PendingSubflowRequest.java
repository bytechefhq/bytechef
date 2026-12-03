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

package com.bytechef.platform.workflow.task.dispatcher.subflow;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record PendingSubflowRequest(
    @Nullable String requestId, String workflowId, String inputsName, Map<String, ?> inputs) {

    public PendingSubflowRequest {
        Validate.notBlank(workflowId, "workflowId");
        Validate.notBlank(inputsName, "inputsName");

        inputs = Collections.unmodifiableMap(new HashMap<>(Objects.requireNonNull(inputs, "inputs")));
    }
}
