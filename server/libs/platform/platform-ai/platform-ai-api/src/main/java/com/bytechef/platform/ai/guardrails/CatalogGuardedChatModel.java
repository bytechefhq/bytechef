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
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
public final class CatalogGuardedChatModel implements ChatModel {

    private final ChatModel delegate;
    private final List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders;

    private CatalogGuardedChatModel(
        ChatModel delegate, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        this.delegate = delegate;
        this.workspaceGuardrailsProviders = List.copyOf(workspaceGuardrailsProviders);
    }

    public static ChatModel of(
        ChatModel chatModel, List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {

        if (workspaceGuardrailsProviders.isEmpty() || chatModel instanceof CatalogGuardedChatModel) {
            return chatModel;
        }

        return new CatalogGuardedChatModel(chatModel, workspaceGuardrailsProviders);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatModel guardedChatModel = guard(AiUsageContextHolder.fetchCurrent());

        return guardedChatModel.call(prompt);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        AiUsageContext callAiUsageContext = AiUsageContextHolder.fetchCurrent();

        return Flux.defer(() -> {
            ChatModel guardedChatModel = guard(
                callAiUsageContext == null ? AiUsageContextHolder.fetchCurrent() : callAiUsageContext);

            return guardedChatModel.stream(prompt);
        });
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    private ChatModel guard(@Nullable AiUsageContext aiUsageContext) {
        GuardrailsRun guardrailsRun = aiUsageContext == null ? new GuardrailsRun() : aiUsageContext.guardrailsRun();

        guardrailsRun.throwIfFailed();

        List<WorkspaceGuardrails> workspaceGuardrails;

        try {
            workspaceGuardrails = RunGuardrails.resolve(workspaceGuardrailsProviders, aiUsageContext);
        } catch (GuardrailsException guardrailsException) {
            guardrailsRun.recordFailure(guardrailsException);

            throw guardrailsException;
        }

        if (workspaceGuardrails.isEmpty()) {
            return delegate;
        }

        ChatModel guardedChatModel = delegate;

        for (WorkspaceGuardrails curWorkspaceGuardrails : workspaceGuardrails) {
            guardedChatModel = curWorkspaceGuardrails.guard(guardedChatModel, false);
        }

        return new FailureRecordingChatModel(guardedChatModel, guardrailsRun::recordFailure);
    }
}
