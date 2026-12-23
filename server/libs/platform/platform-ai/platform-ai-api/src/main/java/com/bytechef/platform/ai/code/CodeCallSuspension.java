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
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.definition.ActionContextAware;

/**
 * A component action that is called from code cannot pause the run, because the code that called it cannot be continued
 * later. Without this check such a pause gets lost: people are asked, and nothing waits for their answer.
 *
 * @author Ivica Cardic
 */
public final class CodeCallSuspension {

    private static final String MESSAGE =
        "A component that is called from code cannot pause the run, so it cannot wait for an approval, an answer, a " +
            "sub-workflow or a point in time. Use a workflow step for it instead.";

    private CodeCallSuspension() {
    }

    /**
     * Returns the context for the call. A tool of an agent that wants to pause the run fails the call before it asks
     * anybody anything.
     */
    public static ActionContext rejectSuspend(ActionContext actionContext) {
        if (actionContext instanceof ActionContextAware actionContextAware) {
            return actionContextAware.createMemberContext(() -> {
                throw new ToolSuspensionException(MESSAGE, new IllegalStateException(MESSAGE));
            });
        }

        return actionContext;
    }

    /**
     * Fails when the called action itself has paused the run, as the actions of the Wait component do.
     */
    public static void checkNotSuspended(ActionContext actionContext) {
        if (actionContext instanceof ActionContextAware actionContextAware && actionContextAware.getSuspend() != null) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
