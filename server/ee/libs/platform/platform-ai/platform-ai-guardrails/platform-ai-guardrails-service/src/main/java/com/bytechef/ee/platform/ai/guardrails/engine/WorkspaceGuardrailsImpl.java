/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkspaceGuardrailsImpl implements WorkspaceGuardrails {

    static final String BLOCKED_TERM_LABEL = "[BLOCKED]";

    private final @Nullable Pattern blockedTermPattern;
    private final GuardrailsMetrics guardrailsMetrics;
    private final GuardrailsPolicy guardrailsPolicy;
    private final SensitiveTextGuard sensitiveTextGuard;

    public WorkspaceGuardrailsImpl(
        GuardrailsPolicy guardrailsPolicy, SensitiveDataRedactor sensitiveDataRedactor,
        GuardrailsMetrics guardrailsMetrics, ObjectMapper objectMapper) {

        this.blockedTermPattern = createBlockedTermPattern(guardrailsPolicy.blockedTerms());
        this.guardrailsMetrics = guardrailsMetrics;
        this.guardrailsPolicy = guardrailsPolicy;
        this.sensitiveTextGuard = new SensitiveTextGuard(
            guardrailsPolicy, sensitiveDataRedactor, guardrailsMetrics, objectMapper,
            SensitiveTextGuard.DEFAULT_PROMPT_TIMEOUT);
    }

    @Override
    public List<Message> checkUserMessages(List<Message> messages) {
        if (blockedTermPattern == null) {
            return messages;
        }

        return messages.stream()
            .map(message -> message instanceof UserMessage
                ? GuardedChatModel.mapTexts(message, text -> checkBlockedTerms(blockedTermPattern, text)) : message)
            .toList();
    }

    @Override
    public ChatModel guard(ChatModel chatModel, boolean jsonResponse) {
        if (!guardrailsPolicy.isModelGuarded()) {
            return chatModel;
        }

        return new GuardedChatModel(chatModel, sensitiveTextGuard, jsonResponse, guardrailsPolicy.scanResponses());
    }

    @Override
    public boolean isMemoryRedacted() {
        Set<SensitiveKind> redactedKinds = guardrailsPolicy.redactedKinds();

        return !redactedKinds.isEmpty();
    }

    @Override
    public List<Message> redactForMemory(List<Message> messages) {
        return GuardedChatModel.mapMessages(messages, sensitiveTextGuard::label);
    }

    private String checkBlockedTerms(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);

        if (!matcher.find()) {
            return text;
        }

        guardrailsMetrics.record("blocked_term");

        if (guardrailsPolicy.blockingMode() == BlockingMode.BLOCK) {
            throw new GuardrailsViolationException(
                "The message was blocked by the workspace guardrails because it contains a blocked term");
        }

        return matcher.replaceAll(Matcher.quoteReplacement(BLOCKED_TERM_LABEL));
    }

    private static @Nullable Pattern createBlockedTermPattern(List<String> blockedTerms) {
        if (blockedTerms.isEmpty()) {
            return null;
        }

        String regex = blockedTerms.stream()
            .map(Pattern::quote)
            .collect(Collectors.joining("|"));

        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
