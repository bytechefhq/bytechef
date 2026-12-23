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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import reactor.core.publisher.Flux;

/**
 * Adds images to what an agent is asked, in each call of its model. The conversation of the agents does not hold them,
 * so they are not stored with it when the run pauses or saves a checkpoint.
 *
 * @author Ivica Cardic
 */
public final class MediaAttachingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final List<Media> media;

    @SuppressFBWarnings("EI2")
    public MediaAttachingChatModel(ChatModel delegate, List<Media> media) {
        this.delegate = delegate;
        this.media = List.copyOf(media);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return delegate.call(attachMedia(prompt));
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return delegate.stream(attachMedia(prompt));
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    private Prompt attachMedia(Prompt prompt) {
        List<Message> messages = new ArrayList<>(prompt.getInstructions());

        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage userMessage) {
                List<Media> messageMedia = new ArrayList<>(userMessage.getMedia());

                messageMedia.addAll(media);

                messages.set(
                    i,
                    userMessage.mutate()
                        .media(messageMedia)
                        .build());

                break;
            }
        }

        return new Prompt(messages, prompt.getOptions());
    }
}
