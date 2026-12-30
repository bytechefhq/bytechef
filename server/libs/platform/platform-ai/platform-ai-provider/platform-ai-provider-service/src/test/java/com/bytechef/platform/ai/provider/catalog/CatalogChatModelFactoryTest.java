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

package com.bytechef.platform.ai.provider.catalog;

import static com.bytechef.component.ai.llm.constant.LLMConstants.MODEL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.REASONING_EFFORT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.TEMPERATURE;
import static com.bytechef.component.ai.llm.constant.LLMConstants.THINKING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.ai.llm.anthropic.constant.AnthropicConstants;
import com.bytechef.platform.ai.guardrails.CatalogGuardedChatModel;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.usage.AiUsageRecordingChatModel;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.prompt.ChatOptions;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CatalogChatModelFactoryTest {

    private final CatalogChatModelFactory factory = new CatalogChatModelFactory(List.of());

    @Test
    void testCreateChatModelForOpenAiReturnsModel() {
        org.springframework.ai.chat.model.ChatModel chatModel =
            factory.createChatModel(Provider.OPEN_AI, "gpt-4o", "sk-test-key", null);

        assertThat(chatModel).isInstanceOf(AiUsageRecordingChatModel.class);
    }

    @Test
    void testCreateChatModelForAnthropicUsesComponentDefaultMaxTokens() {
        org.springframework.ai.chat.model.ChatModel chatModel =
            factory.createChatModel(Provider.ANTHROPIC, "claude-sonnet-5", "sk-test-key", null);

        assertThat(chatModel).isNotNull();
        assertThat(chatModel.getOptions()
            .getMaxTokens()).isEqualTo(AnthropicConstants.DEFAULT_MAX_TOKENS);
    }

    @Test
    void testCreateChatModelForAzureWithoutEndpointReturnsNull() {
        org.springframework.ai.chat.model.ChatModel chatModel =
            factory.createChatModel(Provider.AZURE_OPEN_AI, "gpt-4o", "sk-test-key", null);

        assertThat(chatModel).isNull();
    }

    @Test
    void testCreateChatModelForAzureWithEndpointReturnsModel() {
        org.springframework.ai.chat.model.ChatModel chatModel = factory.createChatModel(
            Provider.AZURE_OPEN_AI, "gpt-4o", "sk-test-key", "https://test-resource.openai.azure.com");

        assertThat(chatModel).isNotNull();
    }

    @Test
    void testCreateChatModelForGrokReturnsModel() {
        org.springframework.ai.chat.model.ChatModel chatModel =
            factory.createChatModel(Provider.GROK, "grok-4.7", "test-key", null);

        assertThat(chatModel).isNotNull();

        ChatOptions chatOptions = chatModel.getOptions();

        assertThat(chatOptions.getModel()).isEqualTo("grok-4.7");
    }

    @Test
    void testCreateChatModelForOllamaWithCustomUrlReturnsModel() {
        org.springframework.ai.chat.model.ChatModel chatModel =
            factory.createChatModel(Provider.OLLAMA, "llama3", null, "http://remote-host:11434");

        assertThat(chatModel).isNotNull();
    }

    @Test
    void testEffortPassesThinkingAndWireValue() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.ANTHROPIC, "claude-opus-5-5", ReasoningEffort.EXTRA, null);

        assertThat(inputParameters).containsEntry(MODEL, "claude-opus-5-5")
            .containsEntry(THINKING, true)
            .containsEntry(REASONING_EFFORT, "xhigh");
    }

    @Test
    void testOffDisablesThinking() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.ANTHROPIC, "claude-opus-5-5", ReasoningEffort.OFF, null);

        assertThat(inputParameters).containsEntry(THINKING, false)
            .doesNotContainKey(REASONING_EFFORT);
    }

    @Test
    void testNullEffortSendsNoThinking() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.OPEN_AI, "gpt-5.6-sol", null, null);

        assertThat(inputParameters).containsOnlyKeys(MODEL);
    }

    @Test
    void testLevelTheProviderLacksSendsNoThinking() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.OPEN_AI, "gpt-5.6-sol", ReasoningEffort.MAX, null);

        assertThat(inputParameters).containsOnlyKeys(MODEL);
    }

    @Test
    void testTemperatureSentWithoutThinking() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.ANTHROPIC, "claude-opus-5-5", null, 0.5);

        assertThat(inputParameters).containsEntry(TEMPERATURE, 0.5);
    }

    @Test
    void testTemperatureDroppedWithThinking() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.ANTHROPIC, "claude-opus-5-5", ReasoningEffort.HIGH, 0.5);

        assertThat(inputParameters).doesNotContainKey(TEMPERATURE);
    }

    @Test
    void testOffKeepsTemperature() {
        Map<String, Object> inputParameters = CatalogChatModelFactory.createInputParameters(
            Provider.ANTHROPIC, "claude-opus-5-5", ReasoningEffort.OFF, 0.5);

        assertThat(inputParameters).containsEntry(THINKING, false)
            .containsEntry(TEMPERATURE, 0.5);
    }

    @Test
    void testCreateChatModelWithEffortReturnsModel() {
        org.springframework.ai.chat.model.ChatModel chatModel = factory.createChatModel(
            Provider.ANTHROPIC, "claude-opus-5-5", "sk-test-key", null, ReasoningEffort.HIGH, 0.5);

        assertThat(chatModel).isNotNull();
    }

    @Test
    void testCreatedModelIsGuardedWhenAGuardrailsProviderExists() {
        CatalogChatModelFactory guardingFactory = new CatalogChatModelFactory(
            List.of(mock(WorkspaceGuardrailsProvider.class)));

        org.springframework.ai.chat.model.ChatModel chatModel = guardingFactory.createChatModel(
            Provider.OPEN_AI, "gpt-4o", "sk-test-key", null);

        assertThat(chatModel).isInstanceOf(CatalogGuardedChatModel.class);
    }
}
