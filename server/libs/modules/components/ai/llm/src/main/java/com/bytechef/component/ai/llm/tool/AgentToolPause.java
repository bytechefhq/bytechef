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

package com.bytechef.component.ai.llm.tool;

import com.bytechef.component.definition.Parameters;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AgentToolPause {

    private static final ThreadLocal<@Nullable AgentToolPause> CURRENT = new ThreadLocal<>();

    private static final AgentToolPause SUSPENDABLE = new AgentToolPause(null);

    private final @Nullable Resume resume;

    private AgentToolPause(@Nullable Resume resume) {
        this.resume = resume;
    }

    public static @Nullable AgentToolPause take() {
        AgentToolPause agentToolPause = CURRENT.get();

        CURRENT.remove();

        return agentToolPause;
    }

    public static <T> T callResumed(Parameters continueParameters, Parameters data, Supplier<T> toolCall) {
        return callWith(new AgentToolPause(new Resume(continueParameters, data)), toolCall);
    }

    static boolean isResumed() {
        AgentToolPause agentToolPause = CURRENT.get();

        return agentToolPause != null && agentToolPause.resume != null;
    }

    static <T> T call(boolean suspendable, Supplier<T> toolCall) {
        AgentToolPause agentToolPause = CURRENT.get();

        if (!suspendable) {
            agentToolPause = null;
        } else if (agentToolPause == null) {
            agentToolPause = SUSPENDABLE;
        }

        return callWith(agentToolPause, toolCall);
    }

    public @Nullable Resume getResume() {
        return resume;
    }

    private static <T> T callWith(@Nullable AgentToolPause agentToolPause, Supplier<T> toolCall) {
        AgentToolPause previousAgentToolPause = CURRENT.get();

        set(agentToolPause);

        try {
            return toolCall.get();
        } finally {
            set(previousAgentToolPause);
        }
    }

    private static void set(@Nullable AgentToolPause agentToolPause) {
        if (agentToolPause == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(agentToolPause);
        }
    }

    public record Resume(Parameters continueParameters, Parameters data) {
    }
}
