/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(WorkspaceGuardrailsImpl.class);

    static final String BLOCKED_TERM_LABEL = "[BLOCKED]";

    private static final String MASKED_SECRET_REFUSAL =
        "The tool was not run because its arguments contain a label that stands for a secret, which the " +
            "workspace guardrails hid. The real value cannot be sent to a tool. Leave the secret out, or tell the user to set it in the tool's "
            +
            "connection.";

    private static final String MASKED_SECRET_SERVER_TOOL_REFUSAL =
        "The tool was not run because its arguments contain a label that stands for a secret, which the " +
            "workspace guardrails hid, and this tool cannot get the secret behind it. Do not report success, and " +
            "do not call the tool again without the secret unless you tell the user what is missing. Tell the user " +
            "to enter the secret themselves, for example in a connection.";

    private final @Nullable Pattern blockedTermPattern;
    private final GuardrailsMetrics guardrailsMetrics;
    private final GuardrailsPolicy guardrailsPolicy;
    private final Set<String> labelReceivingToolNames;
    private final @Nullable Pattern maskedTermPattern;
    private final SensitiveTextGuard sensitiveTextGuard;

    public WorkspaceGuardrailsImpl(
        GuardrailsPolicy guardrailsPolicy, SensitiveDataRedactor sensitiveDataRedactor,
        GuardrailsMetrics guardrailsMetrics, ObjectMapper objectMapper) {

        this(guardrailsPolicy, sensitiveDataRedactor, guardrailsMetrics, objectMapper, Set.of(), Set.of());
    }

    public WorkspaceGuardrailsImpl(
        GuardrailsPolicy guardrailsPolicy, SensitiveDataRedactor sensitiveDataRedactor,
        GuardrailsMetrics guardrailsMetrics, ObjectMapper objectMapper, Set<String> secretRestoringToolNames,
        Set<String> labelReceivingToolNames) {

        this.blockedTermPattern = createTermPattern(guardrailsPolicy.blockedTerms());
        this.guardrailsMetrics = guardrailsMetrics;
        this.guardrailsPolicy = guardrailsPolicy;
        this.labelReceivingToolNames = Set.copyOf(labelReceivingToolNames);
        this.maskedTermPattern = createTermPattern(guardrailsPolicy.maskedTerms());
        this.sensitiveTextGuard = new SensitiveTextGuard(
            guardrailsPolicy, sensitiveDataRedactor, guardrailsMetrics, objectMapper,
            SensitiveTextGuard.DEFAULT_PROMPT_TIMEOUT, secretRestoringToolNames);
    }

    @Override
    public Optional<String> checkServerToolInput(String toolName, String toolInput) {
        boolean refused = labelReceivingToolNames.contains(toolName)
            ? sensitiveTextGuard.containsUnknownSecretLabel(toolInput)
            : sensitiveTextGuard.containsMaskedSecret(toolInput);

        return refused ? refuseToolCall(MASKED_SECRET_SERVER_TOOL_REFUSAL) : Optional.empty();
    }

    @Override
    public Optional<String> checkToolInput(String toolInput) {
        return sensitiveTextGuard.containsMaskedSecret(toolInput)
            ? refuseToolCall(MASKED_SECRET_REFUSAL) : Optional.empty();
    }

    @Override
    public List<Message> checkUserMessages(List<Message> messages) {
        if (blockedTermPattern == null && maskedTermPattern == null) {
            return messages;
        }

        return messages.stream()
            .map(message -> message instanceof UserMessage
                ? GuardedChatModel.mapTexts(message, this::checkTerms) : message)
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
    public String hideSecrets(String toolName, String text) {
        return labelReceivingToolNames.contains(toolName)
            ? sensitiveTextGuard.hideSecrets(text) : sensitiveTextGuard.hideSecrets(toolName, text);
    }

    @Override
    public boolean isMemoryRedacted() {
        Set<SensitiveKind> redactedKinds = guardrailsPolicy.redactedKinds();

        return !redactedKinds.isEmpty();
    }

    @Override
    public String labelSecrets(String text) {
        return sensitiveTextGuard.labelSecrets(text);
    }

    @Override
    public List<Message> maskUserMessages(List<Message> messages) {
        return messages.stream()
            .map(message -> message instanceof UserMessage
                ? GuardedChatModel.mapTexts(message, this::maskTerms) : message)
            .toList();
    }

    @Override
    public List<Message> redactForMemory(List<Message> messages) {
        return GuardedChatModel.mapMessages(messages, sensitiveTextGuard::label);
    }

    @Override
    public String restoreSecrets(String toolName, String toolInput) {
        return sensitiveTextGuard.restoreSecrets(toolName, toolInput);
    }

    private String checkTerms(String text) {
        if (blockedTermPattern != null && blockedTermPattern.matcher(text)
            .find()) {

            guardrailsMetrics.record("blocked_term");

            throw new GuardrailsViolationException(
                "The message was blocked by the workspace guardrails because it contains a blocked term");
        }

        return maskTerms(maskedTermPattern, text);
    }

    private String maskTerms(String text) {
        return maskTerms(maskedTermPattern, maskTerms(blockedTermPattern, text));
    }

    private String maskTerms(@Nullable Pattern termPattern, String text) {
        if (termPattern == null) {
            return text;
        }

        Matcher matcher = termPattern.matcher(text);

        if (!matcher.find()) {
            return text;
        }

        guardrailsMetrics.record("blocked_term");

        return matcher.replaceAll(Matcher.quoteReplacement(BLOCKED_TERM_LABEL));
    }

    private Optional<String> refuseToolCall(String refusal) {
        log.warn("A tool was not run because its arguments contain a hidden secret");

        guardrailsMetrics.record("tool_call_refused");

        return Optional.of(refusal);
    }

    private static @Nullable Pattern createTermPattern(List<String> terms) {
        if (terms.isEmpty()) {
            return null;
        }

        String regex = terms.stream()
            .sorted(Comparator.comparingInt(String::length)
                .reversed())
            .map(Pattern::quote)
            .collect(Collectors.joining("|"));

        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
