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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
record HidingWorkspaceGuardrails(String hiddenText) implements WorkspaceGuardrails {

    static final String LABEL = "[HIDDEN]";

    @Override
    public Optional<String> checkToolInput(String toolInput) {
        return toolInput.contains(LABEL) ? Optional.of("not run") : Optional.empty();
    }

    @Override
    public List<Message> checkUserMessages(List<Message> messages) {
        return messages;
    }

    @Override
    public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
        return new HidingChatModel(chatModel, hiddenText);
    }

    @Override
    public String hideSecrets(String toolName, String text) {
        return labelSecrets(text);
    }

    @Override
    public boolean isMemoryRedacted() {
        return true;
    }

    @Override
    public String labelSecrets(String text) {
        return text.replace(hiddenText, LABEL);
    }

    @Override
    public List<Message> redactForMemory(List<Message> messages) {
        return messages;
    }

    private record HidingChatModel(ChatModel delegate, String hiddenText) implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            return restore(delegate.call(hide(prompt)));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return delegate.stream(hide(prompt))
                .map(this::restore);
        }

        @Override
        public ChatOptions getOptions() {
            return delegate.getOptions();
        }

        private Prompt hide(Prompt prompt) {
            String contents = prompt.getContents();

            return new Prompt(contents.replace(hiddenText, LABEL));
        }

        private ChatResponse restore(ChatResponse chatResponse) {
            Generation generation = Objects.requireNonNull(chatResponse.getResult());

            AssistantMessage assistantMessage = generation.getOutput();

            String text = String.valueOf(assistantMessage.getText());

            return new ChatResponse(List.of(new Generation(new AssistantMessage(text.replace(LABEL, hiddenText)))));
        }
    }
}
