/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.service.WorkspaceGuardrailsSettingsService;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceAccessor;
import com.bytechef.ee.platform.job.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.ai.guardrails.GuardrailsTarget;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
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
class SecretRestoringTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";
    private static final Pattern TOKEN_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[a-z0-9]{8}]");
    private static final long WORKSPACE_ID = 7L;

    private final WorkspaceGuardrailsSettingsService workspaceGuardrailsSettingsService = mock(
        WorkspaceGuardrailsSettingsService.class);

    private WorkspaceGuardrailsProviderImpl workspaceGuardrailsProvider;

    @BeforeEach
    void beforeEach() {
        JobPrincipalWorkspaceAccessor jobPrincipalWorkspaceAccessor = mock(JobPrincipalWorkspaceAccessor.class);

        workspaceGuardrailsProvider = new WorkspaceGuardrailsProviderImpl(
            new ApplicationProperties(), new GuardrailsMetrics(mock(ObjectProvider.class)),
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
        assertThat(arguments).isEqualTo("{\"definition\":\"" + SECRET + "\"}");
        assertThat(workspaceGuardrails.checkToolInput(arguments)).isEmpty();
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

        JsonNode argumentsJsonNode = OBJECT_MAPPER.readTree(arguments);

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
        assertThat(workspaceGuardrails.checkToolInput(arguments)).isPresent();
    }

    @Test
    void testToolThatSavesADefinitionGetsNoSecretInAnAgentOfAWorkflow() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.OTHER);

        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        String arguments = call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        assertThat(toolCallingChatModel.prompts.getFirst()).contains("[REDACTED_SECRET]");
        assertThat(arguments).isEqualTo("{\"definition\":\"[REDACTED_SECRET]\"}");
        assertThat(workspaceGuardrails.checkToolInput(arguments)).isPresent();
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
    void testTokenOfAnotherRunIsNotRestored() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        WorkspaceGuardrails otherWorkspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);
        ToolCallingChatModel toolCallingChatModel = new ToolCallingChatModel("updateWorkflow");

        call(workspaceGuardrails, toolCallingChatModel, "Use the key " + SECRET);

        String token = findToken(toolCallingChatModel.prompts.getFirst());

        String arguments = call(otherWorkspaceGuardrails, new ToolCallingChatModel("updateWorkflow"), token);

        assertThat(arguments).doesNotContain(SECRET);
        assertThat(otherWorkspaceGuardrails.checkToolInput(arguments)).isPresent();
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
    void testPolicyEqualsOnlyTheSamePolicy() {
        WorkspaceGuardrails workspaceGuardrails = getWorkspaceGuardrails(AiUsageSource.AI_HUB);

        assertThat(workspaceGuardrails.isSamePolicy(getWorkspaceGuardrails(AiUsageSource.AI_HUB))).isTrue();

        when(workspaceGuardrailsSettingsService.fetchWorkspaceGuardrailsSettings(WORKSPACE_ID)).thenReturn(
            Optional.of(new WorkspaceGuardrailsSettings(true, false, false, List.of(), BlockingMode.BLOCK)));

        assertThat(workspaceGuardrails.isSamePolicy(getWorkspaceGuardrails(AiUsageSource.AI_HUB))).isFalse();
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

    private static String call(
        WorkspaceGuardrails workspaceGuardrails, ToolCallingChatModel toolCallingChatModel, String text) {

        ChatModel chatModel = workspaceGuardrails.guard(toolCallingChatModel, false);

        AssistantMessage assistantMessage = getOutput(chatModel.call(new Prompt(text)));

        List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

        AssistantMessage.ToolCall toolCall = toolCalls.getFirst();

        return toolCall.arguments();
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
        AiUsageContext.Builder builder = AiUsageContext.builder(aiUsageSource);

        AiUsageContext aiUsageContext = builder.workspaceId(WORKSPACE_ID)
            .build();

        return workspaceGuardrailsProvider.getWorkspaceGuardrails(GuardrailsTarget.of(aiUsageContext))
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
