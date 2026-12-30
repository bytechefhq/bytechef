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

import com.bytechef.platform.ai.usage.RunEndingFailure;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * @author Ivica Cardic
 */
final class SecretRestoringToolCallback implements ToolCallback {

    static final String LABELLED_TOOL_INPUT_KEY = SecretRestoringToolCallback.class.getName() + ".labelledToolInput";

    private final ToolCallback delegate;

    SecretRestoringToolCallback(ToolCallback delegate) {
        this.delegate = delegate;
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
        return call(toolInput, delegate::call);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        return call(
            toolInput,
            restoredToolInput -> delegate.call(
                restoredToolInput, withLabelledToolInput(toolContext, toolInput, restoredToolInput)));
    }

    static String restoreSecrets(
        List<WorkspaceGuardrails> workspaceGuardrails, ToolDefinition toolDefinition, String toolInput) {

        String restoredToolInput = toolInput;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            restoredToolInput = curWorkspaceGuardrails.restoreSecrets(toolDefinition.name(), restoredToolInput);
        }

        return restoredToolInput;
    }

    private String call(String toolInput, UnaryOperator<String> toolCall) {
        List<WorkspaceGuardrails> workspaceGuardrails = RunGuardrails.fetchCurrentWorkspaceGuardrails();

        String result;

        try {
            result = toolCall.apply(restoreSecrets(workspaceGuardrails, getToolDefinition(), toolInput));
        } catch (RuntimeException exception) {
            throw hideSecrets(workspaceGuardrails, exception);
        }

        return result == null ? null : hideSecrets(workspaceGuardrails, result);
    }

    private String hideSecrets(List<WorkspaceGuardrails> workspaceGuardrails, String text) {
        ToolDefinition toolDefinition = getToolDefinition();
        String hiddenText = text;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            hiddenText = curWorkspaceGuardrails.hideSecrets(toolDefinition.name(), hiddenText);
        }

        return hiddenText;
    }

    private RuntimeException hideSecrets(
        List<WorkspaceGuardrails> workspaceGuardrails, RuntimeException exception) {

        Set<Throwable> throwables = getThrowables(exception);

        boolean runEnded = throwables.stream()
            .anyMatch(RunEndingFailure.class::isInstance);
        boolean secretRepeated = throwables.stream()
            .map(String::valueOf)
            .anyMatch(text -> !text.equals(hideSecrets(workspaceGuardrails, text)));

        if (runEnded || !secretRepeated) {
            return exception;
        }

        RuntimeException hiddenException = new IllegalStateException(
            hideSecrets(workspaceGuardrails, String.valueOf(exception.getMessage())));

        hiddenException.setStackTrace(exception.getStackTrace());

        return exception instanceof ToolExecutionException
            ? new ToolExecutionException(getToolDefinition(), hiddenException) : hiddenException;
    }

    private static @Nullable ToolContext withLabelledToolInput(
        @Nullable ToolContext toolContext, String toolInput, String restoredToolInput) {

        if (toolContext == null || restoredToolInput.equals(toolInput)) {
            return toolContext;
        }

        Map<String, Object> context = new HashMap<>(toolContext.getContext());

        context.put(LABELLED_TOOL_INPUT_KEY, toolInput);

        return new ToolContext(context);
    }

    private static void addThrowables(Set<Throwable> throwables, @Nullable Throwable throwable) {
        if (throwable == null || !throwables.add(throwable)) {
            return;
        }

        addThrowables(throwables, throwable.getCause());

        for (Throwable suppressedThrowable : throwable.getSuppressed()) {
            addThrowables(throwables, suppressedThrowable);
        }
    }

    private static Set<Throwable> getThrowables(Throwable throwable) {
        Set<Throwable> throwables = Collections.newSetFromMap(new IdentityHashMap<>());

        addThrowables(throwables, throwable);

        return throwables;
    }
}
