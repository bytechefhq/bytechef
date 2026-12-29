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

package com.bytechef.platform.ai.guardrails;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;

/**
 * @author Ivica Cardic
 */
final class GuardedChatMemoryAdvisor implements BaseAdvisor {

    private final BaseAdvisor memoryAdvisor;
    private final List<RedactedMessage> runMessages = new ArrayList<>();
    private final WorkspaceGuardrails workspaceGuardrails;

    GuardedChatMemoryAdvisor(BaseAdvisor memoryAdvisor, WorkspaceGuardrails workspaceGuardrails) {
        this.memoryAdvisor = memoryAdvisor;
        this.workspaceGuardrails = workspaceGuardrails;
    }

    @Override
    public ChatClientRequest before(ChatClientRequest chatClientRequest, AdvisorChain advisorChain) {
        Prompt prompt = chatClientRequest.prompt();

        List<Message> messages = prompt.getInstructions();

        List<RedactedMessage> promptMessages = redact(
            messages.stream()
                .filter(message -> !(message instanceof SystemMessage))
                .toList());

        List<Message> memoryMessages = new ArrayList<>(
            messages.stream()
                .filter(SystemMessage.class::isInstance)
                .toList());

        for (RedactedMessage promptMessage : promptMessages) {
            memoryMessages.add(promptMessage.redacted());
        }

        ChatClientRequest memoryChatClientRequest = memoryAdvisor.before(
            chatClientRequest.mutate()
                .prompt(new Prompt(memoryMessages, prompt.getOptions()))
                .build(),
            advisorChain);

        Prompt memoryPrompt = memoryChatClientRequest.prompt();

        List<Message> restoredMessages = restore(memoryPrompt.getInstructions(), promptMessages);

        return memoryChatClientRequest.mutate()
            .prompt(new Prompt(restoredMessages, memoryPrompt.getOptions()))
            .build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse chatClientResponse, AdvisorChain advisorChain) {
        ChatResponse chatResponse = chatClientResponse.chatResponse();

        if (chatResponse == null) {
            memoryAdvisor.after(chatClientResponse, advisorChain);

            return chatClientResponse;
        }

        List<Generation> generations = chatResponse.getResults();

        List<RedactedMessage> replyMessages = redact(
            generations.stream()
                .map(generation -> (Message) generation.getOutput())
                .toList());

        List<Generation> redactedGenerations = new ArrayList<>();

        for (int index = 0; index < generations.size(); index++) {
            Generation generation = generations.get(index);
            RedactedMessage replyMessage = replyMessages.get(index);

            redactedGenerations.add(
                new Generation((AssistantMessage) replyMessage.redacted(), generation.getMetadata()));
        }

        memoryAdvisor.after(
            chatClientResponse.mutate()
                .chatResponse(new ChatResponse(redactedGenerations, chatResponse.getMetadata()))
                .build(),
            advisorChain);

        synchronized (runMessages) {
            runMessages.addAll(replyMessages);
        }

        return chatClientResponse;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(
        ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {

        Scheduler scheduler = getScheduler();

        return Mono.just(chatClientRequest)
            .publishOn(scheduler)
            .map(request -> before(request, streamAdvisorChain))
            .flatMapMany(streamAdvisorChain::nextStream)
            .publishOn(scheduler)
            .transform(flux -> new ChatClientMessageAggregator().aggregateChatClientResponse(
                flux, chatClientResponse -> after(chatClientResponse, streamAdvisorChain)));
    }

    @Override
    public String getName() {
        return memoryAdvisor.getName();
    }

    @Override
    public int getOrder() {
        return memoryAdvisor.getOrder();
    }

    @Override
    public Scheduler getScheduler() {
        return memoryAdvisor.getScheduler();
    }

    private static boolean isSameMessage(Message message, Message otherMessage) {
        if (message.getMessageType() != otherMessage.getMessageType() ||
            !Objects.requireNonNullElse(message.getText(), "")
                .equals(Objects.requireNonNullElse(otherMessage.getText(), ""))) {

            return false;
        }

        if (message instanceof AssistantMessage assistantMessage &&
            otherMessage instanceof AssistantMessage otherAssistantMessage) {

            return Objects.equals(assistantMessage.getToolCalls(), otherAssistantMessage.getToolCalls());
        }

        if (message instanceof ToolResponseMessage toolResponseMessage &&
            otherMessage instanceof ToolResponseMessage otherToolResponseMessage) {

            return Objects.equals(toolResponseMessage.getResponses(), otherToolResponseMessage.getResponses());
        }

        return true;
    }

    private List<RedactedMessage> redact(List<Message> messages) {
        List<Message> redactedMessages = workspaceGuardrails.redactForMemory(messages);
        List<RedactedMessage> result = new ArrayList<>();

        for (int index = 0; index < messages.size(); index++) {
            result.add(new RedactedMessage(messages.get(index), redactedMessages.get(index)));
        }

        return result;
    }

    private List<Message> restore(List<Message> messages, List<RedactedMessage> promptMessages) {
        List<Message> restoredMessages = new ArrayList<>(messages);

        synchronized (runMessages) {
            runMessages.addAll(promptMessages);

            int runIndex = runMessages.size() - 1;

            for (int index = restoredMessages.size() - 1; index >= 0; index--) {
                Message message = restoredMessages.get(index);

                if (message instanceof SystemMessage) {
                    continue;
                }

                int matchingRunIndex = runIndex;

                while (matchingRunIndex >= 0 && !isSameMessage(
                    message, runMessages.get(matchingRunIndex)
                        .redacted())) {

                    matchingRunIndex--;
                }

                if (matchingRunIndex < 0) {
                    break;
                }

                RedactedMessage runMessage = runMessages.get(matchingRunIndex);

                restoredMessages.set(index, runMessage.original());

                runIndex = matchingRunIndex - 1;
            }
        }

        return restoredMessages;
    }

    private record RedactedMessage(Message original, Message redacted) {
    }
}
