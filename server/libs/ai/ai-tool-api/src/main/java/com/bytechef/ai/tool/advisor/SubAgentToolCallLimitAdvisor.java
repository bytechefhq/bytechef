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

package com.bytechef.ai.tool.advisor;

import com.bytechef.ai.agent.tool.SubAgentToolCallLimitException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;

/**
 * @author Ivica Cardic
 */
public class SubAgentToolCallLimitAdvisor implements CallAdvisor {

    private static final Logger log = LoggerFactory.getLogger(SubAgentToolCallLimitAdvisor.class);

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        ChatClientResponse chatClientResponse = callAdvisorChain.nextCall(chatClientRequest);

        ChatResponse chatResponse = chatClientResponse.chatResponse();

        if (chatResponse == null) {
            return chatClientResponse;
        }

        Generation generation = chatResponse.getResult();

        if (generation == null) {
            return chatClientResponse;
        }

        ChatGenerationMetadata chatGenerationMetadata = generation.getMetadata();

        if (!ToolCallLimitExceededException.FINISH_REASON.equals(chatGenerationMetadata.getFinishReason())) {
            return chatClientResponse;
        }

        AssistantMessage assistantMessage = generation.getOutput();

        log.warn("A sub-agent stopped at its tool call limit: {}", assistantMessage.getText());

        throw new SubAgentToolCallLimitException();
    }

    @Override
    public String getName() {
        return SubAgentToolCallLimitAdvisor.class.getSimpleName();
    }

    @Override
    public int getOrder() {
        return ToolCallingAdvisor.DEFAULT_ORDER - 1;
    }
}
