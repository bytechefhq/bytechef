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

package com.bytechef.ai.copilot.util;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface Source {

    String name();

    default String agentName() {
        return name();
    }

    default WorkflowOwner workflowOwner() {
        return WorkflowOwner.DEFAULT;
    }

    default boolean isBuildOnly() {
        return false;
    }

    default boolean isEmbedded() {
        return false;
    }

    default String id() {
        return idOf(name());
    }

    default String agentId(Mode mode) {
        return agentId(agentName(), resolveMode(mode));
    }

    default Mode resolveMode(@Nullable Mode requestedMode) {
        if (isBuildOnly()) {
            return Mode.BUILD;
        }

        if (requestedMode == null) {
            throw new IllegalArgumentException("Source " + name() + " requires a mode");
        }

        return requestedMode;
    }

    static String agentId(String agentName, Mode mode) {
        String agentId = agentName + "_" + mode.name();

        return agentId.toLowerCase(Locale.ROOT);
    }

    static String idOf(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    record WorkflowOwner(String name, boolean workflowRequired) {

        public static final WorkflowOwner DEFAULT = new WorkflowOwner("DEFAULT", false);
    }
}
