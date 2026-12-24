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
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.AgentRunResult;
import org.springframework.ai.agent.ExecutionContext;
import org.springframework.ai.agent.RunException;
import org.springframework.ai.agent.RunHook;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.GraphWalker;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * Lets the chat memory and the guardrails of the container wrap a whole run of agents, by running the agents where a
 * chat client expects a model. The last user message is the input of the run, and the messages before it are the
 * conversation that the agents start from. A run that an agent paused has no reply.
 *
 * @author Ivica Cardic
 */
public class AgentGraphChatModel implements ChatModel {

    private final AgentRunJournal agentRunJournal;
    private final Supplier<Graph<String, String>> graphSupplier;
    private final BooleanSupplier pausedSupplier;
    private final ReplyStream replyStream;
    private final ThreadBoundContext threadBoundContext = ThreadBoundContext.capture();

    /**
     * @param graphSupplier  creates the graph for one walk through it
     * @param pausedSupplier whether an agent has paused the task
     * @param replyStream    what the last agent writes, when the run is streamed
     */
    @SuppressFBWarnings("EI2")
    public AgentGraphChatModel(
        AgentRunJournal agentRunJournal, Supplier<Graph<String, String>> graphSupplier,
        BooleanSupplier pausedSupplier, ReplyStream replyStream) {

        this.agentRunJournal = agentRunJournal;
        this.graphSupplier = graphSupplier;
        this.pausedSupplier = pausedSupplier;
        this.replyStream = replyStream;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        int inputIndex = getInputIndex(messages);

        String input = messages.get(inputIndex)
            .getText();
        List<Message> conversationHistory = messages.subList(0, inputIndex);

        agentRunJournal.start(messages);

        Usage usage = new DefaultUsage(0, 0);

        while (true) {
            RootContextHook rootContextHook = new RootContextHook(conversationHistory);

            int finishedRunCount = agentRunJournal.getFinishedRunCount();

            AgentRunResult<String> agentRunResult;

            try {
                agentRunResult = walk(input == null ? "" : input, rootContextHook);
            } catch (MemberStoppedException memberStoppedException) {
                return createStoppedChatResponse(
                    memberStoppedException.getGuardrailResult(), add(usage, rootContextHook.getUsage()));
            }

            usage = add(usage, rootContextHook.getUsage());

            if (agentRunResult != null) {
                return createChatResponse(
                    List.of(new Generation(new AssistantMessage(agentRunResult.output()))), usage);
            }

            if (pausedSupplier.getAsBoolean()) {
                return createChatResponse(List.of(), usage);
            }

            RuntimeException failure = agentRunJournal.getFailure();

            if (failure != null) {
                throw failure;
            }

            // an agent waited for another one that did not pause the task in the end, so it can go on

            if (agentRunJournal.getFinishedRunCount() == finishedRunCount) {
                throw new IllegalStateException(
                    "The Spring Agent cannot go on: an agent waits for another one that no longer runs. Run the " +
                        "workflow again.");
            }
        }
    }

    /**
     * Streams the answer when it is known in advance which agent gives it. Otherwise it comes at once, after the last
     * agent.
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.<ChatResponse>create(sink -> {
            replyStream.open(sink::next);

            ChatResponse chatResponse = threadBoundContext.call(() -> call(prompt));

            sink.next(replyStream.isTextSent() ? removeText(chatResponse) : chatResponse);
            sink.complete();
        })
            .subscribeOn(Schedulers.boundedElastic());
    }

    private static ChatResponse removeText(ChatResponse chatResponse) {
        return new ChatResponse(
            List.of(new Generation(new AssistantMessage(""))), chatResponse.getMetadata());
    }

    private static Usage add(Usage usage, Usage walkUsage) {
        return new DefaultUsage(
            usage.getPromptTokens() + walkUsage.getPromptTokens(),
            usage.getCompletionTokens() + walkUsage.getCompletionTokens());
    }

    private static ChatResponse createChatResponse(List<Generation> generations, Usage usage) {
        return ChatResponse.builder()
            .generations(generations)
            .metadata(
                ChatResponseMetadata.builder()
                    .usage(usage)
                    .build())
            .build();
    }

    /**
     * Looks like the answer of a guardrail that is attached to the Spring Agent itself.
     */
    private static ChatResponse createStoppedChatResponse(GuardrailResult guardrailResult, Usage usage) {
        ChatResponseMetadata.Builder metadataBuilder = ChatResponseMetadata.builder()
            .usage(usage);

        guardrailResult.metadata()
            .forEach(metadataBuilder::keyValue);

        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage(guardrailResult.text()))))
            .metadata(metadataBuilder.build())
            .build();
    }

    /**
     * Returns {@code null} when the walk ended because an agent paused.
     */
    private @Nullable AgentRunResult<String> walk(String input, RootContextHook rootContextHook) {
        GraphAgent<String, String> agent = GraphAgent.builder(graphSupplier.get())
            .name("springAgent")
            // agent runs are limited by the container's own setting, which does not count groups
            .attribute(GraphWalker.MAX_ITERATIONS, context -> Integer.MAX_VALUE)
            .hook(rootContextHook)
            .build();

        try {
            return agent.result(input);
        } catch (MemberPausedException memberPausedException) {
            return null;
        } catch (RunException runException) {
            if (runException.getCause() instanceof MemberPausedException) {
                return null;
            }

            if (runException.getCause() instanceof RuntimeException cause) {
                throw cause;
            }

            throw runException;
        }
    }

    @Override
    public ToolCallingChatOptions getOptions() {
        return ToolCallingChatOptions.builder()
            .build();
    }

    private static int getInputIndex(List<Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage) {
                return i;
            }
        }

        throw new IllegalStateException("The Spring Agent has no prompt");
    }

    /**
     * Hands the conversation to the run, and knows the usage of the run also when it does not finish.
     */
    private static final class RootContextHook implements RunHook {

        private final List<Message> conversationHistory;
        private volatile @Nullable ExecutionContext executionContext;

        private RootContextHook(List<Message> conversationHistory) {
            this.conversationHistory = List.copyOf(conversationHistory);
        }

        @Override
        @SuppressFBWarnings("EI2")
        public void onRunStart(ExecutionContext context) {
            executionContext = context;

            if (!conversationHistory.isEmpty()) {
                context.getConversation()
                    .reset(conversationHistory);
            }
        }

        private Usage getUsage() {
            ExecutionContext currentExecutionContext = executionContext;

            return currentExecutionContext == null ? new DefaultUsage(0, 0) : currentExecutionContext.getUsage();
        }
    }
}
