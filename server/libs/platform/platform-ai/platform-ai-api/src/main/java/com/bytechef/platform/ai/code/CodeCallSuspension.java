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
 * Code that called an action cannot be continued later, so a pause in that action would be lost silently.
 *
 * @author Ivica Cardic
 */
public final class CodeCallSuspension {

    private static final String MESSAGE =
        "A component that is called from code cannot pause the run, so it cannot wait for an approval, an answer, a " +
            "sub-workflow or a point in time. Use a workflow step for it instead.";

    private CodeCallSuspension() {
    }

    public static ActionContext rejectSuspend(ActionContext actionContext) {
        if (actionContext instanceof ActionContextAware actionContextAware) {
            return actionContextAware.createMemberContext(() -> {
                throw new ToolSuspensionException(MESSAGE, new IllegalStateException(MESSAGE));
            });
        }

        return actionContext;
    }

    public static void checkNotSuspended(ActionContext actionContext) {
        if (actionContext instanceof ActionContextAware actionContextAware && actionContextAware.getSuspend() != null) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
