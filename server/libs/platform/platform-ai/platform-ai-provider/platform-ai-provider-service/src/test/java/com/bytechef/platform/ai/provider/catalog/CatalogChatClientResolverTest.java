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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CatalogChatClientResolverTest {

    private static final String ANTHROPIC_KEY = Provider.ANTHROPIC.getKey();

    private static final String OPEN_AI_KEY = Provider.OPEN_AI.getKey();

    private final CatalogChatModelFactory catalogChatModelFactory = mock(CatalogChatModelFactory.class);
    private final AiProviderFacade aiProviderFacade = mock(AiProviderFacade.class);
    private final CatalogChatClientResolver resolver =
        new CatalogChatClientResolverImpl(catalogChatModelFactory, aiProviderFacade);

    @BeforeEach
    void beforeEach() {
        when(aiProviderFacade.getChatTemperature(anyString())).thenReturn(null);
    }

    @Test
    void testResolveReturnsNullForUnknownProviderKey() {
        assertThat(resolver.resolve("notAProvider", "x", 1)).isNull();
    }

    @Test
    void testResolveReturnsNullForOutOfRangeEnvironment() {
        assertThat(resolver.resolve(OPEN_AI_KEY, "gpt-4o", 99)).isNull();
        assertThat(resolver.resolve(OPEN_AI_KEY, "gpt-4o", -1)).isNull();
    }

    @Test
    void testResolveReturnsNullWhenNoApiKey() {
        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, 1)).thenReturn(null);

        assertThat(resolver.resolve(OPEN_AI_KEY, "gpt-4o", 1)).isNull();
    }

    @Test
    void testResolveBuildsClientWhenApiKeyResolves() {
        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, 1)).thenReturn("sk-test");
        when(catalogChatModelFactory.createChatModel(Provider.OPEN_AI, "gpt-4o", "sk-test", null, null, null))
            .thenReturn(mock(org.springframework.ai.chat.model.ChatModel.class));

        assertThat(resolver.resolve(OPEN_AI_KEY, "gpt-4o", 1)).isNotNull();
    }

    @Test
    void testResolveBuildsClientWhenApiKeyIsConfigFallback() {
        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, 1)).thenReturn("sk-config");
        when(catalogChatModelFactory.createChatModel(Provider.OPEN_AI, "gpt-4o", "sk-config", null, null, null))
            .thenReturn(mock(org.springframework.ai.chat.model.ChatModel.class));

        assertThat(resolver.resolve(OPEN_AI_KEY, "gpt-4o", 1)).isNotNull();
    }

    @Test
    void testChatEffortBeatsProviderDefault() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(ANTHROPIC_KEY, "claude-opus-5-5", 1)).thenReturn(true);
        when(aiProviderFacade.getChatReasoningEffort(ANTHROPIC_KEY)).thenReturn(ReasoningEffort.LOW);

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-opus-5-5", ReasoningEffort.EXTRA, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-opus-5-5", "sk-test", null, ReasoningEffort.EXTRA, null);
    }

    @Test
    void testProviderDefaultUsedWithoutChatEffort() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(ANTHROPIC_KEY, "claude-opus-5-5", 1)).thenReturn(true);
        when(aiProviderFacade.getChatReasoningEffort(ANTHROPIC_KEY)).thenReturn(ReasoningEffort.HIGH);
        when(aiProviderFacade.getChatTemperature(ANTHROPIC_KEY)).thenReturn(0.5);

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-opus-5-5", 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-opus-5-5", "sk-test", null, ReasoningEffort.HIGH, 0.5);
    }

    @Test
    void testNonReasoningModelGetsNoEffort() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(ANTHROPIC_KEY, "claude-3-haiku", 1)).thenReturn(false);
        when(aiProviderFacade.getChatReasoningEffort(ANTHROPIC_KEY)).thenReturn(ReasoningEffort.HIGH);

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-3-haiku", ReasoningEffort.MAX, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-3-haiku", "sk-test", null, null, null);
    }

    @Test
    void testEffortClampedToProvider() {
        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(OPEN_AI_KEY, "gpt-5.6-sol", 1)).thenReturn(true);

        resolver.resolveChatModel(OPEN_AI_KEY, "gpt-5.6-sol", ReasoningEffort.MAX, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.OPEN_AI, "gpt-5.6-sol", "sk-test", null, ReasoningEffort.EXTRA, null);
    }

    @Test
    void testChatOffBeatsProviderDefault() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(ANTHROPIC_KEY, "claude-opus-4-7", 1)).thenReturn(true);
        when(aiProviderFacade.supportsReasoningEffortOff(ANTHROPIC_KEY, "claude-opus-4-7", 1)).thenReturn(true);
        when(aiProviderFacade.getChatReasoningEffort(ANTHROPIC_KEY)).thenReturn(ReasoningEffort.HIGH);
        when(aiProviderFacade.getChatTemperature(ANTHROPIC_KEY)).thenReturn(0.5);

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-opus-4-7", ReasoningEffort.OFF, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-opus-4-7", "sk-test", null, ReasoningEffort.OFF, 0.5);
    }

    @Test
    void testChatOffFallsBackToProviderDefaultWhenModelCannotTurnReasoningOff() {
        when(aiProviderFacade.getApiKey(OPEN_AI_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(OPEN_AI_KEY, "gpt-5.6-sol", 1)).thenReturn(true);
        when(aiProviderFacade.getChatReasoningEffort(OPEN_AI_KEY)).thenReturn(ReasoningEffort.MEDIUM);

        resolver.resolveChatModel(OPEN_AI_KEY, "gpt-5.6-sol", ReasoningEffort.OFF, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.OPEN_AI, "gpt-5.6-sol", "sk-test", null, ReasoningEffort.MEDIUM, null);
    }

    @Test
    void testConfiguredOffSendsNoEffortWhenModelCannotTurnReasoningOff() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");
        when(aiProviderFacade.supportsReasoningEffort(ANTHROPIC_KEY, "claude-opus-5-5", 1)).thenReturn(true);
        when(aiProviderFacade.getChatReasoningEffort(ANTHROPIC_KEY)).thenReturn(ReasoningEffort.OFF);

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-opus-5-5", null, 1);

        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-opus-5-5", "sk-test", null, null, null);
    }

    @Test
    void testNoSupportCheckWithoutEffort() {
        when(aiProviderFacade.getApiKey(ANTHROPIC_KEY, 1)).thenReturn("sk-test");

        resolver.resolveChatModel(ANTHROPIC_KEY, "claude-opus-5-5", 1);

        verify(aiProviderFacade, never()).supportsReasoningEffort(anyString(), anyString(), anyInt());
        verify(catalogChatModelFactory).createChatModel(
            Provider.ANTHROPIC, "claude-opus-5-5", "sk-test", null, null, null);
    }
}
