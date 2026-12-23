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

import com.bytechef.component.ai.llm.util.InterruptUtils;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
final class StopAwareToolCallback implements ToolCallback {

    private final @Nullable AgentStopSignal agentStopSignal;
    private final ToolCallback delegate;
    private final boolean suspendable;

    /**
     * @param suspendable whether the agent that calls the tool can be resumed after a pause
     */
    StopAwareToolCallback(ToolCallback delegate, boolean suspendable) {
        this.agentStopSignal = AgentStopSignal.fetchCurrent();
        this.delegate = delegate;
        this.suspendable = suspendable;
    }

    @Override
    public String call(String toolInput) {
        return callUnlessStopped(() -> delegate.call(toolInput));
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return callUnlessStopped(() -> delegate.call(toolInput, toolContext));
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    private String callUnlessStopped(Supplier<String> toolCall) {
        AgentStopSignal.throwIfStopped(agentStopSignal);

        String result;

        try {
            result = AgentStopSignal.callWith(
                agentStopSignal, () -> AgentToolPause.call(suspendable, toolCall));
        } catch (RuntimeException exception) {
            InterruptUtils.restoreInterrupt(exception);

            AgentStopSignal.throwIfStopped(
                agentStopSignal, "The agent was stopped while the tool was running.", exception);

            throw exception;
        }

        AgentStopSignal.throwIfStopped(
            agentStopSignal, "The tool finished, but its result is not used, because the agent was stopped.", null);

        return result;
    }
}
