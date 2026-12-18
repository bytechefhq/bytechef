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

package com.bytechef.platform.ai.usage;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI_EXPOSE_REP2")
public final class AiUsageRecordingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final @Nullable AiUsageContext fallbackContext;
    private final @Nullable String provider;

    private AiUsageRecordingChatModel(
        ChatModel delegate, @Nullable String provider, @Nullable AiUsageContext fallbackContext) {

        this.delegate = delegate;
        this.fallbackContext = fallbackContext;
        this.provider = provider;
    }

    public static ChatModel of(ChatModel chatModel, String provider) {
        if (chatModel instanceof AiUsageRecordingChatModel) {
            return chatModel;
        }

        return new AiUsageRecordingChatModel(chatModel, provider, null);
    }

    public static ChatModel ofCurrentContext(ChatModel chatModel, @Nullable String provider) {
        if (chatModel instanceof AiUsageRecordingChatModel) {
            return chatModel;
        }

        return new AiUsageRecordingChatModel(chatModel, provider, AiUsageContextHolder.fetchCurrent());
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        long startNanos = System.nanoTime();

        ChatResponse chatResponse = delegate.call(prompt);

        AiUsageTokens aiUsageTokens = new AiUsageTokens();

        aiUsageTokens.add(chatResponse);

        publish(AiUsageContextHolder.fetchCurrent(), prompt, aiUsageTokens, startNanos);

        return chatResponse;
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        AiUsageContext callContext = AiUsageContextHolder.fetchCurrent();

        return Flux.defer(() -> {
            AiUsageContext context = callContext == null ? AiUsageContextHolder.fetchCurrent() : callContext;
            AiUsageTokens aiUsageTokens = new AiUsageTokens();
            long startNanos = System.nanoTime();

            return delegate.stream(prompt)
                .doOnNext(aiUsageTokens::add)
                .doFinally(signalType -> publish(context, prompt, aiUsageTokens, startNanos));
        });
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    private void publish(
        @Nullable AiUsageContext currentContext, Prompt prompt, AiUsageTokens aiUsageTokens, long startNanos) {

        if (!aiUsageTokens.isResponseReceived()) {
            return;
        }

        AiUsageEventPublisher.publish(() -> {
            AiUsageContext context = AiUsageEventPublisher.resolveContext(
                currentContext == null ? fallbackContext : currentContext);

            return AiUsageEvent.of(
                context, provider == null ? context.resolveProvider() : provider, resolveModel(prompt), aiUsageTokens,
                AiUsageEventPublisher.toDurationMs(startNanos));
        });
    }

    private @Nullable String resolveModel(Prompt prompt) {
        ChatOptions promptOptions = prompt.getOptions();

        String model = promptOptions == null ? null : promptOptions.getModel();

        if (model != null) {
            return model;
        }

        ChatOptions defaultOptions = delegate.getOptions();

        return defaultOptions == null ? null : defaultOptions.getModel();
    }
}
