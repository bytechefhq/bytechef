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
import java.util.function.Consumer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
final class FailureRecordingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final Consumer<GuardrailsException> failureConsumer;

    FailureRecordingChatModel(ChatModel delegate, Consumer<GuardrailsException> failureConsumer) {
        this.delegate = delegate;
        this.failureConsumer = failureConsumer;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        try {
            return delegate.call(prompt);
        } catch (GuardrailsException guardrailsException) {
            failureConsumer.accept(guardrailsException);

            throw guardrailsException;
        }
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return delegate.stream(prompt)
            .doOnError(GuardrailsException.class, failureConsumer);
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }
}
