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
import java.util.Optional;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
public interface WorkspaceGuardrails {

    default Optional<String> checkServerToolInput(String toolName, String toolInput) {
        return checkToolInput(toolInput);
    }

    Optional<String> checkToolInput(String toolInput);

    List<Message> checkUserMessages(List<Message> messages);

    ChatModel guard(ChatModel chatModel, boolean jsonResponse);

    default String hideSecrets(String toolName, String text) {
        return text;
    }

    boolean isMemoryRedacted();

    default String labelSecrets(String text) {
        return text;
    }

    default List<Message> maskUserMessages(List<Message> messages) {
        return checkUserMessages(messages);
    }

    List<Message> redactForMemory(List<Message> messages);

    default String restoreSecrets(String toolName, String toolInput) {
        return toolInput;
    }
}
