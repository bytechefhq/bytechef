/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import com.bytechef.platform.ai.guardrails.EscapedForms;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.SensitiveSpan;
import com.bytechef.platform.ai.sensitivedata.exception.SensitiveDataDetectionException;
import com.bytechef.platform.ai.sensitivedata.tokenization.PiiTokenSession;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class SensitiveTextGuard {

    static final Duration DEFAULT_PROMPT_TIMEOUT = Duration.ofSeconds(15);

    private static final Pattern TOKEN_TRACE_PATTERN = Pattern.compile(
        "PII(?:\\\\*[_-]+[A-Z0-9]+)+", Pattern.CASE_INSENSITIVE);

    private static final Logger log = LoggerFactory.getLogger(SensitiveTextGuard.class);

    private static final Pattern MASKED_SECRET_PATTERN = Pattern.compile(
        "(?:(?<![A-Z0-9])|(?<=%5B)|(?<=\\\\u005B))REDACTED(?:\\\\*_|%5F)SECRET(?![A-Z0-9])");

    private final Set<String> foreignTokens = ConcurrentHashMap.newKeySet();
    private final GuardrailsMetrics guardrailsMetrics;
    private final KnownValues knownValues = new KnownValues();
    private final Set<String> learnedTexts = ConcurrentHashMap.newKeySet();
    private final Set<String> numberTokens = ConcurrentHashMap.newKeySet();
    private final ObjectMapper objectMapper;
    private final ObjectReader objectReader;
    private final PiiTokenSession piiTokenSession = PiiTokenSession.create();
    private final Duration promptTimeout;
    private final Set<SensitiveKind> redactedKinds;
    private final Set<String> secretRestoringToolNames;
    private final KnownValues secretValues = new KnownValues();
    private final Set<SensitiveKind> scannedReplyKinds;
    private final boolean secretMasked;
    private final @Nullable SecretTokenSession secretTokenSession;
    private final SensitiveDataRedactor sensitiveDataRedactor;
    private final Set<String> stringTokens = ConcurrentHashMap.newKeySet();
    private final Set<String> unresolvedTokens = ConcurrentHashMap.newKeySet();

    SensitiveTextGuard(
        GuardrailsPolicy guardrailsPolicy, SensitiveDataRedactor sensitiveDataRedactor,
        GuardrailsMetrics guardrailsMetrics, ObjectMapper objectMapper, Duration promptTimeout,
        Set<String> secretRestoringToolNames) {

        this.guardrailsMetrics = guardrailsMetrics;
        this.objectMapper = objectMapper;
        this.objectReader = objectMapper.reader()
            .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.promptTimeout = promptTimeout;
        this.redactedKinds = guardrailsPolicy.redactedKinds();
        this.scannedReplyKinds = guardrailsPolicy.scannedReplyKinds();
        this.secretMasked = guardrailsPolicy.isSecretMasked();
        this.secretRestoringToolNames = Set.copyOf(secretRestoringToolNames);
        this.secretTokenSession = secretRestoringToolNames.isEmpty() ? null : new SecretTokenSession();
        this.sensitiveDataRedactor = sensitiveDataRedactor;
    }

    boolean containsMaskedSecret(String text) {
        if (!secretMasked) {
            return false;
        }

        Matcher matcher = MASKED_SECRET_PATTERN.matcher(text);

        return matcher.find();
    }

    boolean containsUnknownSecretLabel(String text) {
        return containsMaskedSecret(secretTokenSession == null ? text : secretTokenSession.withoutTokens(text));
    }

    List<String> hide(List<String> texts) {
        if (redactedKinds.isEmpty()) {
            return texts;
        }

        long deadline = System.nanoTime() + promptTimeout.toNanos();

        for (String text : texts) {
            if (learnedTexts.contains(text)) {
                continue;
            }

            learn(text, deadline);

            learnedTexts.add(text);
        }

        List<String> hiddenTexts = texts.stream()
            .map(text -> hide(text, knownValues))
            .toList();

        checkDeadline(deadline);

        return hiddenTexts;
    }

    String hideSecrets(String toolName, String text) {
        return isSecretRestored(toolName) ? hideSecrets(text) : text;
    }

    String hideSecrets(String text) {
        JsonNode jsonNode = parse(text);

        if (jsonNode == null) {
            return hide(text, secretValues);
        }

        JsonNode hiddenJsonNode = mapStrings(jsonNode, this::hideNestedSecrets, UnaryOperator.identity());

        return hide(
            hiddenJsonNode.equals(jsonNode) ? text : objectMapper.writeValueAsString(hiddenJsonNode), secretValues);
    }

    String labelSecrets(String text) {
        if (!secretMasked) {
            return text;
        }

        List<String> hiddenTexts = hide(List.of(text));

        return secretTokenSession == null ? hiddenTexts.getFirst() : hideSecrets(text);
    }

    void reportChangedTokens(String text) {
        Set<String> changedTokens = findChangedTokens(text);

        if (changedTokens.isEmpty()) {
            return;
        }

        unresolvedTokens.addAll(changedTokens);

        log.warn("The model returned a protected value that is not known in this run");

        guardrailsMetrics.record("token_unresolved");
    }

    List<String> label(List<String> texts) {
        List<String> hiddenTexts = hide(texts);

        if (secretTokenSession != null) {
            hiddenTexts = hiddenTexts.stream()
                .map(secretTokenSession::label)
                .toList();
        }

        String sessionId = getSessionId();

        if (sessionId == null) {
            return hiddenTexts;
        }

        Pattern tokenPattern = Pattern.compile("\\[PII_([A-Z0-9_]+)_\\d+_" + sessionId + "]");

        return hiddenTexts.stream()
            .map(text -> tokenPattern.matcher(text)
                .replaceAll("[REDACTED_$1]"))
            .toList();
    }

    String restore(String text, boolean json) {
        Pattern tokenPattern = getTokenPattern();

        if (tokenPattern == null) {
            return text;
        }

        Matcher matcher = tokenPattern.matcher(text);
        Map<String, String> values = piiTokenSession.tokens();
        StringBuilder sb = new StringBuilder(text.length());

        while (matcher.find()) {
            matcher.appendReplacement(sb, Matcher.quoteReplacement(toRestoredText(matcher, values, json)));
        }

        matcher.appendTail(sb);

        return sb.toString();
    }

    String restoreSecrets(String toolName, String arguments) {
        return secretTokenSession != null && isSecretRestored(toolName)
            ? restoreSecrets(secretTokenSession, arguments) : arguments;
    }

    String restoreArguments(String arguments) {
        if (!containsTokenTrace(arguments)) {
            return arguments;
        }

        JsonNode jsonNode = parse(arguments);

        if (jsonNode == null) {
            throw createUnresolvedTokenException();
        }

        JsonNode restoredJsonNode = mapStrings(
            jsonNode, this::restoreArgument, name -> restore(name, false));
        String restoredArguments = objectMapper.writeValueAsString(restoredJsonNode);

        if (containsTokenTrace(restoredArguments)) {
            throw createUnresolvedTokenException();
        }

        return restoredArguments;
    }

    String scanReply(String text, boolean json, boolean insideString) {
        List<int[]> tokenRanges = getTokenRanges(text);

        SensitiveDataRedactor.RedactionResult redactionResult = runDetection(
            () -> getReplyRedactor().redactWithSpans(
                text, scannedReplyKinds, SensitiveDataRedactor.DEFAULT_MIN_CONFIDENCE, guardrailsMetrics, List.of(),
                span -> toReplyReplacement(text, span, tokenRanges, json, insideString)));

        String scannedText = redactionResult.text();

        if (!scannedText.equals(text)) {
            guardrailsMetrics.record("reply_redacted");
        }

        return scannedText;
    }

    List<int[]> getReplyRanges(String text) {
        List<int[]> ranges = getTokenRanges(text);

        List<SensitiveSpan> sensitiveSpans = runDetection(
            () -> List.copyOf(getReplyRedactor().detectCandidates(text, guardrailsMetrics)));

        for (SensitiveSpan sensitiveSpan : sensitiveSpans) {
            ranges.add(new int[] {
                sensitiveSpan.start(), sensitiveSpan.end()
            });
        }

        return ranges;
    }

    boolean hasTokens() {
        Map<String, String> tokens = piiTokenSession.tokens();

        return !tokens.isEmpty();
    }

    static boolean isInsideString(String text, int end, boolean insideString) {
        boolean inside = insideString;

        for (int index = 0; index < end; index++) {
            char character = text.charAt(index);

            if (character == '\\') {
                index++;
            } else if (character == '"') {
                inside = !inside;
            }
        }

        return inside;
    }

    private static List<SensitiveSpan> clipAndMerge(List<SensitiveSpan> sensitiveSpans, int start) {
        List<SensitiveSpan> sortedSpans = sensitiveSpans.stream()
            .filter(sensitiveSpan -> sensitiveSpan.end() > start)
            .sorted(Comparator.comparingInt(SensitiveSpan::start))
            .toList();
        List<SensitiveSpan> mergedSpans = new ArrayList<>();

        for (SensitiveSpan sensitiveSpan : sortedSpans) {
            SensitiveSpan clippedSpan = new SensitiveSpan(
                sensitiveSpan.kind(), sensitiveSpan.category(), Math.max(start, sensitiveSpan.start()),
                sensitiveSpan.end(), sensitiveSpan.confidence());

            SensitiveSpan previousSpan = mergedSpans.isEmpty() ? null : mergedSpans.getLast();

            if (previousSpan == null || previousSpan.end() < clippedSpan.start()) {
                mergedSpans.add(clippedSpan);

                continue;
            }

            SensitiveSpan leadingSpan =
                previousSpan.kind() != SensitiveKind.SECRET && clippedSpan.kind() == SensitiveKind.SECRET
                    ? clippedSpan : previousSpan;

            mergedSpans.set(
                mergedSpans.size() - 1,
                new SensitiveSpan(
                    leadingSpan.kind(), leadingSpan.category(), previousSpan.start(),
                    Math.max(previousSpan.end(), clippedSpan.end()), leadingSpan.confidence()));
        }

        return mergedSpans;
    }

    private boolean containsTokenTrace(String text) {
        Set<String> changedTokens = findChangedTokens(text);

        return !changedTokens.isEmpty();
    }

    private void checkDeadline(long deadline) {
        if (System.nanoTime() > deadline) {
            throw new GuardrailsViolationException(
                "The prompt is too large to be checked for sensitive data within %d seconds".formatted(
                    promptTimeout.toSeconds()));
        }
    }

    private GuardrailsViolationException createUnresolvedTokenException() {
        guardrailsMetrics.record("token_unresolved");

        return new GuardrailsViolationException(
            "The model changed a protected value in a tool call, so the tool was not run");
    }

    private void detect(String context, String value, boolean serializedJson, long deadline) {
        checkDeadline(deadline);

        String text = context + value;

        SensitiveDataRedactor.RedactionResult redactionResult = runDetection(
            () -> sensitiveDataRedactor.redactWithSpans(text, redactedKinds, guardrailsMetrics));

        List<SensitiveSpan> sensitiveSpans = withoutSecretTokens(text, redactionResult.accepted());

        Function<SensitiveSpan, String> replacer = piiTokenSession.replacerFor(text);

        for (SensitiveSpan sensitiveSpan : clipAndMerge(sensitiveSpans, context.length())) {
            String sensitiveValue = text.substring(sensitiveSpan.start(), sensitiveSpan.end());

            if (serializedJson && containsJsonSyntax(sensitiveValue)) {
                continue;
            }

            boolean partOfWord = KnownValues.isInsideWord(text, sensitiveSpan.start()) ||
                KnownValues.isInsideWord(text, sensitiveSpan.end());

            if (secretTokenSession != null && sensitiveSpan.kind() == SensitiveKind.SECRET) {
                String secret = parse(value) == null ? sensitiveValue : unescape(sensitiveValue);

                String secretToken = secretTokenSession.tokenFor(secret);

                knownValues.add(sensitiveValue, secretToken, partOfWord);
                knownValues.add(secret, secretToken, partOfWord);

                addSecretValues(sensitiveValue, secretToken);
                addSecretValues(secret, secretToken);
            } else {
                knownValues.add(sensitiveValue, replacer.apply(sensitiveSpan), partOfWord);
            }

            guardrailsMetrics.record(
                sensitiveSpan.kind() == SensitiveKind.SECRET ? "secret_redacted" : "pii_tokenized");
        }
    }

    private void addSecretValues(String secret, String secretToken) {
        for (String escapedForm : EscapedForms.of(secret)) {
            secretValues.add(escapedForm, secretToken, true);
        }
    }

    private Set<String> findChangedTokens(String text) {
        String sessionId = getSessionId();

        if (sessionId == null) {
            return Set.of();
        }

        String sessionSuffix = "_" + sessionId.toUpperCase(Locale.ROOT) + "_";
        Set<String> tokenPrefixes = getTokenPrefixes();

        return findTokenTraces(text)
            .stream()
            .filter(
                token -> (token + "_").contains(sessionSuffix) ||
                    (!foreignTokens.contains(token) && tokenPrefixes.stream()
                        .anyMatch(tokenPrefix -> isNumberedToken(token, tokenPrefix))))
            .collect(Collectors.toSet());
    }

    private static Set<String> findTokenTraces(String text) {
        Matcher matcher = TOKEN_TRACE_PATTERN.matcher(text);

        return matcher.results()
            .map(MatchResult::group)
            .map(
                token -> token.replace("\\", "")
                    .replaceAll("[_-]+", "_")
                    .toUpperCase(Locale.ROOT))
            .collect(Collectors.toSet());
    }

    private Set<String> getTokenPrefixes() {
        Map<String, String> tokens = piiTokenSession.tokens();

        return tokens.keySet()
            .stream()
            .map(token -> token.substring(1, token.lastIndexOf('_', token.lastIndexOf('_') - 1) + 1))
            .collect(Collectors.toSet());
    }

    private static boolean isNumberedToken(String token, String tokenPrefix) {
        return token.startsWith(tokenPrefix) && token.length() > tokenPrefix.length() &&
            Character.isDigit(token.charAt(tokenPrefix.length()));
    }

    private static boolean containsJsonSyntax(String text) {
        return text.chars()
            .anyMatch(character -> "\"\\{}[]".indexOf(character) >= 0);
    }

    private @Nullable String getSessionId() {
        Map<String, String> tokens = piiTokenSession.tokens();

        return tokens.keySet()
            .stream()
            .findFirst()
            .map(token -> token.substring(token.lastIndexOf('_') + 1, token.length() - 1))
            .orElse(null);
    }

    private @Nullable Pattern getTokenPattern() {
        String sessionId = getSessionId();

        if (sessionId == null) {
            return null;
        }

        return Pattern.compile(
            "(\"?)(\\\\{0,2}\\[PII(?:\\\\{0,2}_[A-Z0-9]+)+\\\\{0,2}_" + sessionId + "\\\\{0,2}])(\"?)");
    }

    private List<int[]> getTokenRanges(String text) {
        List<int[]> ranges = secretTokenSession == null
            ? new ArrayList<>() : secretTokenSession.getTokenRanges(text);
        Pattern tokenPattern = getTokenPattern();

        if (tokenPattern == null) {
            return ranges;
        }

        Matcher matcher = tokenPattern.matcher(text);

        while (matcher.find()) {
            ranges.add(new int[] {
                matcher.start(), matcher.end()
            });
        }

        return ranges;
    }

    private SensitiveDataRedactor getReplyRedactor() {
        return sensitiveDataRedactor.streamSafeView();
    }

    private String hide(String text, KnownValues hiddenValues) {
        JsonNode jsonNode = parse(text);

        if (jsonNode == null) {
            return hiddenValues.replaceIn(text, _ -> {});
        }

        JsonNode hiddenJsonNode = hide(jsonNode, hiddenValues);

        return hiddenJsonNode.equals(jsonNode) ? text : objectMapper.writeValueAsString(hiddenJsonNode);
    }

    private JsonNode hide(JsonNode jsonNode, KnownValues hiddenValues) {
        JsonNodeFactory jsonNodeFactory = objectMapper.getNodeFactory();

        if (jsonNode.isObject()) {
            ObjectNode objectNode = jsonNodeFactory.objectNode();

            for (Map.Entry<String, JsonNode> property : jsonNode.properties()) {
                objectNode.set(
                    hiddenValues.replaceIn(property.getKey(), _ -> {}), hide(property.getValue(), hiddenValues));
            }

            return objectNode;
        }

        if (jsonNode.isArray()) {
            ArrayNode arrayNode = jsonNodeFactory.arrayNode();

            for (JsonNode elementJsonNode : jsonNode) {
                arrayNode.add(hide(elementJsonNode, hiddenValues));
            }

            return arrayNode;
        }

        if (!jsonNode.isString() && !jsonNode.isNumber()) {
            return jsonNode;
        }

        String value = jsonNode.asString();

        String hiddenValue = hiddenValues.replaceIn(
            value, jsonNode.isNumber() ? numberTokens::add : stringTokens::add);

        return hiddenValue.equals(value) ? jsonNode : jsonNodeFactory.stringNode(hiddenValue);
    }

    private JsonNode hideNestedSecrets(String value) {
        JsonNodeFactory jsonNodeFactory = objectMapper.getNodeFactory();

        return jsonNodeFactory.stringNode(parse(value) == null ? value : hideSecrets(value));
    }

    private boolean isSecretRestored(String toolName) {
        return secretTokenSession != null && secretRestoringToolNames.contains(toolName);
    }

    private boolean isNumberToken(String token) {
        return numberTokens.contains(token) && !stringTokens.contains(token);
    }

    private void learn(String text, long deadline) {
        for (String token : findTokenTraces(text)) {
            if (!unresolvedTokens.contains(token)) {
                foreignTokens.add(token);
            }
        }

        JsonNode jsonNode = parse(text);

        detect("", text, jsonNode != null, deadline);

        if (jsonNode != null) {
            learn("", "", jsonNode, deadline);
        }
    }

    private void learn(String parentName, String name, JsonNode jsonNode, long deadline) {
        if (jsonNode.isObject()) {
            for (Map.Entry<String, JsonNode> property : jsonNode.properties()) {
                detect("", property.getKey(), false, deadline);

                learn(name, property.getKey(), property.getValue(), deadline);
            }
        } else if (jsonNode.isArray()) {
            for (JsonNode elementJsonNode : jsonNode) {
                learn(parentName, name, elementJsonNode, deadline);
            }
        } else if (jsonNode.isString() || jsonNode.isNumber()) {
            String context = (parentName + " " + name).strip();

            detect(context.isEmpty() ? "" : context + ": ", jsonNode.asString(), false, deadline);
        }
    }

    private JsonNode mapStrings(
        JsonNode jsonNode, Function<String, JsonNode> function, UnaryOperator<String> nameMapper) {

        JsonNodeFactory jsonNodeFactory = objectMapper.getNodeFactory();

        if (jsonNode.isObject()) {
            ObjectNode objectNode = jsonNodeFactory.objectNode();

            for (Map.Entry<String, JsonNode> property : jsonNode.properties()) {
                objectNode.set(
                    nameMapper.apply(property.getKey()), mapStrings(property.getValue(), function, nameMapper));
            }

            return objectNode;
        }

        if (jsonNode.isArray()) {
            ArrayNode arrayNode = jsonNodeFactory.arrayNode();

            for (JsonNode elementJsonNode : jsonNode) {
                arrayNode.add(mapStrings(elementJsonNode, function, nameMapper));
            }

            return arrayNode;
        }

        return jsonNode.isString() ? function.apply(jsonNode.asString()) : jsonNode;
    }

    private @Nullable JsonNode parse(String text) {
        String strippedText = text.strip();

        if (!strippedText.startsWith("{") && !strippedText.startsWith("[")) {
            return null;
        }

        try {
            return objectReader.readTree(strippedText);
        } catch (JacksonException _) {
            return null;
        }
    }

    private JsonNode restoreArgument(String argument) {
        JsonNodeFactory jsonNodeFactory = objectMapper.getNodeFactory();

        if (isNumberToken(argument)) {
            Map<String, String> tokens = piiTokenSession.tokens();

            return objectReader.readTree(tokens.get(argument));
        }

        if (!containsTokenTrace(argument)) {
            return jsonNodeFactory.stringNode(argument);
        }

        JsonNode nestedJsonNode = parse(argument);

        if (nestedJsonNode != null) {
            return jsonNodeFactory.stringNode(
                objectMapper.writeValueAsString(
                    mapStrings(nestedJsonNode, this::restoreArgument, name -> restore(name, false))));
        }

        return jsonNodeFactory.stringNode(restore(argument, false));
    }

    private JsonNode restoreSecret(SecretTokenSession tokenSession, String argument) {
        JsonNodeFactory jsonNodeFactory = objectMapper.getNodeFactory();

        return jsonNodeFactory.stringNode(
            parse(argument) == null ? tokenSession.restore(argument) : restoreSecrets(tokenSession, argument));
    }

    private String restoreSecrets(SecretTokenSession tokenSession, String json) {
        if (!tokenSession.containsToken(json)) {
            return json;
        }

        JsonNode jsonNode = parse(json);

        if (jsonNode == null) {
            return json;
        }

        return objectMapper.writeValueAsString(
            mapStrings(jsonNode, argument -> restoreSecret(tokenSession, argument), tokenSession::restore));
    }

    private static <T> T runDetection(Supplier<T> detection) {
        try {
            return detection.get();
        } catch (SensitiveDataDetectionException exception) {
            throw new GuardrailsViolationException("The text could not be checked for sensitive data", exception);
        }
    }

    private static String toReplyReplacement(
        String text, SensitiveSpan sensitiveSpan, List<int[]> tokenRanges, boolean json, boolean insideString) {

        for (int[] tokenRange : tokenRanges) {
            if (sensitiveSpan.start() >= tokenRange[0] && sensitiveSpan.end() <= tokenRange[1]) {
                return text.substring(sensitiveSpan.start(), sensitiveSpan.end());
            }
        }

        if (json && !isInsideString(text, sensitiveSpan.start(), insideString)) {
            return "\"" + sensitiveSpan.placeholder() + "\"";
        }

        return sensitiveSpan.placeholder();
    }

    private String toRestoredText(Matcher matcher, Map<String, String> values, boolean json) {
        String openingQuote = matcher.group(1);
        String closingQuote = matcher.group(3);

        String token = matcher.group(2)
            .replace("\\", "");

        String value = values.get(token);

        if (value == null) {
            return matcher.group();
        }

        if (!json) {
            return openingQuote + value + closingQuote;
        }

        if (!openingQuote.isEmpty() && !closingQuote.isEmpty() && isNumberToken(token)) {
            return value;
        }

        String escapedValue = objectMapper.writeValueAsString(value);

        return openingQuote + escapedValue.substring(1, escapedValue.length() - 1) + closingQuote;
    }

    private String unescape(String jsonText) {
        try {
            JsonNode jsonNode = objectReader.readTree("\"" + jsonText + "\"");

            return jsonNode.asString();
        } catch (JacksonException _) {
            return jsonText;
        }
    }

    private List<SensitiveSpan> withoutSecretTokens(String text, List<SensitiveSpan> sensitiveSpans) {
        if (secretTokenSession == null) {
            return sensitiveSpans;
        }

        List<int[]> tokenRanges = secretTokenSession.getTokenRanges(text);

        return sensitiveSpans.stream()
            .filter(
                sensitiveSpan -> tokenRanges.stream()
                    .noneMatch(range -> sensitiveSpan.start() >= range[0] && sensitiveSpan.end() <= range[1]))
            .toList();
    }
}
