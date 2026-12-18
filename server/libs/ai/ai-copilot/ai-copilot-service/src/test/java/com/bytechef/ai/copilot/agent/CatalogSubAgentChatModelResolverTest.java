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

package com.bytechef.ai.copilot.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.SelectedChatModelUnavailableException;
import com.bytechef.ai.tool.catalog.SubAgentModelRequest;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
class CatalogSubAgentChatModelResolverTest {

    private CatalogChatClientResolver catalogChatClientResolver;

    private CatalogSubAgentChatModelResolver resolver;

    @BeforeEach
    void setUp() {
        catalogChatClientResolver = mock(CatalogChatClientResolver.class);

        resolver = new CatalogSubAgentChatModelResolver(applicationProperties("anthropic"), catalogChatClientResolver);
    }

    @Test
    void testResolvesThePickedModel() {
        ChatModel chatModel = mock(ChatModel.class);

        when(catalogChatClientResolver.resolveChatModel("anthropic", "claude-opus-4", null, 1))
            .thenReturn(chatModel);

        Map<String, Object> toolContext = Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY, "anthropic",
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY, "claude-opus-4",
            AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThat(resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext))).isSameAs(chatModel);
    }

    @Test
    void testResolvesTheEnvironmentDefaultWhenNoPickIsPresent() {
        ChatModel chatModel = mock(ChatModel.class);

        when(catalogChatClientResolver.resolveDefaultChatModel("anthropic", null, 1)).thenReturn(chatModel);

        Map<String, Object> toolContext = Map.of(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThat(resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext))).isSameAs(chatModel);
    }

    @Test
    void testThrowsWhenNoPickIsPresentAndNoProviderIsEnabled() {
        Map<String, Object> toolContext = Map.of(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext)))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("No AI provider is enabled in environment 1");
    }

    @Test
    void testThrowsWhenOnlyTheProviderIsPresent() {
        Map<String, Object> toolContext = Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY, "anthropic",
            AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext)))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("incomplete");

        verifyNoInteractions(catalogChatClientResolver);
    }

    @Test
    void testThrowsWhenTheEnvironmentIsMissing() {
        Map<String, Object> toolContext = Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY, "anthropic",
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY, "claude-opus-4");

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext)))
            .isInstanceOf(ChatModelUnavailableException.class);

        verifyNoInteractions(catalogChatClientResolver);
    }

    @Test
    void testThrowsWhenTheCatalogCannotResolveThePair() {
        when(catalogChatClientResolver.resolveChatModel(anyString(), anyString(), any(), anyInt()))
            .thenReturn(null);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(fullToolContext())))
            .isInstanceOf(SelectedChatModelUnavailableException.class)
            .hasMessageContaining("claude-opus-4");
    }

    @Test
    void testThrowsWhenTheCatalogThrows() {
        IllegalStateException cause = new IllegalStateException("provider exploded");

        when(catalogChatClientResolver.resolveChatModel(anyString(), anyString(), any(), anyInt()))
            .thenThrow(cause);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(fullToolContext())))
            .isExactlyInstanceOf(ChatModelUnavailableException.class)
            .hasCause(cause)
            .hasMessageContaining("IllegalStateException")
            .hasMessageNotContaining("provider exploded");
    }

    @Test
    void testUnrelatedFailureOfTheDefaultLookupIsNotReportedAsNoProvider() {
        IllegalStateException cause = new IllegalStateException("connection refused");

        when(catalogChatClientResolver.resolveDefaultChatModel("anthropic", null, 1)).thenThrow(cause);

        Map<String, Object> toolContext = Map.of(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext)))
            .isExactlyInstanceOf(ChatModelUnavailableException.class)
            .hasCause(cause)
            .hasMessageContaining("IllegalStateException")
            .hasMessageNotContaining("connection refused");
    }

    @Test
    void testKeepsTheMessageOfAnIllegalArgumentException() {
        IllegalArgumentException cause = new IllegalArgumentException("The Anthropic API key is not set");

        when(catalogChatClientResolver.resolveChatModel(anyString(), anyString(), any(), anyInt()))
            .thenThrow(cause);

        assertThatThrownBy(() -> resolver.resolve(SubAgentModelRequest.fromToolContext(fullToolContext())))
            .isExactlyInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("The Anthropic API key is not set");
    }

    private static Map<String, Object> fullToolContext() {
        return Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY, "anthropic",
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY, "claude-opus-4",
            AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);
    }

    private static ApplicationProperties applicationProperties(String provider) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();

        copilot.setProvider(provider);

        return applicationProperties;
    }

    @Test
    void testSubAgentInheritsEffort() {
        ChatModel chatModel = mock(ChatModel.class);

        when(catalogChatClientResolver.resolveChatModel("anthropic", "claude-opus-4", ReasoningEffort.MAX, 1))
            .thenReturn(chatModel);

        Map<String, Object> toolContext = Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_PROVIDER_KEY, "anthropic",
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY, "claude-opus-4",
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_REASONING_EFFORT_KEY, "MAX",
            AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThat(resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext))).isSameAs(chatModel);
    }

    @Test
    void testSubAgentOnTheDefaultModelInheritsEffort() {
        ChatModel chatModel = mock(ChatModel.class);

        when(catalogChatClientResolver.resolveDefaultChatModel("anthropic", ReasoningEffort.HIGH, 1))
            .thenReturn(chatModel);

        Map<String, Object> toolContext = Map.of(
            AgentToolInvocationContext.TOOL_CONTEXT_LLM_REASONING_EFFORT_KEY, "HIGH",
            AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);

        assertThat(resolver.resolve(SubAgentModelRequest.fromToolContext(toolContext))).isSameAs(chatModel);
    }
}
