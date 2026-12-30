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

package com.bytechef.component.ai.agent.action;

import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
record RefusingWorkspaceGuardrails(String refusedText) implements WorkspaceGuardrails {

    @Override
    public Optional<String> checkToolInput(String toolInput) {
        return toolInput.contains(refusedText) ? Optional.of("refused") : Optional.empty();
    }

    @Override
    public List<Message> checkUserMessages(List<Message> messages) {
        return messages;
    }

    @Override
    public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
        return chatModel;
    }

    @Override
    public boolean isMemoryRedacted() {
        return false;
    }

    @Override
    public List<Message> redactForMemory(List<Message> messages) {
        return messages;
    }
}
