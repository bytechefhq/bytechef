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
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public final class RunGuardrails {

    private RunGuardrails() {
    }

    public static List<Message> checkUserMessages(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, List<Message> messages) {

        List<Message> checkedMessages = messages;

        for (WorkspaceGuardrails curWorkspaceGuardrails : resolveCurrent(workspaceGuardrailsProviders)) {
            checkedMessages = curWorkspaceGuardrails.checkUserMessages(checkedMessages);
        }

        return checkedMessages;
    }

    public static String checkUserText(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, String text) {
        List<Message> messages = checkUserMessages(workspaceGuardrailsProviders, List.of(new UserMessage(text)));

        return String.valueOf(messages.getFirst()
            .getText());
    }

    public static Prompt guardToolCallbacks(Prompt prompt) {
        AiUsageContext aiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (aiUsageContext == null) {
            return prompt;
        }

        return guardTools(aiUsageContext.guardrailsRun(), prompt);
    }

    public static List<Message> maskUserMessages(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, List<Message> messages) {

        List<Message> maskedMessages = messages;

        for (WorkspaceGuardrails curWorkspaceGuardrails : resolveCurrent(workspaceGuardrailsProviders)) {
            maskedMessages = curWorkspaceGuardrails.maskUserMessages(maskedMessages);
        }

        return maskedMessages;
    }

    public static String maskUserText(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, String text) {
        List<Message> messages = maskUserMessages(workspaceGuardrailsProviders, List.of(new UserMessage(text)));

        return String.valueOf(messages.getFirst()
            .getText());
    }

    public static String redactQuery(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, String query) {
        if (workspaceGuardrailsProviders.isEmpty()) {
            return query;
        }

        AiUsageContext aiUsageContext = AiUsageContextHolder.fetchCurrent();

        GuardrailsTarget guardrailsTarget = GuardrailsTarget.of(aiUsageContext);

        List<WorkspaceGuardrails> queryWorkspaceGuardrails = guardrailsTarget.isUnresolved()
            ? resolve(workspaceGuardrailsProviders, GuardrailsTarget.ofInstallation())
            : resolve(workspaceGuardrailsProviders, aiUsageContext);

        List<Message> messages = List.of(new UserMessage(query));

        for (WorkspaceGuardrails curWorkspaceGuardrails : queryWorkspaceGuardrails) {
            messages = curWorkspaceGuardrails.redactForMemory(messages);
        }

        return String.valueOf(messages.getFirst()
            .getText());
    }

    static List<WorkspaceGuardrails> resolve(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, @Nullable AiUsageContext aiUsageContext) {

        if (aiUsageContext == null) {
            return resolve(workspaceGuardrailsProviders, GuardrailsTarget.of(null));
        }

        return resolve(workspaceGuardrailsProviders, aiUsageContext, aiUsageContext.guardrailsRun());
    }

    private static Prompt guardTools(GuardrailsRun guardrailsRun, Prompt prompt) {
        List<?> guardrails = guardrailsRun.fetchGuardrails();

        if (guardrails == null ||
            !(prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions)) {

            return prompt;
        }

        List<ToolCallback> toolCallbacks = toolCallingChatOptions.getToolCallbacks();

        if (toolCallbacks == null || toolCallbacks.isEmpty()) {
            return prompt;
        }

        List<WorkspaceGuardrails> workspaceGuardrails = toWorkspaceGuardrails(guardrails);
        List<ToolCallback> guardedToolCallbacks = new ArrayList<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            guardedToolCallbacks.add(
                new GuardrailsFailurePropagatingToolCallback(
                    new ToolInputCheckingToolCallback(toolCallback, workspaceGuardrails), guardrailsRun::recordFailure,
                    guardrailsRun::throwIfFailed));
        }

        ToolCallingChatOptions.Builder<?> builder = (ToolCallingChatOptions.Builder<?>) toolCallingChatOptions.mutate();

        builder.toolCallbacks(guardedToolCallbacks);

        return prompt.mutate()
            .chatOptions(builder.build())
            .build();
    }

    private static boolean isSamePolicy(
        List<WorkspaceGuardrails> workspaceGuardrails, List<WorkspaceGuardrails> otherWorkspaceGuardrails) {

        if (workspaceGuardrails.size() != otherWorkspaceGuardrails.size()) {
            return false;
        }

        for (int index = 0; index < workspaceGuardrails.size(); index++) {
            WorkspaceGuardrails curWorkspaceGuardrails = workspaceGuardrails.get(index);

            if (!curWorkspaceGuardrails.isSamePolicy(otherWorkspaceGuardrails.get(index))) {
                return false;
            }
        }

        return true;
    }

    private static List<WorkspaceGuardrails> resolve(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, GuardrailsTarget guardrailsTarget) {

        List<WorkspaceGuardrails> resolvedWorkspaceGuardrails = new ArrayList<>();

        try {
            for (WorkspaceGuardrailsProvider workspaceGuardrailsProvider : workspaceGuardrailsProviders) {
                workspaceGuardrailsProvider.getWorkspaceGuardrails(guardrailsTarget)
                    .ifPresent(resolvedWorkspaceGuardrails::add);
            }
        } catch (GuardrailsException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new GuardrailsException("The workspace guardrails could not be read", exception);
        }

        return List.copyOf(resolvedWorkspaceGuardrails);
    }

    private static List<WorkspaceGuardrails> resolveCurrent(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        return workspaceGuardrailsProviders.isEmpty()
            ? List.of() : resolve(workspaceGuardrailsProviders, AiUsageContextHolder.fetchCurrent());
    }

    private static List<WorkspaceGuardrails> resolve(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, AiUsageContext aiUsageContext,
        GuardrailsRun guardrailsRun) {

        return toWorkspaceGuardrails(
            guardrailsRun.resolveGuardrails(
                () -> resolveOnce(workspaceGuardrailsProviders, aiUsageContext, guardrailsRun)));
    }

    private static List<WorkspaceGuardrails> resolveOnce(
        List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders, AiUsageContext aiUsageContext,
        GuardrailsRun guardrailsRun) {

        List<WorkspaceGuardrails> workspaceGuardrails = resolve(
            workspaceGuardrailsProviders, GuardrailsTarget.of(aiUsageContext, guardrailsRun));
        GuardrailsRun parentGuardrailsRun = guardrailsRun.getParent();

        if (parentGuardrailsRun == null) {
            return workspaceGuardrails;
        }

        List<WorkspaceGuardrails> parentWorkspaceGuardrails = resolve(
            workspaceGuardrailsProviders, aiUsageContext, parentGuardrailsRun);

        return isSamePolicy(workspaceGuardrails, parentWorkspaceGuardrails)
            ? parentWorkspaceGuardrails : workspaceGuardrails;
    }

    @SuppressWarnings("unchecked")
    private static List<WorkspaceGuardrails> toWorkspaceGuardrails(List<?> guardrails) {
        return (List<WorkspaceGuardrails>) guardrails;
    }
}
