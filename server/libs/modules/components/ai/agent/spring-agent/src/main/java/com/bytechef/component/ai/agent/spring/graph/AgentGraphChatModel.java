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
import java.util.function.Supplier;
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
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

/**
 * Lets the chat memory and the guardrails of the container wrap a whole run of agents, by running the agents where a
 * chat client expects a model. The last user message is the input of the run, and the messages before it are the
 * conversation that the agents start from.
 *
 * @author Ivica Cardic
 */
public class AgentGraphChatModel implements ChatModel {

    private final Supplier<Graph<String, String>> graphSupplier;

    public AgentGraphChatModel(Supplier<Graph<String, String>> graphSupplier) {
        this.graphSupplier = graphSupplier;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        int inputIndex = getInputIndex(messages);

        String input = messages.get(inputIndex)
            .getText();
        List<Message> conversationHistory = List.copyOf(messages.subList(0, inputIndex));

        GraphAgent<String, String> agent = GraphAgent.builder(graphSupplier.get())
            .name("springAgent")
            // agent runs are limited by the container's own setting, which does not count groups
            .attribute(GraphWalker.MAX_ITERATIONS, context -> Integer.MAX_VALUE)
            .hook(new ConversationHistoryHook(conversationHistory))
            .build();

        AgentRunResult<String> agentRunResult;

        try {
            agentRunResult = agent.result(input == null ? "" : input);
        } catch (RunException runException) {
            if (runException.getCause() instanceof RuntimeException cause) {
                throw cause;
            }

            throw runException;
        }

        return ChatResponse.builder()
            .generations(List.of(new Generation(new AssistantMessage(agentRunResult.output()))))
            .metadata(
                ChatResponseMetadata.builder()
                    .usage(agentRunResult.usage())
                    .build())
            .build();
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

    private record ConversationHistoryHook(List<Message> conversationHistory) implements RunHook {

        @Override
        public void onRunStart(ExecutionContext context) {
            if (!conversationHistory.isEmpty()) {
                context.getConversation()
                    .reset(conversationHistory);
            }
        }
    }
}
