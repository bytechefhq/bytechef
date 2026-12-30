/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.guardrails.exception.GuardrailsViolationException;
import com.bytechef.platform.ai.sensitivedata.RegexPiiDetector;
import com.bytechef.platform.ai.sensitivedata.RegexSecretDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataRedactor;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.SensitiveSpan;
import com.bytechef.platform.ai.sensitivedata.exception.SensitiveDataDetectionException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.beans.factory.ObjectProvider;
import reactor.core.publisher.Flux;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class GuardedChatModelTest {

    private static final String EMAIL = "jane.doe@example.com";
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\[PII_[A-Z0-9_]+_\\d+_[a-z0-9]{4}]");

    @Test
    void testProviderGetsTokensAndCallerGetsValues() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "I will write to " + token + ".");

        String reply = call(guard(recordingChatModel, false, false), new UserMessage("Write to " + EMAIL));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain(EMAIL)
            .containsPattern(TOKEN_PATTERN);
        assertThat(reply).isEqualTo("I will write to " + EMAIL + ".");
    }

    @Test
    void testEveryMessageTypeIsHidden() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("I found " + EMAIL)
            .properties(Map.of("signature", "abc"))
            .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "lookup", toJson(EMAIL))))
            .build();
        UserMessage userMessage = UserMessage.builder()
            .text("See the file")
            .media(
                Media.builder()
                    .mimeType(Media.Format.DOC_CSV)
                    .data(("email\n" + EMAIL).getBytes(StandardCharsets.UTF_8))
                    .name("contacts")
                    .build())
            .build();

        call(
            guard(recordingChatModel, false, false), new SystemMessage("Context: " + EMAIL), userMessage,
            assistantMessage, toolResponse(toJson(EMAIL)));

        List<Message> messages = recordingChatModel.getLastMessages();

        UserMessage hiddenUserMessage = (UserMessage) messages.get(1);
        AssistantMessage hiddenAssistantMessage = (AssistantMessage) messages.get(2);
        ToolResponseMessage hiddenToolResponseMessage = (ToolResponseMessage) messages.get(3);

        byte[] hiddenFile = (byte[]) hiddenUserMessage.getMedia()
            .getFirst()
            .getData();

        assertThat(
            List.of(
                Objects.requireNonNull(messages.getFirst()
                    .getText()),
                new String(hiddenFile, StandardCharsets.UTF_8),
                Objects.requireNonNull(hiddenAssistantMessage.getText()),
                hiddenAssistantMessage.getToolCalls()
                    .getFirst()
                    .arguments(),
                hiddenToolResponseMessage.getResponses()
                    .getFirst()
                    .responseData()))
                        .allSatisfy(
                            text -> assertThat(text).doesNotContain(EMAIL)
                                .containsPattern(TOKEN_PATTERN));

        assertThat(hiddenAssistantMessage.getMetadata()).containsEntry("signature", "abc");
        assertThat(hiddenAssistantMessage.getToolCalls()
            .getFirst()
            .id()).isEqualTo("1");

        assertThat(findTokens(recordingChatModel.getLastPromptText())).hasSize(1);
    }

    @Test
    void testValuesThatNeedTheirJsonKeyAreHidden() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        call(
            guard(recordingChatModel, false, false), new UserMessage("Look up the customer"),
            toolResponse("{\"ssn\":\"123456789\",\"phone\":38591234567,\"total\":12.50,\"active\":true}"));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain("123456789")
            .doesNotContain("38591234567")
            .contains("12.50")
            .contains("true");
    }

    @Test
    void testArrayItemsUseTheKeyOfTheArray() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        call(
            guard(recordingChatModel, false, false), new UserMessage("Look up the customer"),
            toolResponse("{\"ssn\":[\"123456789\"]}"));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain("123456789");
    }

    @Test
    void testValueNamedBySiblingFieldIsHidden() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        call(
            guard(recordingChatModel, false, false), new UserMessage("Look up the customer"),
            toolResponse("{\"fields\":[{\"label\":\"phone\",\"content\":\"38591234567\"}]}"));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain("38591234567");
    }

    @Test
    void testKnownValueStaysHiddenWithoutItsContext() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "find", "{\"id\":\"123456789\"}")))
            .build();

        call(
            guard(recordingChatModel, false, false), new SystemMessage("Reference 123456789"),
            new UserMessage("My SSN is 123456789"), assistantMessage, toolResponse("{\"id\":123456789}"));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain("123456789");
    }

    @Test
    void testLongerNumberThatContainsKnownValueIsUntouched() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        call(
            guard(recordingChatModel, false, false), new UserMessage("My SSN is 123456789"),
            toolResponse("{\"order\":\"A5123456789\"}"));

        assertThat(recordingChatModel.getLastPromptText()).contains("A5123456789");
    }

    @Test
    void testSecretsBecomeLabelsThatAreNotRestored() {
        String secret = "AKIAIOSFODNN7EXAMPLE";
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "Used [REDACTED_SECRET]");

        String reply = call(guard(recordingChatModel, false, false), new UserMessage("Use the key " + secret));

        assertThat(reply).isEqualTo("Used [REDACTED_SECRET]");
        assertThat(recordingChatModel.getLastPromptText()).doesNotContain(secret)
            .contains("[REDACTED_SECRET]");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"key\":\"[REDACTED_SECRET]\"}",
        "{\"headers\":[{\"Authorization\":\"Bearer [REDACTED_SECRET]\"}]}",
        "{\"body\":\"{\\\"key\\\":\\\"[REDACTED_SECRET]\\\"}\"}",
        "{\"url\":\"https://example.com?key=REDACTED_SECRET\"}",
        "{\"text\":\"[REDACTED\\\\_SECRET]\"}",
        "{\"url\":\"https://example.com?key=%5BREDACTED_SECRET%5D\"}",
        "{\"url\":\"https://example.com?key=%5BREDACTED%5FSECRET%5D\"}",
        "{\"key\":\"\\u005BREDACTED_SECRET\\u005D\"}"
    })
    void testToolInputWithAMaskedSecretIsRefused(String toolInput) {
        MeterRegistry meterRegistry = new SimpleMeterRegistry();

        WorkspaceGuardrailsImpl workspaceGuardrails = createWorkspaceGuardrails(meterRegistry);

        assertThat(workspaceGuardrails.checkToolInput(toolInput)).hasValueSatisfying(
            refusal -> assertThat(refusal).contains("secret")
                .doesNotContain("REDACTED"));

        double refusedToolCalls = meterRegistry.get("bytechef_ai_guardrails")
            .tag("event", "tool_call_refused")
            .counter()
            .count();

        assertThat(refusedToolCalls).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "{}", "{\"text\":\"The secret was redacted\"}", "{\"email\":\"[REDACTED_EMAIL_ADDRESS]\"}",
        "{\"column\":\"NOT_REDACTED_SECRETS\"}"
    })
    void testToolInputWithoutAMaskedSecretIsAccepted(String toolInput) {
        WorkspaceGuardrailsImpl workspaceGuardrails = createWorkspaceGuardrails(new SimpleMeterRegistry());

        assertThat(workspaceGuardrails.checkToolInput(toolInput)).isEmpty();
    }

    @Test
    void testToolInputIsAcceptedWhenSecretsAreNotHidden() {
        assertThat(isToolCallRefused(Set.of(SensitiveKind.PII), false)).isFalse();
        assertThat(isToolCallRefused(Set.of(SensitiveKind.PII), true)).isFalse();
        assertThat(isToolCallRefused(Set.of(), false)).isFalse();
        assertThat(isToolCallRefused(Set.of(), true)).isTrue();
        assertThat(isToolCallRefused(Set.of(SensitiveKind.SECRET), false)).isTrue();
    }

    @Test
    void testToolInputWithTheLabelThatTheProviderGotIsRefused() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");
        WorkspaceGuardrailsImpl workspaceGuardrails = createWorkspaceGuardrails(new SimpleMeterRegistry());

        call(workspaceGuardrails.guard(recordingChatModel, false), new UserMessage("AKIAIOSFODNN7EXAMPLE"));

        assertThat(workspaceGuardrails.checkToolInput(recordingChatModel.getLastPromptText())).isPresent();
    }

    private static boolean isToolCallRefused(Set<SensitiveKind> redactedKinds, boolean scanResponses) {
        WorkspaceGuardrailsImpl workspaceGuardrails = new WorkspaceGuardrailsImpl(
            new GuardrailsPolicy(redactedKinds, scanResponses, List.of("term"), List.of()), createRedactor(),
            createMetrics(), OBJECT_MAPPER);

        Optional<String> refusal = workspaceGuardrails.checkToolInput("{\"key\":\"[REDACTED_SECRET]\"}");

        return refusal.isPresent();
    }

    @Test
    void testToolArgumentsGetValuesBack() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(token -> "{\"to\":\"" + token + "\",\"cc\":[\"<" + token + ">\"]}");

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))));

        assertThat(getToolArguments(chatResponse)).isEqualTo(
            "{\"to\":\"" + EMAIL + "\",\"cc\":[\"<" + EMAIL + ">\"]}");
    }

    @Test
    void testNumberInToolArgumentsStaysNumber() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(token -> "{\"phone\":\"" + token + "\"}");

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.of(new UserMessage("Call them"), toolResponse("{\"phone\":38591234567}"))));

        assertThat(getToolArguments(chatResponse)).isEqualTo("{\"phone\":38591234567}");
    }

    @Test
    void testEscapedTokenInToolArgumentsIsRestored() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(
            token -> "{\"to\":\"" + token.replace("[", "\\\\[")
                .replace("_", "\\\\_") + "\"}");

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))));

        assertThat(getToolArguments(chatResponse)).isEqualTo("{\"to\":\"" + EMAIL + "\"}");
    }

    @Test
    void testChangedTokenInToolArgumentsFailsTheCall() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(token -> "{\"to\":\"" + token.replace("_1_", "_7_") + "\"}");

        ChatModel chatModel = guard(recordingChatModel, false, false);
        Prompt prompt = new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL)));

        assertThatThrownBy(() -> chatModel.call(prompt)).isInstanceOf(GuardrailsViolationException.class);

        recordingChatModel.setToolArguments(token -> "{\"to\":\"" + token);

        assertThatThrownBy(() -> chatModel.call(prompt)).isInstanceOf(GuardrailsViolationException.class);
    }

    @Test
    void testTokenThatLostItsShapeIsNoticed() {
        List<Function<String, String>> changes = List.of(
            token -> token.substring(0, token.lastIndexOf('_')) + "]",
            token -> token.substring(0, token.length() - 2) + "]",
            token -> token.toLowerCase(Locale.ROOT),
            token -> token.substring(1, token.length() - 1)
                .replace('_', '-'),
            token -> token.substring(0, token.length() - 2)
                .replace("_", "\\\\_"));

        for (Function<String, String> change : changes) {
            SimpleMeterRegistry simpleMeterRegistry = new SimpleMeterRegistry();
            RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "Sent to " + change.apply(token));

            ChatModel chatModel = createWorkspaceGuardrails(simpleMeterRegistry).guard(recordingChatModel, false);

            assertThat(call(chatModel, new UserMessage("Write to " + EMAIL))).doesNotContain(EMAIL);
            assertThat(countUnresolvedTokens(simpleMeterRegistry)).isEqualTo(1);

            stream(chatModel, "Write to " + EMAIL);

            assertThat(countUnresolvedTokens(simpleMeterRegistry)).isEqualTo(2);

            recordingChatModel.setToolArguments(token -> "{\"to\":\"" + change.apply(token) + "\"}");

            Prompt prompt = new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL)));

            assertThatThrownBy(() -> chatModel.call(prompt)).isInstanceOf(GuardrailsViolationException.class);
        }
    }

    @Test
    void testJsonTextWithoutTokensInToolArgumentsKeepsItsFormat() {
        String content = "{\n  \"a\": 1\n}\n";
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(
            token -> OBJECT_MAPPER.writeValueAsString(Map.of("to", token, "content", content)));

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))));

        assertThat(OBJECT_MAPPER.readValue(getToolArguments(chatResponse), Map.class)).isEqualTo(
            Map.of("to", EMAIL, "content", content));
    }

    @Test
    void testStreamWithAFinishReasonOnEveryChunkIsRestoredAndChecked() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(
            token -> "Sent to " + token + " and john.roe@example.com");

        recordingChatModel.setChunkFinishReason("STOP");

        assertThat(stream(guard(recordingChatModel, false, false), "Write to " + EMAIL)).isEqualTo(
            "Sent to " + EMAIL + " and john.roe@example.com");
        assertThat(stream(guard(recordingChatModel, true, false), "Write to " + EMAIL)).isEqualTo(
            "Sent to " + EMAIL + " and [REDACTED_EMAIL_ADDRESS]");
    }

    @Test
    void testFinishReasonOfAStreamFollowsAllOfItsText() {
        for (String chunkFinishReason : List.of("", "STOP")) {
            RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "Sent to " + token);

            recordingChatModel.setChunkFinishReason(chunkFinishReason);

            List<ChatResponse> chatResponses = guard(recordingChatModel, true, false).stream(
                new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))))
                .collectList()
                .block();

            List<ChatResponse> finishedChatResponses = Objects.requireNonNull(chatResponses)
                .stream()
                .filter(chatResponse -> "STOP".equals(getFinishReason(chatResponse)))
                .toList();

            assertThat(finishedChatResponses).containsExactly(chatResponses.getLast());
            assertThat(getText(chatResponses.getLast())).endsWith(EMAIL);
        }
    }

    @Test
    void testNameThatLooksLikeATokenIsAllowedBeforeAnEscapedCharacter() {
        String arguments = "{\"query\":\"SELECT pii_email_address_1\\nFROM customers\"}";
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "");

        recordingChatModel.setToolArguments(token -> arguments);

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.<Message>of(new UserMessage("Find " + EMAIL + " in the column pii_email_address_1"))));

        assertThat(getToolArguments(chatResponse)).isEqualTo(arguments);
    }

    @Test
    void testStreamedSecretLongerThanTheScanWindowIsHidden() {
        String key = "-----BEGIN PRIVATE KEY-----\n" + "MIIEvQIBADANBgkqhkiG9w0BAQEFAASC\n".repeat(50) +
            "-----END PRIVATE KEY-----";
        String token = "eyJhbGciOiJIUzI1NiJ9." + "eyJzdWIiOiIxMjM0NTY3ODkwIn0".repeat(50) + ".c2lnbmF0dXJl";

        for (String secret : List.of(key, token)) {
            RecordingChatModel recordingChatModel = new RecordingChatModel(_ -> "Use " + secret + " now");

            recordingChatModel.setChunkSize(40);

            assertThat(stream(guard(recordingChatModel, true, false), "Hello")).isEqualTo("Use [REDACTED_SECRET] now");
        }
    }

    @Test
    void testTokensOfAnotherSourceAreLeftAlone() {
        String foreignToken = "[PII_EMAIL_ADDRESS_1_zz_9]";
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> foreignToken + " and " + token);

        recordingChatModel.setToolArguments(token -> "{\"to\":\"" + foreignToken + "\"}");

        ChatResponse chatResponse = guard(recordingChatModel, false, false).call(
            new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL + " and " + foreignToken))));

        assertThat(getToolArguments(chatResponse)).isEqualTo("{\"to\":\"" + foreignToken + "\"}");
        assertThat(getText(chatResponse)).isEqualTo(foreignToken + " and " + EMAIL);
    }

    @Test
    void testFencedJsonReplyStaysValid() {
        SensitiveTextGuard sensitiveTextGuard = createSensitiveTextGuard(false);

        String token =
            sensitiveTextGuard.hide(List.of("mail " + EMAIL + " phone 38591234567", "{\"phone\":38591234567}"))
                .getFirst();

        List<String> tokens = findTokens(token);

        assertThat(
            sensitiveTextGuard.restore(
                "```json\n{\"mail\":\"" + tokens.get(0) + "\",\"phone\":\"" + tokens.get(1) + "\"}\n```", true))
                    .isEqualTo("```json\n{\"mail\":\"" + EMAIL + "\",\"phone\":38591234567}\n```");
    }

    @Test
    void testReplyScanLabelsNewValuesAndKeepsKnownOnes() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(
            token -> token + " and john.roe@example.com");

        assertThat(call(guard(recordingChatModel, true, false), new UserMessage("Write to " + EMAIL)))
            .isEqualTo(EMAIL + " and [REDACTED_EMAIL_ADDRESS]");
    }

    @Test
    void testReplyScanKeepsJsonValid() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(
            token -> "{\"phone\": 38591234567, \"mail\": \"john.roe@example.com\"}");

        assertThat(call(guard(recordingChatModel, true, true), new UserMessage("Extract")))
            .isEqualTo("{\"phone\": \"[REDACTED_PHONE_NUMBER]\", \"mail\": \"[REDACTED_EMAIL_ADDRESS]\"}");
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testStreamedTokenSplitAtEveryPositionIsRestored(boolean replyScanned) {
        for (int size = 1; size < 45; size++) {
            int chunkSize = size;

            for (boolean jsonResponse : new boolean[] {
                false, true
            }) {
                RecordingChatModel recordingChatModel = new RecordingChatModel(
                    token -> "{\"text\":\"[1] " + token + " \\\" x[2]\",\"to\":\"" + token + "\"} \\");

                recordingChatModel.setChunkSize(chunkSize);

                List<ChatResponse> chatResponses = guard(recordingChatModel, replyScanned, jsonResponse)
                    .stream(new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))))
                    .collectList()
                    .block();

                assertThat(Objects.requireNonNull(chatResponses)
                    .stream()
                    .map(GuardedChatModelTest::getText)
                    .collect(Collectors.joining()))
                        .as("chunk size %d, json %s", chunkSize, jsonResponse)
                        .isEqualTo("{\"text\":\"[1] " + EMAIL + " \\\" x[2]\",\"to\":\"" + EMAIL + "\"} \\");
            }
        }
    }

    @Test
    void testStreamedReplyScanFindsValueSplitOverChunks() {
        String padding = "lorem ipsum ".repeat(120);

        for (int size = 1; size < 60; size += 7) {
            RecordingChatModel recordingChatModel = new RecordingChatModel(
                token -> padding + "john.roe@example.com " + padding);

            recordingChatModel.setChunkSize(size);

            String text = guard(recordingChatModel, true, false)
                .stream(new Prompt(List.<Message>of(new UserMessage("Hello"))))
                .map(GuardedChatModelTest::getText)
                .collect(Collectors.joining())
                .block();

            assertThat(text).isEqualTo(padding + "[REDACTED_EMAIL_ADDRESS] " + padding);
        }
    }

    @Test
    void testStreamedTokenInsideALongScannedReplyIsRestored() {
        String padding = "lorem ipsum ".repeat(120);

        for (int size = 1; size < 60; size += 7) {
            for (boolean jsonResponse : new boolean[] {
                false, true
            }) {
                RecordingChatModel recordingChatModel = new RecordingChatModel(
                    token -> "{\"text\":\"" + padding + token + " " + padding + "\"}");

                recordingChatModel.setChunkSize(size);

                assertThat(stream(guard(recordingChatModel, true, jsonResponse), "Write to " + EMAIL)).isEqualTo(
                    "{\"text\":\"" + padding + EMAIL + " " + padding + "\"}");
            }
        }
    }

    @Test
    void testStreamWithoutFinishReasonLosesNoText() {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.stream(any(Prompt.class))).thenReturn(
            Flux.just("see ", "[x")
                .map(text -> new ChatResponse(List.of(new Generation(new AssistantMessage(text))))));

        for (boolean replyScanned : new boolean[] {
            false, true
        }) {
            assertThat(stream(guard(chatModel, replyScanned, false), "Write to " + EMAIL)).isEqualTo("see [x");
        }
    }

    @Test
    void testEverySubscriptionToAStreamGetsTheWholeReply() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "Sent to " + token);

        Flux<ChatResponse> chatResponses = guard(recordingChatModel, false, false).stream(
            new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))));

        Flux<String> texts = chatResponses.map(GuardedChatModelTest::getText);

        assertThat(texts.collect(Collectors.joining())
            .block()).isEqualTo("Sent to " + EMAIL);
        assertThat(texts.collect(Collectors.joining())
            .block()).isEqualTo("Sent to " + EMAIL);
    }

    @Test
    void testValueWithQuotesKeepsAJsonReplyValid() {
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "{\"name\":\"" + token + "\"}");

        WorkspaceGuardrailsImpl workspaceGuardrails = new WorkspaceGuardrailsImpl(
            createPolicy(false), SensitiveDataRedactor.strict(List.of(new QuotedNameDetector())), createMetrics(),
            OBJECT_MAPPER);

        ChatModel guardedChatModel = workspaceGuardrails.guard(recordingChatModel, true);

        String text = "Extract " + QuotedNameDetector.NAME;

        for (String reply : List.of(call(guardedChatModel, new UserMessage(text)), stream(guardedChatModel, text))) {
            assertThat(OBJECT_MAPPER.readValue(reply, Map.class)).isEqualTo(Map.of("name", QuotedNameDetector.NAME));
        }

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain(QuotedNameDetector.NAME);
    }

    @Test
    void testChangedTokenInAReplyStaysAndIsCounted() {
        SimpleMeterRegistry simpleMeterRegistry = new SimpleMeterRegistry();
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> token.replace("_1_", "_7_"));

        WorkspaceGuardrailsImpl workspaceGuardrails = createWorkspaceGuardrails(simpleMeterRegistry);

        String reply = call(workspaceGuardrails.guard(recordingChatModel, false), new UserMessage("Mail " + EMAIL));

        assertThat(reply).contains("_7_")
            .matches(TOKEN_PATTERN);
        assertThat(countUnresolvedTokens(simpleMeterRegistry)).isEqualTo(1);
    }

    @Test
    void testReplyMetadataIsLeftAlone() {
        ChatGenerationMetadata chatGenerationMetadata = ChatGenerationMetadata.builder()
            .finishReason("STOP")
            .build();
        ChatModel chatModel = mock(ChatModel.class);

        ChatResponse chatResponse = new ChatResponse(
            List.of(
                new Generation(
                    AssistantMessage.builder()
                        .content("ok")
                        .properties(Map.of("signature", "abc"))
                        .build(),
                    chatGenerationMetadata)),
            ChatResponseMetadata.builder()
                .id("response-1")
                .build());

        when(chatModel.call(any(Prompt.class))).thenReturn(chatResponse);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(chatResponse));

        ChatModel guardedChatModel = guard(chatModel, true, false);
        Prompt prompt = new Prompt("Hello");

        ChatResponse calledChatResponse = guardedChatModel.call(prompt);
        List<ChatResponse> streamedChatResponses = Objects.requireNonNull(
            guardedChatModel.stream(prompt)
                .collectList()
                .block());

        for (ChatResponse guardedChatResponse : List.of(calledChatResponse, streamedChatResponses.getFirst())) {
            AssistantMessage assistantMessage = getOutput(guardedChatResponse);

            assertThat(assistantMessage.getMetadata()).containsEntry("signature", "abc");
            assertThat(guardedChatResponse.getMetadata()).isSameAs(chatResponse.getMetadata());
        }

        for (ChatResponse guardedChatResponse : List.of(calledChatResponse, streamedChatResponses.getLast())) {
            Generation generation = Objects.requireNonNull(guardedChatResponse.getResult());

            assertThat(generation.getMetadata()).isSameAs(chatGenerationMetadata);
        }
    }

    @Test
    void testParallelCallsOnOneGuardGetTheirOwnValues() {
        WorkspaceGuardrailsImpl workspaceGuardrails = new WorkspaceGuardrailsImpl(
            createPolicy(false), createRedactor(), createMetrics(), OBJECT_MAPPER);

        List<String> emails = IntStream.range(0, 200)
            .mapToObj(index -> "person" + index + "@example.com")
            .toList();

        List<String> replies = emails.parallelStream()
            .map(
                email -> call(
                    workspaceGuardrails.guard(new RecordingChatModel(token -> "Sent to " + token), false),
                    new UserMessage("Write to " + email)))
            .toList();

        assertThat(replies).isEqualTo(
            emails.stream()
                .map(email -> "Sent to " + email)
                .toList());
    }

    @Test
    void testHeldTextComesOutBeforeStreamedToolCall() {
        ChatModel chatModel = mock(ChatModel.class);

        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            String token = findTokens(getText(invocation.<Prompt>getArgument(0)
                .getInstructions())).getFirst();

            AssistantMessage assistantMessage = AssistantMessage.builder()
                .content(null)
                .toolCalls(
                    List.of(new AssistantMessage.ToolCall("1", "function", "send", "{\"to\":\"" + token + "\"}")))
                .build();

            return Flux.just(
                new ChatResponse(List.of(new Generation(new AssistantMessage("Look at [this")))),
                new ChatResponse(List.of(new Generation(assistantMessage))));
        });

        List<ChatResponse> chatResponses = guard(chatModel, false, false)
            .stream(new Prompt(List.<Message>of(new UserMessage("Write to " + EMAIL))))
            .collectList()
            .block();

        assertThat(chatResponses).hasSize(2);
        assertThat(getText(chatResponses.get(0))).isEqualTo("Look at ");
        assertThat(getText(chatResponses.get(1))).isEqualTo("[this");
        assertThat(getToolArguments(chatResponses.get(1))).contains(EMAIL);
    }

    @Test
    void testLargeToolResultsAreCheckedInTime() {
        String row = "{\"name\":\"Customer\",\"email\":\"user%d@example.com\",\"total\":12.5,\"note\":\"lorem ipsum\"}";
        String json = IntStream.range(0, 12000)
            .mapToObj(row::formatted)
            .collect(Collectors.joining(",", "[", "]"));
        String text = "lorem ipsum dolor sit amet ".repeat(40000) + EMAIL;
        RecordingChatModel recordingChatModel = new RecordingChatModel(token -> "ok");

        assertThat(json.length()).isGreaterThan(1000000);

        call(guard(recordingChatModel, false, false), toolResponse(json), toolResponse(text));

        assertThat(recordingChatModel.getLastPromptText()).doesNotContain("@example.com");
    }

    @Test
    void testPromptThatTakesTooLongFails() {
        SensitiveTextGuard sensitiveTextGuard = new SensitiveTextGuard(
            createPolicy(false), createRedactor(), createMetrics(), OBJECT_MAPPER,
            Duration.ZERO, Set.of());

        assertThatThrownBy(() -> sensitiveTextGuard.hide(List.of("Hello")))
            .isInstanceOf(GuardrailsViolationException.class)
            .hasMessageContaining("too large");
    }

    @Test
    void testAllTextsOfAPromptShareOneTimeBudget() {
        SensitiveTextGuard sensitiveTextGuard = new SensitiveTextGuard(
            createPolicy(false), SensitiveDataRedactor.strict(List.of(new SlowDetector())), createMetrics(),
            OBJECT_MAPPER, Duration.ofMillis(300), Set.of());

        List<String> texts = IntStream.range(0, 20)
            .mapToObj(index -> "Text " + index)
            .toList();

        assertThatThrownBy(() -> sensitiveTextGuard.hide(texts)).isInstanceOf(GuardrailsViolationException.class);
    }

    @Test
    void testMemoryGetsLabelsInsteadOfTokens() {
        WorkspaceGuardrailsImpl workspaceGuardrails = new WorkspaceGuardrailsImpl(
            createPolicy(false), createRedactor(), createMetrics(), OBJECT_MAPPER);

        AssistantMessage assistantMessage = AssistantMessage.builder()
            .content("")
            .toolCalls(List.of(new AssistantMessage.ToolCall("1", "function", "send", toJson(EMAIL))))
            .build();

        List<Message> messages = workspaceGuardrails.redactForMemory(
            List.of(new UserMessage("Mail " + EMAIL), assistantMessage, new UserMessage("Hello")));

        AssistantMessage redactedAssistantMessage = (AssistantMessage) messages.get(1);

        assertThat(workspaceGuardrails.isMemoryRedacted()).isTrue();
        assertThat(messages).extracting(Message::getText)
            .containsExactly("Mail [REDACTED_EMAIL_ADDRESS]", "", "Hello");
        assertThat(redactedAssistantMessage.getToolCalls()
            .getFirst()
            .arguments()).isEqualTo(toJson("[REDACTED_EMAIL_ADDRESS]"));
    }

    @Test
    void testFailingDetectorStopsTheCall() {
        ChatModel chatModel = mock(ChatModel.class);
        SensitiveDataRedactor sensitiveDataRedactor = SensitiveDataRedactor.strict(List.of(new FailingDetector()));

        ChatModel guardedChatModel = new WorkspaceGuardrailsImpl(
            createPolicy(false), sensitiveDataRedactor, createMetrics(), OBJECT_MAPPER)
                .guard(chatModel, false);

        assertThatThrownBy(() -> guardedChatModel.call(new Prompt("Hello")))
            .isInstanceOf(GuardrailsViolationException.class)
            .hasCauseInstanceOf(SensitiveDataDetectionException.class);
        verifyNoInteractions(chatModel);
    }

    private static String call(ChatModel chatModel, Message... messages) {
        return getText(chatModel.call(new Prompt(List.of(messages))));
    }

    private static double countUnresolvedTokens(MeterRegistry meterRegistry) {
        return meterRegistry.get("bytechef_ai_guardrails")
            .tag("event", "token_unresolved")
            .counter()
            .count();
    }

    private static WorkspaceGuardrailsImpl createWorkspaceGuardrails(MeterRegistry meterRegistry) {
        ObjectProvider<MeterRegistry> meterRegistryProvider = mock(ObjectProvider.class);

        when(meterRegistryProvider.getIfAvailable()).thenReturn(meterRegistry);

        return new WorkspaceGuardrailsImpl(
            createPolicy(false), createRedactor(), new GuardrailsMetrics(meterRegistryProvider), OBJECT_MAPPER);
    }

    private static GuardrailsMetrics createMetrics() {
        return new GuardrailsMetrics(mock(ObjectProvider.class));
    }

    private static GuardrailsPolicy createPolicy(boolean replyScanned) {
        return new GuardrailsPolicy(
            Set.of(SensitiveKind.PII, SensitiveKind.SECRET), replyScanned, List.of(), List.of());
    }

    private static SensitiveDataRedactor createRedactor() {
        return SensitiveDataRedactor.strict(List.of(new RegexPiiDetector(), new RegexSecretDetector()))
            .withOverlapRemaindersRedacted();
    }

    private static SensitiveTextGuard createSensitiveTextGuard(boolean replyScanned) {
        return new SensitiveTextGuard(
            createPolicy(replyScanned), createRedactor(), createMetrics(), OBJECT_MAPPER,
            SensitiveTextGuard.DEFAULT_PROMPT_TIMEOUT, Set.of());
    }

    private static List<String> findTokens(String text) {
        Matcher matcher = TOKEN_PATTERN.matcher(text);

        return matcher.results()
            .map(matchResult -> matchResult.group())
            .distinct()
            .toList();
    }

    private static AssistantMessage getOutput(ChatResponse chatResponse) {
        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        return generation.getOutput();
    }

    private static String getFinishReason(ChatResponse chatResponse) {
        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        ChatGenerationMetadata chatGenerationMetadata = generation.getMetadata();

        return chatGenerationMetadata.getFinishReason();
    }

    private static String getText(ChatResponse chatResponse) {
        AssistantMessage assistantMessage = getOutput(chatResponse);

        String text = assistantMessage.getText();

        return text == null ? "" : text;
    }

    private static String getText(List<Message> messages) {
        StringBuilder sb = new StringBuilder();

        for (Message message : messages) {
            GuardedChatModel.mapTexts(message, text -> {
                sb.append(text)
                    .append('\n');

                return text;
            });
        }

        return sb.toString();
    }

    private static String getToolArguments(ChatResponse chatResponse) {
        return getOutput(chatResponse).getToolCalls()
            .getFirst()
            .arguments();
    }

    private static ChatModel guard(ChatModel chatModel, boolean replyScanned, boolean jsonResponse) {
        WorkspaceGuardrailsImpl workspaceGuardrails = new WorkspaceGuardrailsImpl(
            createPolicy(replyScanned), createRedactor(), createMetrics(), OBJECT_MAPPER);

        return workspaceGuardrails.guard(chatModel, jsonResponse);
    }

    private static String stream(ChatModel chatModel, String text) {
        return Objects.requireNonNull(
            chatModel.stream(new Prompt(List.<Message>of(new UserMessage(text))))
                .map(GuardedChatModelTest::getText)
                .collect(Collectors.joining())
                .block());
    }

    private static String toJson(String email) {
        return "{\"email\":\"" + email + "\"}";
    }

    private static ToolResponseMessage toolResponse(String responseData) {
        return ToolResponseMessage.builder()
            .responses(List.of(new ToolResponseMessage.ToolResponse("1", "lookup", responseData)))
            .build();
    }

    private static final class FailingDetector
        implements SensitiveDataDetector {

        @Override
        public List<SensitiveSpan> detect(String text) {

            throw new IllegalStateException("broken");
        }

        @Override
        public String name() {
            return "failing";
        }
    }

    private static final class QuotedNameDetector implements SensitiveDataDetector {

        private static final String NAME = "Jane \"JD\" Doe\\Roe";

        @Override
        public List<SensitiveSpan> detect(String text) {
            int start = text.indexOf(NAME);

            return start < 0 ? List.of()
                : List.of(new SensitiveSpan(SensitiveKind.PII, "PERSON", start, start + NAME.length(), 1));
        }

        @Override
        public String name() {
            return "quoted-name";
        }
    }

    private static final class SlowDetector implements SensitiveDataDetector {

        @Override
        public List<SensitiveSpan> detect(String text) {
            LockSupport.parkNanos(Duration.ofMillis(50)
                .toNanos());

            return List.of();
        }

        @Override
        public String name() {
            return "slow";
        }
    }

    private static final class RecordingChatModel implements ChatModel {

        private ChatGenerationMetadata chunkMetadata = ChatGenerationMetadata.NULL;
        private int chunkSize = 1;
        private List<Message> lastMessages = List.of();
        private final Function<String, String> replyFunction;
        private Function<String, String> toolArgumentsFunction;

        private RecordingChatModel(Function<String, String> replyFunction) {
            this.replyFunction = replyFunction;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            String token = record(prompt);
            AssistantMessage.Builder<?> builder = AssistantMessage.builder()
                .content(replyFunction.apply(token));

            if (toolArgumentsFunction != null) {
                builder.toolCalls(
                    List.of(
                        new AssistantMessage.ToolCall("1", "function", "send", toolArgumentsFunction.apply(token))));
            }

            return new ChatResponse(List.of(new Generation(builder.build())));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            String reply = replyFunction.apply(record(prompt));
            List<ChatResponse> chatResponses = new ArrayList<>();

            for (int index = 0; index < reply.length(); index += chunkSize) {
                String chunk = reply.substring(index, Math.min(reply.length(), index + chunkSize));

                chatResponses
                    .add(new ChatResponse(List.of(new Generation(new AssistantMessage(chunk), chunkMetadata))));
            }

            chatResponses.add(
                new ChatResponse(
                    List.of(
                        new Generation(
                            new AssistantMessage(""), ChatGenerationMetadata.builder()
                                .finishReason("STOP")
                                .build()))));

            return Flux.fromIterable(chatResponses);
        }

        private List<Message> getLastMessages() {
            return lastMessages;
        }

        private String getLastPromptText() {
            return getText(lastMessages);
        }

        private String record(Prompt prompt) {
            lastMessages = prompt.getInstructions();

            List<String> tokens = findTokens(getLastPromptText());

            return tokens.isEmpty() ? "" : tokens.getFirst();
        }

        private void setChunkFinishReason(String finishReason) {
            this.chunkMetadata = ChatGenerationMetadata.builder()
                .finishReason(finishReason)
                .build();
        }

        private void setChunkSize(int chunkSize) {
            this.chunkSize = chunkSize;
        }

        private void setToolArguments(Function<String, String> toolArgumentsFunction) {
            this.toolArgumentsFunction = toolArgumentsFunction;
        }
    }
}
