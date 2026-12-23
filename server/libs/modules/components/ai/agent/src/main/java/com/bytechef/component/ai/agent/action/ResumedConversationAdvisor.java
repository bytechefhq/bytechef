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

import java.util.List;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Lets an agent of a container go on with the conversation it was paused in, instead of asking it again.
 *
 * @author Ivica Cardic
 */
final class ResumedConversationAdvisor implements CallAdvisor {

    private final List<Message> conversation;

    ResumedConversationAdvisor(List<Message> conversation) {
        this.conversation = List.copyOf(conversation);
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        Prompt prompt = chatClientRequest.prompt();

        return callAdvisorChain.nextCall(
            chatClientRequest.mutate()
                .prompt(new Prompt(conversation, prompt.getOptions()))
                .build());
    }

    @Override
    public String getName() {
        return "resumedConversation";
    }

    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }
}
