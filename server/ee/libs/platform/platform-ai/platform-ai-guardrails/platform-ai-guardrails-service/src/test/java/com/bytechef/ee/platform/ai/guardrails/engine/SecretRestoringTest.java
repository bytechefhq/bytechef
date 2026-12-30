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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.RunGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SecretRestoringTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET_BODY = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASC";
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[a-z0-9]{8}]");
    private static final long WORKSPACE_ID = 7L;

    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService = mock(
        WorkspaceGuardrailsSettingsService.class);

    private WorkspaceGuardrailsProviderImpl workspaceGuardrailsProvider;

    @BeforeEach
    void beforeEach() {
        JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(JobPrincipalWorkspaceAccessor.class);

        workspaceGuardrailsProvider = new WorkspaceGuardrailsProviderImpl(
            new ApplicationProperties(), mock(ObjectProvider.class), new GuardrailsMetrics(mock(ObjectProvider.class)),
            jobPrincipalWorkspaceAccessor, new JobPrincipalWorkspaceResolver(jobPrincipalWorkspaceAccessor),
            OBJECT_MAPPER, workspaceGuardrailsSettingsService);

        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(true, true, false, List.of(), BlockingMode.BLOCK)));
    }

    @ParameterizedTest
    @EnumSource(value = AiUsageSource.class, names = {
        "AI_HUB", "COPILOT"
    })
    void testToolThatSavesADefinitionGetsTheRealSecret(AiUsageSource aiUsageSource) {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(aiUsageSource);

        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        String arguments = call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        assertThat(toolCallingChatModel.prompts).singleElement()
            .asString()
            .doesNotContain(SECRET)
            .containsPattern(TOKEN_PATTERN);
        assertThat(arguments).doesNotContain(SECRET)
            .containsPattern(TOKEN_PATTERN);

        String restoredArguments = workspaceGuardrails.restoreSecrets("updateWorkflow", arguments);

        assertThat(restoredArguments).isEqualTo("{\"definition\":\"" + SECRET + "\"}");
        assertThat(workspaceGuardrails.checkToolInput(restoredArguments)).isEmpty();
        assertThat(workspaceGuardrails.hideSecrets("updateWorkflow", restoredArguments)).isEqualTo(arguments);
        assertThat(workspaceGuardrails.hideSecrets("updateWorkflow", "Cannot save x" + SECRET + "x"))
            .doesNotContain(SECRET);
    }

    @Test
    void testSecretInsideANestedDefinitionIsRestoredAsValidJson() {
        String privateKey =
            "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEFAASC\n-----END PRIVATE KEY-----";
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.COPILOT);

        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("createProjectWorkflow");

        toolCallingChatModel.nested = true;

        String arguments = call(workspaceGuardrails, toolCallingChatModel, "Use this key:\n" + privateKey);

        assertThat(toolCallingChatModel.prompts.getFirst()).doesNotContain("MIIEvQIBADANBgkqhkiG9w0BAQEFAASC");

        JsonNode argumentsJsonNode = OBJECT_MAPPER.readTree(
            workspaceGuardrails.restoreSecrets("createProjectWorkflow", arguments));

        JsonNode definitionJsonNode = argumentsJsonNode.get("definition");

        JsonNode workflowJsonNode = OBJECT_MAPPER.readTree(definitionJsonNode.asString());

        JsonNode keyJsonNode = workflowJsonNode.get("key");

        assertThat(keyJsonNode.asString()).isEqualTo(privateKey);
    }

    @ParameterizedTest
    @EnumSource(value = AiUsageSource.class, names = {
        "AI_HUB", "COPILOT"
    })
    void testOtherToolKeepsTheHiddenSecretAndIsRefused(AiUsageSource aiUsageSource) {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(aiUsageSource);

        String arguments = call(
            workspaceGuardrails, new ToolCallingChatModel("httpClient_get"), "Use the key " + SECRET);

        assertThat(arguments).doesNotContain(SECRET)
            .containsPattern(TOKEN_PATTERN);
        assertThat(workspaceGuardrails.restoreSecrets("httpClient_get", arguments)).isEqualTo(arguments);
        assertThat(workspaceGuardrails.checkToolInput(arguments)).isPresent();
    }

    @Test
    void testToolThatSavesADefinitionGetsNoSecretInAnAgentOfAWorkflow() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.OTHER);

        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        String arguments = call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        assertThat(toolCallingChatModel.prompts.getFirst()).contains("[REDACTED_SECRET]");
        assertThat(arguments).isEqualTo("{\"definition\":\"[REDACTED_SECRET]\"}");
        assertThat(workspaceGuardrails.restoreSecrets("updateWorkflow", arguments)).isEqualTo(arguments);
        assertThat(workspaceGuardrails.checkToolInput(arguments)).isPresent();
    }

    @Test
    void testOnlyAToolThatTheServerRegisteredGetsTheRealSecret() {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("updateWorkflow")
                .description("Saves")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(any())).thenReturn("saved");

        ChatModel chatModel = CatalogGuardedChatModel.of(
            new ToolCallingChatModel("updateWorkflow"), List.of(workspaceGuardrailsProvider));
        AiUsageContext aiUsageContext = createContext(AiUsageSource.COPILOT);

        AiUsageContextHolder.runWith(aiUsageContext, () -> {
            AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt("Use the key " + SECRET)));

            List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

            AssistantMessage.ToolCall toolCall = toolCalls.getFirst();

            assertThat(callGuarded(toolCallback, toolCall.arguments())).contains("The tool was not run");
            verify(toolCallback, never()).call(any());

            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThat(callGuarded(serverToolCallback, toolCall.arguments())).isEqualTo("saved");
            verify(toolCallback).call("{\"definition\":\"" + SECRET + "\"}");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEFAASC\n-----END PRIVATE KEY-----",
        "aws_secret=\"MIIEvQIBADANBgkqhkiG9w0BAQEFAASCabcd1234\""
    })
    void testSecretWithEscapedCharactersIsHiddenInResultsAndErrors(String secret) {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.COPILOT);

        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        toolCallingChatModel.nested = true;

        String restoredArguments = workspaceGuardrails.restoreSecrets(
            "updateWorkflow", call(workspaceGuardrails, toolCallingChatModel, "Use " + secret));

        JsonNode argumentsJsonNode = OBJECT_MAPPER.readTree(restoredArguments);

        JsonNode definitionJsonNode = argumentsJsonNode.get("definition");

        String definition = definitionJsonNode.asString();

        String unicodeEscapedDefinition = definition.replace("-", "\\u002d")
            .replace("=", "\\u003d");
        String nestedResult = OBJECT_MAPPER.writeValueAsString(Map.of("definition", definition));

        assertThat(restoredArguments).contains(SECRET_BODY);
        assertThat(
            List.of(
                "Cannot save " + secret, "Cannot save " + definition, "Cannot save " + restoredArguments,
                "Cannot save " + OBJECT_MAPPER.writeValueAsString(Map.of("result", nestedResult)), definition,
                restoredArguments, OBJECT_MAPPER.writeValueAsString(Map.of("result", nestedResult)),
                OBJECT_MAPPER.writeValueAsString(Map.of("definition", unicodeEscapedDefinition))))
                    .allSatisfy(
                        text -> assertThat(workspaceGuardrails.hideSecrets("updateWorkflow", text))
                            .doesNotContain(SECRET_BODY)
                            .containsPattern(TOKEN_PATTERN));
    }

    @Test
    void testSecretInACauseOfASuppressedExceptionIsHidden() {
        IllegalStateException causeException = new IllegalStateException("Cannot write " + SECRET);
        IllegalStateException suppressedException = new IllegalStateException("Cannot close", causeException);
        IllegalStateException exception = new IllegalStateException("Cannot save");

        exception.addSuppressed(suppressedException);
        causeException.initCause(exception);

        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("updateWorkflow")
                .description("Saves")
                .inputSchema("{}")
                .build());
        when(toolCallback.call(any())).thenThrow(exception);

        ChatModel chatModel = CatalogGuardedChatModel.of(
            new ToolCallingChatModel("updateWorkflow"), List.of(workspaceGuardrailsProvider));

        AiUsageContextHolder.runWith(createContext(AiUsageSource.COPILOT), () -> {
            AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt("Use the key " + SECRET)));

            List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

            AssistantMessage.ToolCall toolCall = toolCalls.getFirst();

            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThatThrownBy(() -> callGuarded(serverToolCallback, toolCall.arguments()))
                .hasMessage("Cannot save")
                .hasNoCause()
                .hasNoSuppressedExceptions();
        });
    }

    @Test
    void testReplyNeverGetsTheRealSecret() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);

        ChatModel chatModel = workspaceGuardrails.guard(new ToolCallingChatModel("updateWorkflow"), false);

        AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt("Use the key " + SECRET)));

        assertThat(assistantMessage.getText()).doesNotContain(SECRET)
            .containsPattern(TOKEN_PATTERN);

        ChatResponse streamedChatResponse = chatModel.stream(new Prompt("Use the key " + SECRET))
            .blockLast();

        AssistantMessage streamedAssistantMessage = getOutput(Objects.requireNonNull(streamedChatResponse));

        assertThat(String.valueOf(streamedAssistantMessage.getText())).doesNotContain(SECRET);
    }

    @Test
    void testStreamedLabelSplitAtEveryPositionStaysWhole() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        String token = findToken(toolCallingChatModel.prompts.getFirst());

        String reply = "The key " + token + " is saved.";

        for (int position = 1; position < reply.length(); position++) {
            List<ChatResponse> chunks = List.of(
                createChunk(reply.substring(0, position)), createChunk(reply.substring(position)));

            ChatModel chatModel = mock(ChatModel.class);

            when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromIterable(chunks));

            ChatModel guardedChatModel = workspaceGuardrails.guard(chatModel, false);

            List<ChatResponse> chatResponses = Objects.requireNonNull(
                guardedChatModel.stream(new Prompt("Use the key " + SECRET))
                    .collectList()
                    .block());

            String streamedReply = chatResponses.stream()
                .map(chatResponse -> String.valueOf(getOutput(chatResponse).getText()))
                .collect(Collectors.joining());

            assertThat(streamedReply).as("split at %s", position)
                .isEqualTo(reply);
        }
    }

    @Test
    void testTokenOfAnotherRunIsNotRestored() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        WorkspaceGuardrails otherWorkspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        String token = findToken(toolCallingChatModel.prompts.getFirst());

        String arguments = call(otherWorkspaceGuardrails, new ToolCallingChatModel("updateWorkflow"), token);

        String restoredArguments = otherWorkspaceGuardrails.restoreSecrets("updateWorkflow", arguments);

        assertThat(restoredArguments).doesNotContain(SECRET);
        assertThat(otherWorkspaceGuardrails.checkToolInput(restoredArguments)).isPresent();
    }

    @Test
    void testMemoryGetsALabelInsteadOfAToken() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        String token = findToken(toolCallingChatModel.prompts.getFirst());

        assertThat(workspaceGuardrails.redactForMemory(List.of(new UserMessage(token + " " + SECRET))))
            .singleElement()
            .extracting(message -> message.getText())
            .isEqualTo("[REDACTED_SECRET] [REDACTED_SECRET]");
    }

    @Test
    void testEarlierBlockedTermIsMaskedInsteadOfStoppingTheRun() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID)).thenReturn(
            Optional.of(
                new WorkspaceGuardrailsSettings(false, false, false, List.of("falcon"), BlockingMode.BLOCK)));

        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);

        assertThat(workspaceGuardrails.maskUserMessages(List.of(new UserMessage("About Falcon"))))
            .singleElement()
            .extracting(message -> message.getText())
            .isEqualTo("About [BLOCKED]");
    }

    @ParameterizedTest
    @CsvSource({
        "AI_HUB,buildWorkflow", "AI_HUB,importWorkflow", "AI_HUB,buildCodeWorkflow", "AI_HUB,buildCustomComponent",
        "COPILOT,buildWorkflow", "COPILOT,importWorkflow", "COPILOT,buildCodeWorkflow", "COPILOT,buildCustomComponent"
    })
    void testHelperGetsOnlyTheLabelAndItsResultHidesTheSecret(AiUsageSource aiUsageSource, String toolName) {
        ToolCallback toolCallback = createToolCallback(toolName);

        when(toolCallback.call(any())).thenReturn("Built with " + SECRET);

        runInGuardedRun(aiUsageSource, toolName, arguments -> {
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThat(callGuarded(serverToolCallback, arguments)).isEqualTo("Built with " + findToken(arguments));
            assertThat(arguments).doesNotContain(SECRET)
                .containsPattern(TOKEN_PATTERN);
            verify(toolCallback).call(arguments);
        });
    }

    @Test
    void testErrorOfAHelperHidesTheSecret() {
        ToolCallback toolCallback = createToolCallback("buildWorkflow");

        when(toolCallback.call(any())).thenThrow(new IllegalStateException("Cannot build with " + SECRET));

        runInGuardedRun(AiUsageSource.AI_HUB, "buildWorkflow", arguments -> {
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThatThrownBy(() -> callGuarded(serverToolCallback, arguments))
                .hasMessage("Cannot build with " + findToken(arguments));
        });
    }

    @Test
    void testToolOfAUserWithTheNameOfAHelperIsRefused() {
        ToolCallback toolCallback = createToolCallback("buildWorkflow");

        runInGuardedRun(AiUsageSource.AI_HUB, "buildWorkflow", arguments -> {
            assertThat(callGuarded(toolCallback, arguments)).contains("The tool was not run");
            verify(toolCallback, never()).call(any());
        });
    }

    @Test
    void testHelperIsRefusedInAnAgentOfAWorkflow() {
        ToolCallback toolCallback = createToolCallback("buildWorkflow");

        runInGuardedRun(AiUsageSource.OTHER, "buildWorkflow", arguments -> {
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThat(callGuarded(serverToolCallback, arguments)).contains("The tool was not run");
            verify(toolCallback, never()).call(any());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "authorSkill", "buildAiAgent", "configureMcpServer", "debugWorkflowExecution", "explainCodeWorkflow",
        "explainCustomComponent", "generateApiConnectorSpecification"
    })
    void testOtherHelperWithALabelIsRefused(String toolName) {
        ToolCallback toolCallback = createToolCallback(toolName);

        runInGuardedRun(AiUsageSource.AI_HUB, toolName, arguments -> {
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());

            assertThat(callGuarded(serverToolCallback, arguments)).contains("The tool was not run");
            verify(toolCallback, never()).call(any());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "[REDACTED_SECRET]", "[REDACTED_SECRET_1_0a1b2c3d]", "[REDACTED_SECRET_9_%s]",
        "[REDACTED\\\\_SECRET\\\\_1\\\\_%s]",
        "%%5BREDACTED%%5FSECRET%%5F1%%5F%s%%5D", "\\u005BREDACTED_SECRET_1_%s\\u005D"
    })
    void testLabelThatIsUnknownInTheRunIsRefusedBeforeTheHelperRuns(String label) {
        ToolCallback toolCallback = createToolCallback("buildWorkflow");

        runInGuardedRun(AiUsageSource.AI_HUB, "buildWorkflow", arguments -> {
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());
            String token = findToken(arguments);

            String sessionId = token.substring(token.lastIndexOf('_') + 1, token.length() - 1);

            String unknownLabel = label.formatted(sessionId);

            for (String text : List.of(unknownLabel, token + unknownLabel, unknownLabel + " " + token)) {
                assertThat(callGuarded(serverToolCallback, "{\"request\":\"" + text + "\"}"))
                    .contains("The tool was not run", "Do not report success")
                    .doesNotContain("Leave the secret out");
            }

            verify(toolCallback, never()).call(any());
        });
    }

    @Test
    void testLabelOfAChatIsNotResolvedInAnotherWorkspaceWithTheSamePolicy() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID + 1)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(true, true, false, List.of(), BlockingMode.BLOCK)));

        ToolCallback toolCallback = createToolCallback("updateWorkflow");

        when(toolCallback.call(any())).thenReturn("saved");

        runInGuardedRun(AiUsageSource.AI_HUB, "updateWorkflow", arguments -> {
            AiUsageContext aiUsageContext = Objects.requireNonNull(AiUsageContextHolder.fetchCurrent());
            ToolCallback serverToolCallback = RunGuardrails.toServerToolCallback(
                toolCallback, UnaryOperator.identity());
            ChatModel helperChatModel = CatalogGuardedChatModel.of(
                new ToolCallingChatModel("updateWorkflow"), List.of(workspaceGuardrailsProvider));

            AiUsageContextHolder.runWith(aiUsageContext.inWorkspace(WORKSPACE_ID + 1), () -> {
                helperChatModel.call(new Prompt("Build it"));

                assertThat(callGuarded(serverToolCallback, arguments)).contains("The tool was not run");
            });

            verify(toolCallback, never()).call(any());
        });
    }

    @Test
    void testToolThatSavesADefinitionIsRefusedWithAnUnknownLabel() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);

        assertThat(
            workspaceGuardrails.checkServerToolInput(
                "updateWorkflow", "{\"definition\":\"[REDACTED_SECRET_1_0a1b2c3d]\"}"))
                    .hasValueSatisfying(refusal -> assertThat(refusal).contains("Do not report success"));
    }

    @Test
    void testForwardedTextGetsLabelsThatTheRunResolvesAndKeepsPersonalData() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);

        String labelledText = workspaceGuardrails.labelSecrets("Write to ana@example.com with " + SECRET);

        String token = findToken(labelledText);

        assertThat(labelledText).isEqualTo("Write to ana@example.com with " + token);
        assertThat(workspaceGuardrails.checkServerToolInput("buildWorkflow", labelledText)).isEmpty();
        assertThat(
            workspaceGuardrails.restoreSecrets("updateWorkflow", "{\"definition\":\"" + token + "\"}"))
                .isEqualTo("{\"definition\":\"" + SECRET + "\"}");
        assertThat(workspaceGuardrails.restoreSecrets("buildWorkflow", labelledText)).isEqualTo(labelledText);
    }

    @Test
    void testForwardedTextKeepsASecretThatThePolicyDoesNotHide() {
        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(true, false, false, List.of(), BlockingMode.BLOCK)));

        String text = "Write to ana@example.com with " + SECRET;

        assertThat(getWorkspaceGuardrails(AiUsageSource.AI_HUB).labelSecrets(text)).isEqualTo(text);
    }

    private static String call(
        WorkspaceGuardrails workspaceGuardrails, ToolCallingChatModel toolCallingChatModel, String text) {

        ChatModel chatModel = workspaceGuardrails.guard(toolCallingChatModel, false);

        AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt(text)));

        List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

        AssistantMessage.ToolCall toolCall = toolCalls.getFirst();

        return toolCall.arguments();
    }

    private static ChatResponse createChunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    private static String callGuarded(ToolCallback toolCallback, String arguments) {
        Prompt prompt = RunGuardrails.guardToolCallbacks(
            new Prompt(
                "Hello", ToolCallingChatOptions.builder()
                    .toolCallbacks(toolCallback)
                    .build()));

        ToolCallingChatOptions toolCallingChatOptions = (ToolCallingChatOptions) Objects.requireNonNull(
            prompt.getOptions());

        List<ToolCallback> toolCallbacks = Objects.requireNonNull(toolCallingChatOptions.getToolCallbacks());

        ToolCallback guardedToolCallback = toolCallbacks.getFirst();

        return guardedToolCallback.call(arguments);
    }

    private static ToolCallback createToolCallback(String toolName) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(toolName)
                .description(toolName)
                .inputSchema("{}")
                .build());

        return toolCallback;
    }

    private void runInGuardedRun(AiUsageSource aiUsageSource, String toolName, Consumer<String> argumentsConsumer) {
        ChatModel chatModel = CatalogGuardedChatModel.of(
            new ToolCallingChatModel(toolName), List.of(workspaceGuardrailsProvider));

        AiUsageContextHolder.runWith(createContext(aiUsageSource), () -> {
            AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt("Use the key " + SECRET)));

            List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

            AssistantMessage.ToolCall toolCall = toolCalls.getFirst();

            argumentsConsumer.accept(toolCall.arguments());
        });
    }

    private static AiUsageContext createContext(AiUsageSource aiUsageSource) {
        AiUsageContext.Builder builder = AiUsageContext.builder(aiUsageSource);

        return builder.workspaceId(WORKSPACE_ID)
            .build();
    }

    private static String findToken(String text) {
        Matcher matcher = TOKEN_PATTERN.matcher(text);

        return matcher.find() ? matcher.group() : "[REDACTED_SECRET]";
    }

    private static AssistantMessage getOutput(ChatResponse chatResponse) {
        Generation generation = Objects.requireNonNull(chatResponse.getResult());

        return generation.getOutput();
    }

    private WorkspaceGuardrails getWorkspaceGuardrails(AiUsageSource aiUsageSource) {
        return workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(createContext(aiUsageSource)))
            .orElseThrow();
    }

    private static final class ToolCallingChatModel implements ChatModel {

        private boolean nested;
        private final List<String> prompts = new ArrayList<>();
        private final String toolName;

        private ToolCallingChatModel(String toolName) {
            this.toolName = toolName;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            String text = prompt.getContents();

            prompts.add(text);

            String token = findToken(text);

            String definition = nested ? OBJECT_MAPPER.writeValueAsString(Map.of("key", token)) : token;

            AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("Saved " + token)
                .toolCalls(
                    List.of(
                        new AssistantMessage.ToolCall(
                            "1", "function", toolName,
                            OBJECT_MAPPER.writeValueAsString(Map.of("definition", definition)))))
                .build();

            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }

        @Override
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.defer(() -> Flux.just(call(prompt)));
        }
    }
}
