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

package com.bytechef.component.ai.agent.chat.memory.session.compaction;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionSummarizer;
import org.springframework.ai.session.compaction.SummaryRequest;

/**
 * Summarizes with a {@link ChatClient}, so that its advisors apply. A failed model call is thrown, while
 * {@link ChatModelSummarizer} logs it on the server only, where the user of a workflow does not see it.
 *
 * @author Ivica Cardic
 */
public final class ChatClientSummarizer implements CompactionSummarizer {

    private final ChatClient chatClient;
    private final int overlapSize;

    @SuppressFBWarnings("EI2")
    public ChatClientSummarizer(ChatClient chatClient, int overlapSize) {
        this.chatClient = Objects.requireNonNull(chatClient, "chatClient");
        this.overlapSize = overlapSize;
    }

    @Override
    public List<Message> summarize(SummaryRequest summaryRequest) {
        AtomicReference<RuntimeException> failureReference = new AtomicReference<>();

        ChatModel chatModel = prompt -> {
            try {
                ChatClient.CallResponseSpec callResponseSpec = chatClient.prompt(prompt)
                    .call();

                return Objects.requireNonNull(callResponseSpec.chatResponse(), "The model returned no response");
            } catch (RuntimeException runtimeException) {
                failureReference.set(runtimeException);

                throw runtimeException;
            }
        };

        List<Message> summaryMessages = ChatModelSummarizer.builder(chatModel)
            .overlapSize(overlapSize)
            .build()
            .summarize(summaryRequest);

        RuntimeException failure = failureReference.get();

        if (failure != null) {
            throw failure;
        }

        return summaryMessages;
    }
}
