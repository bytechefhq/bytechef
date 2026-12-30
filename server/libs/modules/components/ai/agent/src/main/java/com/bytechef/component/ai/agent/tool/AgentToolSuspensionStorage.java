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

package com.bytechef.component.ai.agent.tool;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AgentToolSuspensionStorage {

    public static final String DATA_STORAGE_KEY_CONTINUE_PARAMETER_KEY = "__BYTECHEF_AGENT_TOOL_SUSPENSION_KEY__";

    private static final String DATA_STORAGE_KEY_PREFIX = "__AGENT_TOOL_SUSPENSION_";

    private static final PausedAgentStorage<AgentToolSuspension> PAUSED_AGENT_STORAGE = new PausedAgentStorage<>(
        AgentToolSuspension.class, AgentToolSuspension.CONTINUE_PARAMETER_KEY, DATA_STORAGE_KEY_CONTINUE_PARAMETER_KEY,
        DATA_STORAGE_KEY_PREFIX);

    private AgentToolSuspensionStorage() {
    }

    public static void put(
        Map<String, Object> continueParameters, AgentToolSuspension agentToolSuspension,
        ActionContextAware actionContextAware) {

        PAUSED_AGENT_STORAGE.put(continueParameters, agentToolSuspension, actionContextAware);
    }

    public static @Nullable AgentToolSuspension fetch(Parameters continueParameters, ActionContext context) {
        return PAUSED_AGENT_STORAGE.fetch(continueParameters, context);
    }

    static void remove(Map<String, Object> continueParameters) {
        PAUSED_AGENT_STORAGE.remove(continueParameters);
    }

    public static boolean isStored(Map<String, ?> continueParameters) {
        return PAUSED_AGENT_STORAGE.isStored(continueParameters);
    }
}
