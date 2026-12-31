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

package com.bytechef.ai.tool.advisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.ai.tool.rule.BuildingRuleContext;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import reactor.core.publisher.Flux;

/**
 * @author Ivica Cardic
 */
class BuildingRulesAdvisorTest {

    private final BuildingRulePromptProvider buildingRulePromptProvider = mock(BuildingRulePromptProvider.class);
    private final ChatModel chatModel = mock(ChatModel.class);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAddsTheRulesOfTheRunToTheSystemMessage() {
        BuildingRuleContext buildingRuleContext = new BuildingRuleContext("acme", 7L, 1L, "workflow");

        when(buildingRulePromptProvider.fetchSubAgentPrompt(buildingRuleContext)).thenReturn(Optional.of("RULES"));

        assertThat(callWithToolContext(createToolContext(7L))).isEqualTo("system\n\nRULES");
    }

    @Test
    void testAddsTheRulesToAStream() {
        when(buildingRulePromptProvider.fetchSubAgentPrompt(any())).thenReturn(Optional.of("RULES"));
        when(chatModel.getOptions()).thenReturn(
            ToolCallingChatOptions.builder()
                .build());
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(createChatResponse()));

        createChatClient().prompt()
            .toolContext(createToolContext(7L))
            .user("build")
            .stream()
            .content()
            .blockLast();

        ArgumentCaptor<Prompt> promptArgumentCaptor = ArgumentCaptor.forClass(Prompt.class);

        verify(chatModel).stream(promptArgumentCaptor.capture());

        assertThat(getSystemText(promptArgumentCaptor.getValue())).isEqualTo("system\n\nRULES");
    }

    @Test
    void testLeavesThePromptAloneWithoutRules() {
        when(buildingRulePromptProvider.fetchSubAgentPrompt(any())).thenReturn(Optional.empty());

        assertThat(callWithToolContext(createToolContext(7L))).isEqualTo("system");
    }

    @Test
    void testReadsNoRulesForARunWithoutAPlatformUser() {
        Map<String, Object> toolContext = createToolContext(null);

        toolContext.put(
            AgentToolInvocationContext.TOOL_CONTEXT_AUTHENTICATION_KEY,
            new TestingAuthenticationToken("connected-user", "n/a"));

        assertThat(callWithToolContext(toolContext)).isEqualTo("system");
        assertThat(callWithToolContext(Map.of("other", "value"))).isEqualTo("system");

        verifyNoInteractions(buildingRulePromptProvider);
    }

    @Test
    void testReadsNoRulesForAConnectedUser() {
        SecurityContextHolder.getContext()
            .setAuthentication(new ConnectedUserAuthenticationToken());

        assertThat(callWithToolContext(createToolContext(7L))).isEqualTo("system");

        verifyNoInteractions(buildingRulePromptProvider);
    }

    private String callWithToolContext(Map<String, Object> toolContext) {
        when(chatModel.getOptions()).thenReturn(
            ToolCallingChatOptions.builder()
                .build());

        ArgumentCaptor<Prompt> promptArgumentCaptor = ArgumentCaptor.forClass(Prompt.class);

        when(chatModel.call(promptArgumentCaptor.capture())).thenReturn(createChatResponse());

        createChatClient().prompt()
            .toolContext(toolContext)
            .user("build")
            .call()
            .content();

        return getSystemText(promptArgumentCaptor.getValue());
    }

    private ChatClient createChatClient() {
        return ChatClient.builder(chatModel)
            .defaultSystem("system")
            .defaultAdvisors(new BuildingRulesAdvisor(buildingRulePromptProvider))
            .build();
    }

    private static ChatResponse createChatResponse() {
        return new ChatResponse(List.of(new Generation(new AssistantMessage("done"))));
    }

    private static Map<String, Object> createToolContext(Long userId) {
        Map<String, Object> toolContext = new HashMap<>(
            AgentToolInvocationContext.builder()
                .tenantId("acme")
                .userId(userId)
                .workspaceId(1L)
                .build()
                .toToolContext());

        toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_WORKFLOW_ID_KEY, "workflow");

        return toolContext;
    }

    private static String getSystemText(Prompt prompt) {
        return prompt.getSystemMessage()
            .getText();
    }

    private static final class ConnectedUserAuthenticationToken extends TestingAuthenticationToken
        implements NonPlatformUserAuthentication {

        private static final long serialVersionUID = 1L;

        private ConnectedUserAuthenticationToken() {
            super("connected-user", "n/a", "ROLE_USER");
        }
    }
}
