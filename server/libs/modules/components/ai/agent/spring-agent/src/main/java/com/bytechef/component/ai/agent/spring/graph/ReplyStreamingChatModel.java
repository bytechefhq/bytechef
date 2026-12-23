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

import com.bytechef.component.ai.agent.action.AiAgentStreamChatAction;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.MessageAggregator;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * Streams the answer of a model although the agent waits for the whole of it.
 *
 * @author Ivica Cardic
 */
public final class ReplyStreamingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final ReplyStream replyStream;

    @SuppressFBWarnings("EI2")
    public ReplyStreamingChatModel(ChatModel delegate, ReplyStream replyStream) {
        this.delegate = delegate;
        this.replyStream = replyStream;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        AtomicReference<@Nullable ChatResponse> chatResponseReference = new AtomicReference<>();
        MessageAggregator messageAggregator = new MessageAggregator();

        Flux<ChatResponse> chatResponseFlux = AiAgentStreamChatAction.withExecutionContext(
            messageAggregator.aggregate(
                delegate.stream(prompt)
                    .doOnNext(replyStream::send),
                chatResponseReference::set));

        chatResponseFlux.blockLast();

        return Objects.requireNonNull(chatResponseReference.get(), "The model returned no answer");
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return delegate.stream(prompt);
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }
}
