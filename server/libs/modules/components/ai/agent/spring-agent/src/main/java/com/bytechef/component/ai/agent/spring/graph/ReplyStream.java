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

package com.bytechef.component.ai.agent.spring.graph;

import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * Passes on what the last agent of a run writes while it is still writing. It is closed when nobody listens.
 *
 * @author Ivica Cardic
 */
public final class ReplyStream {

    private volatile @Nullable Consumer<ChatResponse> consumer;
    private volatile boolean textSent;

    public boolean isOpen() {
        return consumer != null;
    }

    void open(Consumer<ChatResponse> consumer) {
        this.consumer = consumer;
        this.textSent = false;
    }

    boolean isTextSent() {
        return textSent;
    }

    /**
     * Tool calls and usage stay with the agent. The run reports its usage itself.
     */
    void send(ChatResponse chatResponse) {
        Consumer<ChatResponse> currentConsumer = consumer;
        Generation generation = chatResponse.getResult();

        if (currentConsumer == null || generation == null) {
            return;
        }

        AssistantMessage assistantMessage = generation.getOutput();

        String text = assistantMessage.getText();

        if (text != null && !text.isEmpty()) {
            textSent = true;
        }

        currentConsumer.accept(
            new ChatResponse(
                List.of(
                    new Generation(new AssistantMessage(text == null ? "" : text), generation.getMetadata()))));
    }
}
