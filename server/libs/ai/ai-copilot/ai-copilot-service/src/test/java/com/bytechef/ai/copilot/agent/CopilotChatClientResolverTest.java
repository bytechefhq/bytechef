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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.SelectedChatModelUnavailableException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
class CopilotChatClientResolverTest {

    private static final String OPENAI_KEY = "ai.provider.openAi";
    private static final String OPENAI_MODEL = "gpt-4o";

    private CatalogChatClientResolver catalogChatClientResolver;

    private CopilotChatClientResolver resolver;

    @BeforeEach
    void setUp() {
        catalogChatClientResolver = mock(CatalogChatClientResolver.class);

        resolver = new CopilotChatClientResolver(new ApplicationProperties(), catalogChatClientResolver);
    }

    @Test
    void testUserSelectedWithEnvironmentDelegatesToCatalog() {
        ChatClient catalogChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, 3)).thenReturn(catalogChatClient);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(catalogChatClient, resolver.resolve(state));
    }

    @Test
    void testUnresolvableUserSelectionFailsInsteadOfFallingBack() {
        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, 3)).thenReturn(null);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        SelectedChatModelUnavailableException exception = assertThrows(
            SelectedChatModelUnavailableException.class, () -> resolver.resolve(state));

        assertTrue(exception.getMessage()
            .contains(OPENAI_MODEL));
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testFailingCatalogLookupOfTheUserSelectionFailsInsteadOfFallingBack() {
        IllegalStateException cause = new IllegalStateException("cannot decrypt the API key");

        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, 3)).thenThrow(cause);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        ChatModelUnavailableException exception = assertThrows(
            ChatModelUnavailableException.class, () -> resolver.resolve(state));

        assertSame(ChatModelUnavailableException.class, exception.getClass());
        assertSame(cause, exception.getCause());
        String message = exception.getMessage();

        assertTrue(message.contains("IllegalStateException"));
        assertFalse(message.contains("cannot decrypt the API key"));
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testUserSelectedWithoutEnvironmentFails() {
        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);

        assertThrows(ChatModelUnavailableException.class, () -> resolver.resolve(state));
        verify(catalogChatClientResolver, never()).resolve(anyString(), anyString(), any(), anyInt());
    }

    @Test
    void testNullStateFails() {
        assertThrows(ChatModelUnavailableException.class, () -> resolver.resolve(null));
    }

    @Test
    void testHalfSetUserSelectionFails() {
        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "1");

        ChatModelUnavailableException exception = assertThrows(
            ChatModelUnavailableException.class, () -> resolver.resolve(state));

        assertTrue(exception.getMessage()
            .contains("incomplete"));
        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testNoEnabledProviderFailsInsteadOfUsingTheStartupModel() {
        when(catalogChatClientResolver.resolveDefault(null, 1)).thenReturn(null);

        State state = new State();

        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "1");

        ChatModelUnavailableException exception = assertThrows(
            ChatModelUnavailableException.class, () -> resolver.resolve(state));

        assertTrue(exception.getMessage()
            .contains("No AI provider is enabled in environment 1"));
    }

    @Test
    void testFailingCatalogDefaultLookupFails() {
        IllegalStateException cause = new IllegalStateException("catalog down");

        when(catalogChatClientResolver.resolveDefault(null, 1)).thenThrow(cause);

        State state = new State();

        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "1");

        ChatModelUnavailableException exception = assertThrows(
            ChatModelUnavailableException.class, () -> resolver.resolve(state));

        assertSame(ChatModelUnavailableException.class, exception.getClass());
        assertSame(cause, exception.getCause());
        String message = exception.getMessage();

        assertTrue(message.contains("IllegalStateException"));
        assertFalse(message.contains("catalog down"));
    }

    @Test
    void testResolveDefaultChatModelUsesThePreferredProvider() {
        ChatModel chatModel = mock(ChatModel.class);

        when(catalogChatClientResolver.resolveDefaultChatModel("anthropic", 1)).thenReturn(chatModel);

        CopilotChatClientResolver preferringResolver =
            new CopilotChatClientResolver(applicationProperties("anthropic"), catalogChatClientResolver);

        assertSame(chatModel, preferringResolver.resolveDefaultChatModel(1));
    }

    @Test
    void testResolveDefaultChatModelFailsWhenNothingIsResolvable() {
        assertThrows(ChatModelUnavailableException.class, () -> resolver.resolveDefaultChatModel(1));
    }

    @Test
    void testDefaultProviderPreferredWhenNoUserSelection() {
        ChatClient preferredChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolvePreferred("anthropic", null, 3)).thenReturn(preferredChatClient);

        CopilotChatClientResolver preferringResolver =
            new CopilotChatClientResolver(applicationProperties("anthropic"), catalogChatClientResolver);

        State state = new State();

        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(preferredChatClient, preferringResolver.resolve(state));

        verify(catalogChatClientResolver, never()).resolveDefault(any(), anyInt());
    }

    @Test
    void testDefaultProviderFallsBackWhenNotResolvable() {
        ChatClient defaultChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolvePreferred("anthropic", null, 3)).thenReturn(null);
        when(catalogChatClientResolver.resolveDefault(null, 3)).thenReturn(defaultChatClient);

        CopilotChatClientResolver preferringResolver =
            new CopilotChatClientResolver(applicationProperties("anthropic"), catalogChatClientResolver);

        State state = new State();

        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(defaultChatClient, preferringResolver.resolve(state));
    }

    @Test
    void testNoDefaultProviderUsesEnvironmentDefault() {
        ChatClient defaultChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolveDefault(null, 3)).thenReturn(defaultChatClient);

        State state = new State();

        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(defaultChatClient, resolver.resolve(state));

        verify(catalogChatClientResolver, never()).resolvePreferred(anyString(), any(), anyInt());
    }

    private static ApplicationProperties applicationProperties(String provider) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Copilot copilot = ai.getCopilot();

        copilot.setProvider(provider);

        return applicationProperties;
    }

    @Test
    void testSelectedEffortPassedToResolver() {
        ChatClient catalogChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, ReasoningEffort.EXTRA, 3))
            .thenReturn(catalogChatClient);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);
        state.set(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT, "EXTRA");
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(catalogChatClient, resolver.resolve(state));
    }

    @Test
    void testEffortWithoutModelAppliesToDefault() {
        ChatClient defaultChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolveDefault(ReasoningEffort.HIGH, 3)).thenReturn(defaultChatClient);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT, "HIGH");
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(defaultChatClient, resolver.resolve(state));
    }

    @Test
    void testEffortWithoutModelAppliesToPreferredProvider() {
        ChatClient preferredChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolvePreferred("anthropic", ReasoningEffort.LOW, 3))
            .thenReturn(preferredChatClient);

        CopilotChatClientResolver preferringResolver =
            new CopilotChatClientResolver(applicationProperties("anthropic"), catalogChatClientResolver);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT, "LOW");
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(preferredChatClient, preferringResolver.resolve(state));
    }

    @Test
    void testUnknownEffortIsIgnored() {
        ChatClient catalogChatClient = mock(ChatClient.class);

        when(catalogChatClientResolver.resolve(OPENAI_KEY, OPENAI_MODEL, null, 3)).thenReturn(catalogChatClient);

        State state = new State();

        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_PROVIDER, OPENAI_KEY);
        state.set(AgentStateConstants.STATE_USER_SELECTED_LLM_MODEL, OPENAI_MODEL);
        state.set(AgentStateConstants.STATE_USER_SELECTED_REASONING_EFFORT, "TURBO");
        state.set(AgentStateConstants.STATE_ENVIRONMENT_ID, "3");

        assertSame(catalogChatClient, resolver.resolve(state));
    }
}
