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

package com.bytechef.platform.ai.guardrails;

import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
final class GuardrailsFailurePropagatingToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final AtomicReference<@Nullable GuardrailsException> failureReference;

    GuardrailsFailurePropagatingToolCallback(
        ToolCallback delegate, AtomicReference<@Nullable GuardrailsException> failureReference) {

        this.delegate = delegate;
        this.failureReference = failureReference;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(() -> delegate.call(toolInput));
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return call(() -> delegate.call(toolInput, toolContext));
    }

    private String call(Supplier<String> toolCall) {
        String result;

        try {
            result = toolCall.get();
        } catch (RuntimeException exception) {
            GuardrailsException guardrailsException = GuardrailsException.findCause(exception);

            if (guardrailsException == null) {
                throw exception;
            }

            failureReference.set(guardrailsException);

            throw guardrailsException;
        }

        GuardrailsException failure = failureReference.get();

        if (failure != null) {
            throw failure;
        }

        return result;
    }
}
