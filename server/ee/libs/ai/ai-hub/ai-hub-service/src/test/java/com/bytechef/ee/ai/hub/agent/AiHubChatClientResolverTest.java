/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.state.State;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.SelectedChatModelUnavailableException;
import com.bytechef.ai.copilot.agent.CopilotChatClientResolver;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatClientResolverTest {

    private static final int ENVIRONMENT_ID = 1;
    private static final long WORKSPACE_ID = 42L;
    private static final String ANTHROPIC_KEY = "anthropic";
    private static final String OPENAI_KEY = "ai.provider.openAi";
    private static final String OPENAI_MODEL = "gpt-4o";

    private CatalogChatClientResolver catalogChatClientResolver;

    private ChatClient defaultChatClient;
    private ChatClient openAiChatClient;
    private ChatClient preferredChatClient;

    private AiHubChatClientResolver aiHubChatClientResolver;

    @BeforeEach
    void setUp() {
        catalogChatClientResolver = mock(CatalogChatClientResolver.class);

        defaultChatClient = mock(ChatClient.class);
        openAiChatClient = mock(ChatClient.class);
        preferredChatClient = mock(ChatClient.class);

        aiHubChatClientResolver = createResolver("");
    }

    @Test
    void testUserSelectedResolvesViaCatalog() {
        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, ENVIRONMENT_ID))
            .thenReturn(openAiChatClient);

        assertThat(aiHubChatClientResolver.resolve(selectedState())).isSameAs(openAiChatClient);
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testNoSelectionResolvesTheEnvironmentDefault() {
        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenReturn(defaultChatClient);

        assertThat(aiHubChatClientResolver.resolve(createState())).isSameAs(defaultChatClient);
        verify(catalogChatClientResolver, never()).resolve(anyString(), anyString(), any(), anyInt());
    }

    @Test
    void testNoSelectionPrefersTheConfiguredCopilotProvider() {
        when(catalogChatClientResolver.resolvePreferred(ANTHROPIC_KEY, null, ENVIRONMENT_ID))
            .thenReturn(preferredChatClient);
        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenReturn(defaultChatClient);

        assertThat(createResolver(ANTHROPIC_KEY).resolve(createState())).isSameAs(preferredChatClient);
    }

    @Test
    void testUnusablePreferredProviderResolvesTheEnvironmentDefault() {
        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenReturn(defaultChatClient);

        assertThat(createResolver(ANTHROPIC_KEY).resolve(createState())).isSameAs(defaultChatClient);
    }

    @Test
    void testHalfSetSelectionFails() {
        State state = createState();

        state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, OPENAI_KEY);

        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(state))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("The model selection is incomplete");
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testUnresolvableSelectionFails() {
        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenReturn(defaultChatClient);

        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(selectedState()))
            .isInstanceOf(SelectedChatModelUnavailableException.class)
            .hasMessageContaining(
                "The selected model " + OPENAI_MODEL + " (" + OPENAI_KEY + ") is not available in environment " +
                    ENVIRONMENT_ID);
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testSelectionResolutionFailureIsWrapped() {
        IllegalStateException cause = new IllegalStateException("factory failed");

        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, ENVIRONMENT_ID)).thenThrow(cause);

        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(selectedState()))
            .isExactlyInstanceOf(ChatModelUnavailableException.class)
            .hasCause(cause)
            .hasMessageContaining("IllegalStateException")
            .hasMessageNotContaining("factory failed");
    }

    @Test
    void testNoEnabledProviderFails() {
        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(createState()))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("No AI provider is enabled in environment " + ENVIRONMENT_ID);
    }

    @Test
    void testDefaultResolutionFailureFails() {
        IllegalStateException cause = new IllegalStateException("catalog down");

        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenThrow(cause);

        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(createState()))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasCause(cause);
    }

    @Test
    void testClientEnvironmentIsIgnoredInFavourOfTheVerifiedOne() {
        when(catalogChatClientResolver.resolveDefault(null, ENVIRONMENT_ID)).thenReturn(defaultChatClient);

        State state = createState();

        state.set(AiHubStateKeys.ENVIRONMENT_ID, ENVIRONMENT_ID + 1);

        assertThat(aiHubChatClientResolver.resolve(state)).isSameAs(defaultChatClient);
    }

    @Test
    void testMissingEnvironmentFails() {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, WORKSPACE_ID);
        state.set(AiHubStateKeys.ENVIRONMENT_ID, ENVIRONMENT_ID);
        state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, OPENAI_KEY);
        state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, OPENAI_MODEL);

        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(state))
            .isInstanceOf(ChatModelUnavailableException.class)
            .hasMessageContaining("The AI Hub run carries no environment");
        verify(catalogChatClientResolver, never()).resolve(anyString(), anyString(), any(), anyInt());
    }

    @Test
    void testNullStateFails() {
        assertThatThrownBy(() -> aiHubChatClientResolver.resolve(null))
            .isInstanceOf(ChatModelUnavailableException.class);
    }

    private AiHubChatClientResolver createResolver(String defaultProvider) {
        return new AiHubChatClientResolver(
            new CopilotChatClientResolver(applicationProperties(defaultProvider), catalogChatClientResolver));
    }

    private static State createState() {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, WORKSPACE_ID);
        state.set(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID, ENVIRONMENT_ID);

        return state;
    }

    private static State selectedState() {
        State state = createState();

        state.set(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY, OPENAI_KEY);
        state.set(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY, OPENAI_MODEL);

        return state;
    }

    private static ApplicationProperties applicationProperties(String provider) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();

        copilot.setProvider(provider);

        return applicationProperties;
    }

    @Test
    void testCopiesSelectedEffort() {
        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, ReasoningEffort.LOW, ENVIRONMENT_ID))
            .thenReturn(openAiChatClient);

        State state = selectedState();

        state.set(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY, "LOW");

        assertThat(aiHubChatClientResolver.resolve(state)).isSameAs(openAiChatClient);
    }
}
