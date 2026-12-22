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
import java.util.concurrent.CancellationException;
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

    StopAwareToolCallback(ToolCallback delegate) {
        this.agentStopSignal = AgentStopSignal.fetchCurrent();
        this.delegate = delegate;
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
        throwIfStopped("The tool was not run, because the agent was stopped.");

        String result;

        try {
            result = AgentStopSignal.callWith(agentStopSignal, toolCall);
        } catch (RuntimeException exception) {
            InterruptUtils.restoreInterrupt(exception);

            throwIfStopped("The agent was stopped while the tool was running.");

            throw exception;
        }

        throwIfStopped("The tool finished, but its result is not used, because the agent was stopped.");

        return result;
    }

    private void throwIfStopped(String message) {
        Thread thread = Thread.currentThread();

        if (thread.isInterrupted() || (agentStopSignal != null && agentStopSignal.isStopped())) {
            thread.interrupt();

            throw new CancellationException(message);
        }
    }
}
