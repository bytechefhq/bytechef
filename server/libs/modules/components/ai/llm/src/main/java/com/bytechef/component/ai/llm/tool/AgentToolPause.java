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
 * Tells a tool that runs agents of its own what it may do when one of them has to wait for an answer. Such a tool can
 * pause the run only when the agent that calls it can be resumed, which is not so for a subagent, an AI Hub chat or an
 * MCP client. It is bound to the thread that calls the tool, and without it the tool must not pause.
 *
 * @author Ivica Cardic
 */
public final class AgentToolPause {

    private static final ThreadLocal<@Nullable AgentToolPause> CURRENT = new ThreadLocal<>();

    private static final AgentToolPause SUSPENDABLE = new AgentToolPause(null);

    private final @Nullable Resume resume;

    private AgentToolPause(@Nullable Resume resume) {
        this.resume = resume;
    }

    /**
     * Returns what the calling agent allows, or {@code null} when the tool must not pause. The tools that the agents of
     * the tool call do not see it.
     */
    public static @Nullable AgentToolPause take() {
        AgentToolPause agentToolPause = CURRENT.get();

        CURRENT.remove();

        return agentToolPause;
    }

    /**
     * Calls a tool that has paused the run again, with the answer it waited for.
     */
    public static <T> T callResumed(Parameters continueParameters, Parameters data, Supplier<T> toolCall) {
        return callWith(new AgentToolPause(new Resume(continueParameters, data)), toolCall);
    }

    /**
     * Whether the tool call that is about to run goes on after a pause.
     */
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

    /**
     * Returns {@code null} when the tool is called for the first time.
     */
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

    /**
     * @param continueParameters what the tool stored when it paused the run
     * @param data               the answer
     */
    public record Resume(Parameters continueParameters, Parameters data) {
    }
}
