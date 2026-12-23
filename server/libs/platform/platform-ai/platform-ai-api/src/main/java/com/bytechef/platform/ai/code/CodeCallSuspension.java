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

package com.bytechef.platform.ai.code;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.Collection;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A component action that is called from code cannot pause the run, because the code that called it cannot be continued
 * later. Without this check such a pause gets lost: people are asked, and nothing waits for their answer.
 *
 * @author Ivica Cardic
 */
public final class CodeCallSuspension {

    private static final String APPROVAL_TOOL_GATE = "/approvalToolGate";
    private static final Pattern APPROVAL_TOOL_PATTERN = Pattern.compile("approval/v\\d+/requestApproval");
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String TYPE = "type";
    private static final String MESSAGE =
        "A component that is called from code cannot pause the run, so it cannot wait for an approval, an answer, a " +
            "sub-workflow or a point in time. Use a workflow step for it instead.";

    private CodeCallSuspension() {
    }

    /**
     * Fails before the call when one of the elements asks for an approval, so nobody gets a request that nothing waits
     * for.
     */
    public static void checkClusterElements(@Nullable Object clusterElements) {
        if (clusterElements instanceof Collection<?> collection) {
            collection.forEach(CodeCallSuspension::checkClusterElements);
        } else if (clusterElements instanceof Map<?, ?> map) {
            if (map.get(TYPE) instanceof String type) {
                if (type.endsWith(APPROVAL_TOOL_GATE) || APPROVAL_TOOL_PATTERN.matcher(type)
                    .matches()) {

                    throw new IllegalStateException(MESSAGE);
                }

                checkClusterElements(map.get(CLUSTER_ELEMENTS));
            } else {
                map.values()
                    .forEach(CodeCallSuspension::checkClusterElements);
            }
        }
    }

    /**
     * Fails when the called action has paused the run, as the actions of the Wait component do.
     */
    public static void checkNotSuspended(ActionContext actionContext) {
        if (actionContext instanceof ActionContextAware actionContextAware && actionContextAware.getSuspend() != null) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
