/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.util.MimeType;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class GuardedChatModel implements ChatModel {

    private final ChatModel delegate;
    private final boolean jsonResponse;
    private final boolean replyScanned;
    private final SensitiveTextGuard sensitiveTextGuard;

    GuardedChatModel(
        ChatModel delegate, SensitiveTextGuard sensitiveTextGuard, boolean jsonResponse, boolean replyScanned) {

        this.delegate = delegate;
        this.jsonResponse = jsonResponse;
        this.replyScanned = replyScanned;
        this.sensitiveTextGuard = sensitiveTextGuard;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatResponse chatResponse = delegate.call(hide(prompt));

        List<Generation> generations = chatResponse.getResults()
            .stream()
            .map(generation -> toGeneration(generation, this::restoreReply))
            .toList();

        return new ChatResponse(generations, chatResponse.getMetadata());
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.defer(() -> {
            Map<Integer, ChatGenerationMetadata> finishMetadata = new HashMap<>();
            Map<Integer, ReplyStream> replyStreams = new HashMap<>();

            return delegate.stream(hide(prompt))
                .map(chatResponse -> toStreamedChatResponse(chatResponse, replyStreams, finishMetadata))
                .concatWith(Flux.defer(() -> flush(replyStreams, finishMetadata)));
        });
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    private static Flux<ChatResponse> flush(
        Map<Integer, ReplyStream> replyStreams, Map<Integer, ChatGenerationMetadata> finishMetadata) {

        List<Generation> generations = new ArrayList<>();
        boolean textLeft = false;

        for (int index = 0; index < replyStreams.size(); index++) {
            ReplyStream replyStream = replyStreams.get(index);

            String text = replyStream.flush();

            textLeft = textLeft || !text.isEmpty();

            generations.add(
                new Generation(
                    new AssistantMessage(text), finishMetadata.getOrDefault(index, ChatGenerationMetadata.NULL)));
        }

        return textLeft || !finishMetadata.isEmpty() ? Flux.just(new ChatResponse(generations)) : Flux.empty();
    }

    private static Generation withoutFinishReason(Generation generation) {
        ChatGenerationMetadata chatGenerationMetadata = generation.getMetadata();
        ChatGenerationMetadata.Builder builder = ChatGenerationMetadata.builder()
            .contentFilters(chatGenerationMetadata.getContentFilters());

        for (Map.Entry<String, Object> entry : chatGenerationMetadata.entrySet()) {
            builder.metadata(entry.getKey(), entry.getValue());
        }

        return new Generation(generation.getOutput(), builder.build());
    }

    private Prompt hide(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        List<Message> hiddenMessages = mapMessages(messages, sensitiveTextGuard::hide);

        return hiddenMessages == messages ? prompt : new Prompt(hiddenMessages, prompt.getOptions());
    }

    private static boolean isTextual(MimeType mimeType) {
        String subtype = mimeType.getSubtype();

        return "text".equals(mimeType.getType()) || subtype.endsWith("json") || subtype.endsWith("xml");
    }

    private static Media mapMedia(Media media, UnaryOperator<String> textMapper) {
        if (!isTextual(media.getMimeType()) || !(media.getData() instanceof byte[] data)) {
            return media;
        }

        String text = new String(data, StandardCharsets.UTF_8);

        String mappedText = textMapper.apply(text);

        if (mappedText.equals(text)) {
            return media;
        }

        Media.Builder mediaBuilder = Media.builder()
            .mimeType(media.getMimeType())
            .data(mappedText.getBytes(StandardCharsets.UTF_8))
            .name(media.getName());

        if (media.getId() != null) {
            mediaBuilder.id(media.getId());
        }

        return mediaBuilder.build();
    }

    static List<Message> mapMessages(List<Message> messages, UnaryOperator<List<String>> textsMapper) {
        List<String> texts = new ArrayList<>();

        for (Message message : messages) {
            mapTexts(message, text -> {
                texts.add(text);

                return text;
            });
        }

        List<String> mappedTexts = textsMapper.apply(texts);

        if (mappedTexts.equals(texts)) {
            return messages;
        }

        Map<String, String> mappedTextsByText = new HashMap<>();

        for (int index = 0; index < texts.size(); index++) {
            mappedTextsByText.put(texts.get(index), mappedTexts.get(index));
        }

        return messages.stream()
            .map(message -> mapTexts(message, mappedTextsByText::get))
            .toList();
    }

    static Message mapTexts(Message message, UnaryOperator<String> textMapper) {
        return switch (message) {
            case SystemMessage systemMessage -> systemMessage.mutate()
                .text(mapText(systemMessage.getText(), textMapper))
                .build();
            case UserMessage userMessage -> userMessage.mutate()
                .text(mapText(userMessage.getText(), textMapper))
                .media(
                    userMessage.getMedia()
                        .stream()
                        .map(media -> mapMedia(media, textMapper))
                        .toList())
                .build();
            case AssistantMessage assistantMessage -> assistantMessage.mutate()
                .content(mapText(assistantMessage.getText(), textMapper))
                .toolCalls(
                    assistantMessage.getToolCalls()
                        .stream()
                        .map(toolCall -> new AssistantMessage.ToolCall(
                            toolCall.id(), toolCall.type(), toolCall.name(),
                            mapText(toolCall.arguments(), textMapper)))
                        .toList())
                .build();
            case ToolResponseMessage toolResponseMessage -> ToolResponseMessage.builder()
                .responses(
                    toolResponseMessage.getResponses()
                        .stream()
                        .map(toolResponse -> new ToolResponseMessage.ToolResponse(
                            toolResponse.id(), toolResponse.name(),
                            mapText(toolResponse.responseData(), textMapper)))
                        .toList())
                .metadata(toolResponseMessage.getMetadata())
                .build();
            default -> throw new GuardrailsViolationException(
                "The workspace guardrails cannot check a message of type " + message.getClass()
                    .getName());
        };
    }

    private static String mapText(String text, UnaryOperator<String> textMapper) {
        return StringUtils.hasText(text) ? textMapper.apply(text) : text;
    }

    private String restoreReply(String text) {
        String scannedText = replyScanned ? sensitiveTextGuard.scanReply(text, jsonResponse, false) : text;

        String restoredText = sensitiveTextGuard.restore(scannedText, jsonResponse);

        sensitiveTextGuard.reportChangedTokens(restoredText);

        return restoredText;
    }

    private Generation toGeneration(Generation generation, UnaryOperator<String> textMapper) {
        AssistantMessage assistantMessage = generation.getOutput();
        List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls()
            .stream()
            .map(toolCall -> new AssistantMessage.ToolCall(
                toolCall.id(), toolCall.type(), toolCall.name(),
                mapText(
                    toolCall.arguments(),
                    arguments -> sensitiveTextGuard.restoreArguments(toolCall.name(), arguments))))
            .toList();
        String text = assistantMessage.getText();

        String mappedText = textMapper.apply(text == null ? "" : text);

        return new Generation(
            assistantMessage.mutate()
                .content(text == null && mappedText.isEmpty() ? null : mappedText)
                .toolCalls(toolCalls)
                .build(),
            generation.getMetadata());
    }

    private ChatResponse toStreamedChatResponse(
        ChatResponse chatResponse, Map<Integer, ReplyStream> replyStreams,
        Map<Integer, ChatGenerationMetadata> finishMetadata) {

        List<Generation> generations = new ArrayList<>();

        for (Generation generation : chatResponse.getResults()) {
            ReplyStream replyStream = replyStreams.computeIfAbsent(
                generations.size(), _ -> new ReplyStream(sensitiveTextGuard, jsonResponse, replyScanned));
            AssistantMessage assistantMessage = generation.getOutput();
            ChatGenerationMetadata chatGenerationMetadata = generation.getMetadata();
            Generation streamedGeneration = generation;

            if (!assistantMessage.hasToolCalls() && StringUtils.hasText(chatGenerationMetadata.getFinishReason())) {
                finishMetadata.put(generations.size(), chatGenerationMetadata);

                streamedGeneration = withoutFinishReason(generation);
            }

            generations.add(
                toGeneration(
                    streamedGeneration,
                    text -> assistantMessage.hasToolCalls() ? replyStream.push(text) + replyStream.flush()
                        : replyStream.push(text)));
        }

        return new ChatResponse(generations, chatResponse.getMetadata());
    }
}
