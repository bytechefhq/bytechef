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

import org.jspecify.annotations.Nullable;

/**
 * @param call what is known about the element, {@code null} when its only call was discarded
 * @author Ivica Cardic
 */
public record ClusterElementCallEvent(long jobId, long taskExecutionId, Type type, @Nullable ClusterElementCall call,
    ClusterElementCallRecord record) {

    public enum Type {
        STARTED, COMPLETED, FAILED, BLOCKED, REDACTED, WITHHELD, DENIED, DISCARDED
    }
}
