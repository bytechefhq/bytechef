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

import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
final class CallerRequiredToolCallback implements ToolCallback {

    static final String CALLER_REQUIRED_MESSAGE =
        "This tool was not run. It works only for a signed-in person in the chat of an app.";

    private final BooleanSupplier callerKnownSupplier;
    private final ToolCallback delegate;

    CallerRequiredToolCallback(ToolCallback delegate, BooleanSupplier callerKnownSupplier) {
        this.callerKnownSupplier = callerKnownSupplier;
        this.delegate = delegate;
    }

    @Override
    public String call(String toolInput) {
        return callerKnownSupplier.getAsBoolean() ? delegate.call(toolInput) : CALLER_REQUIRED_MESSAGE;
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return callerKnownSupplier.getAsBoolean() ? delegate.call(toolInput, toolContext) : CALLER_REQUIRED_MESSAGE;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }
}
