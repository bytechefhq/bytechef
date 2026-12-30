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

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

/**
 * @author Ivica Cardic
 */
final class ScriptedToolCallChatModel implements ChatModel {

    private final List<Prompt> prompts = new ArrayList<>();
    private final List<List<AssistantMessage.ToolCall>> toolCallRounds;

    ScriptedToolCallChatModel(List<List<AssistantMessage.ToolCall>> toolCallRounds) {
        this.toolCallRounds = toolCallRounds;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);

        AssistantMessage assistantMessage = prompts.size() > toolCallRounds.size()
            ? new AssistantMessage("done")
            : AssistantMessage.builder()
                .content("")
                .toolCalls(toolCallRounds.get(prompts.size() - 1))
                .build();

        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    @Override
    public ChatOptions getOptions() {
        return ToolCallingChatOptions.builder()
            .build();
    }

    List<Prompt> getPrompts() {
        return prompts;
    }
}
