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

package com.bytechef.component.ai.agent.tool;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * The conversation an agent goes on with after a pause.
 *
 * @param deferredToolCallReplay issues the calls again that the pause kept from running, {@code null} when they must
 *                               not run
 * @author Ivica Cardic
 */
public record ResumedTurn(List<Message> conversation, @Nullable DeferredToolCallReplay deferredToolCallReplay) {

    public ResumedTurn {
        conversation = List.copyOf(conversation);
    }

    public static ResumedTurn withDeferredToolCalls(List<Message> conversation) {
        DeferredToolCallReplay deferredToolCallReplay = DeferredToolCallReplay.of(conversation);

        return new ResumedTurn(deferredToolCallReplay.conversation(), deferredToolCallReplay);
    }

    /**
     * The model's tool calls and their results since the agent was asked.
     */
    public List<Message> getToolRounds() {
        int index = conversation.size();

        while (index > 0 && !(conversation.get(index - 1) instanceof UserMessage)) {
            index--;
        }

        return conversation.subList(index, conversation.size());
    }
}
