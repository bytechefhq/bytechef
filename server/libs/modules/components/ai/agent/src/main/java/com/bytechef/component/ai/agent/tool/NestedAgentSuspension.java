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

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ParametersFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The continue parameters of a run that was paused by an agent inside a tool of another agent. The run waits for one
 * answer, so what the platform reads, such as the approval form, stays where it is. What the paused agent needs to go
 * on moves one level down, because the agent that called the tool stores the same things for itself.
 *
 * @author Ivica Cardic
 */
public final class NestedAgentSuspension {

    private static final String CONTINUE_PARAMETER_KEY = "__BYTECHEF_NESTED_AGENT_SUSPENSION__";

    private static final List<String> AGENT_CONTINUE_PARAMETER_KEYS = List.of(
        CONTINUE_PARAMETER_KEY, ToolSuspendConstants.GATED_TOOL_INPUT, ToolSuspendConstants.GATED_TOOL_NAME,
        ToolSuspension.SUSPENDED_TOOL_RESULT, ToolSuspension.SUSPENDED_TOOL_RESULTS);

    private NestedAgentSuspension() {
    }

    /**
     * Turns the continue parameters of an agent inside a tool into those of the agent that called the tool.
     */
    public static Map<String, Object> nest(Map<String, Object> continueParameters) {
        Map<String, Object> outerContinueParameters = new HashMap<>(continueParameters);

        AGENT_CONTINUE_PARAMETER_KEYS.forEach(outerContinueParameters::remove);

        AgentToolSuspensionStorage.remove(outerContinueParameters);

        outerContinueParameters.put(CONTINUE_PARAMETER_KEY, new HashMap<>(continueParameters));

        return outerContinueParameters;
    }

    /**
     * Returns the continue parameters of the agent inside the tool, or {@code null} when the agent itself was paused.
     */
    public static @Nullable Parameters fetch(Map<String, ?> continueParameters) {
        return continueParameters.get(CONTINUE_PARAMETER_KEY) instanceof Map<?, ?> nestedContinueParameters
            ? toParameters(nestedContinueParameters) : null;
    }

    public static boolean isNested(Map<String, ?> continueParameters) {
        return continueParameters.containsKey(CONTINUE_PARAMETER_KEY);
    }

    private static Parameters toParameters(Map<?, ?> map) {
        Map<String, Object> parameterMap = new HashMap<>();

        map.forEach((key, value) -> parameterMap.put(String.valueOf(key), value));

        return ParametersFactory.create(parameterMap);
    }
}
