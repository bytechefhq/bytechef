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

package com.bytechef.platform.ai.tool;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The result a tool returns after it suspended the agent's action context, which tells the agent's tool calling manager
 * to end the turn and wait for the job to resume. Each suspension gets its own random result, stored in the suspend's
 * continue parameters under {@link #SUSPENDED_TOOL_RESULT}, so a tool output that merely looks like it cannot pass for
 * a suspension. {@link #isSuspendedToolResult(String, Suspend)} also accepts the JSON-quoted form, because Spring AI's
 * {@code FunctionToolCallback} serializes a {@code String} result as JSON.
 *
 * @author Ivica Cardic
 */
public final class ToolSuspension {

    // TODO remove one release after parallel agent sub-workflows
    public static final String SUSPENDED_TOOL_RESULT = "__BYTECHEF_SUSPENDED_TOOL_RESULT__";

    public static final String SUSPENDED_TOOL_RESULTS = "__BYTECHEF_SUSPENDED_TOOL_RESULTS__";

    public static final String DEFERRED_TOOL_RESULT_SENTINEL = "__BYTECHEF_TOOL_DEFERRED__";

    private static final String SUSPENDED_TOOL_RESULT_PREFIX = "__BYTECHEF_TOOL_SUSPENDED__:";

    private ToolSuspension() {
    }

    /**
     * Records a new suspended tool result in the suspend of the given action context and returns it.
     */
    public static String suspendedToolResult(ActionContext actionContext) {
        Suspend suspend = actionContext instanceof ActionContextAware actionContextAware
            ? actionContextAware.getSuspend() : null;

        if (suspend == null) {
            throw new IllegalStateException(
                "A tool must suspend the agent's action context before it returns the suspended tool result.");
        }

        String suspendedToolResult = newSuspendedToolResult();

        Map<String, Object> continueParameters = new HashMap<>(suspend.continueParameters());

        continueParameters.put(SUSPENDED_TOOL_RESULT, suspendedToolResult);

        actionContext.suspend(new Suspend(continueParameters, suspend.expiresAt()));

        return suspendedToolResult;
    }

    /**
     * Creates a new suspended tool result marker only; it has no suspend side effect.
     */
    public static String newSuspendedToolResult() {
        return SUSPENDED_TOOL_RESULT_PREFIX + UUID.randomUUID();
    }

    /**
     * The result of a tool whose work was registered into a batch that is still open; the batch's tool results are
     * rewritten on resume.
     */
    public static String deferredToolResult() {
        return DEFERRED_TOOL_RESULT_SENTINEL;
    }

    public static boolean isDeferredToolResult(@Nullable String toolResult) {
        return DEFERRED_TOOL_RESULT_SENTINEL.equals(toolResult) ||
            ("\"" + DEFERRED_TOOL_RESULT_SENTINEL + "\"").equals(toolResult);
    }

    /**
     * Every suspended tool result marker of the suspend: the list of a batch, or the single legacy marker.
     */
    public static List<String> getSuspendedToolResults(@Nullable Suspend suspend) {
        if (suspend == null) {
            return List.of();
        }

        Map<String, ?> continueParameters = suspend.continueParameters();

        if (continueParameters.get(SUSPENDED_TOOL_RESULTS) instanceof List<?> markers) {
            List<String> suspendedToolResults = new ArrayList<>();

            for (Object marker : markers) {
                if (marker instanceof String string) {
                    suspendedToolResults.add(string);
                }
            }

            return suspendedToolResults;
        }

        String suspendedToolResult = getSuspendedToolResult(suspend);

        return suspendedToolResult == null ? List.of() : List.of(suspendedToolResult);
    }

    /**
     * Whether the suspend is an open batch of sub-workflow calls, which further sub-workflow calls of the same round
     * may join.
     */
    public static boolean isSubflowBatch(@Nullable Suspend suspend) {
        if (suspend == null) {
            return false;
        }

        Map<String, ?> continueParameters = suspend.continueParameters();

        return Boolean.TRUE.equals(continueParameters.get(MetadataConstants.SUBFLOW_RESUME)) &&
            continueParameters.get(SUSPENDED_TOOL_RESULTS) != null;
    }

    public static @Nullable String getSuspendedToolResult(@Nullable Suspend suspend) {
        if (suspend == null) {
            return null;
        }

        Map<String, ?> continueParameters = suspend.continueParameters();

        return continueParameters.get(SUSPENDED_TOOL_RESULT) instanceof String suspendedToolResult
            ? suspendedToolResult : null;
    }

    public static boolean isToolSuspensionFailure(@Nullable Throwable throwable) {
        Throwable cause = throwable;

        while (cause != null) {
            if (cause instanceof ToolSuspensionException) {
                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }

    public static boolean isSuspendedToolResult(@Nullable String toolResult, @Nullable Suspend suspend) {
        for (String suspendedToolResult : getSuspendedToolResults(suspend)) {
            if (isSuspendedToolResult(toolResult, suspendedToolResult)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isSuspendedToolResult(@Nullable String toolResult, @Nullable String suspendedToolResult) {
        if (toolResult == null || suspendedToolResult == null) {
            return false;
        }

        return suspendedToolResult.equals(toolResult) || ("\"" + suspendedToolResult + "\"").equals(toolResult);
    }
}
