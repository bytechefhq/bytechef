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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
class CopilotSpringAIAgentSystemMessageTest {

    private static final List<Context> CONTEXTS = List.of(new Context("First", "one"), new Context("Second", "two"));

    @Test
    void testSystemMessageContentWithoutSections() throws Exception {
        State state = newState();

        assertThat(newAgent().systemMessageContent(state, CONTEXTS)).isEqualTo(
            "system prompt\n\nState:\n" + state + "\n\nContext:\nFirst: one\nSecond: two\n");
    }

    @Test
    void testSystemMessageContentPlacesSectionsBetweenPromptAndState() throws Exception {
        State state = newState();

        assertThat(newAgent().systemMessageContent(state, CONTEXTS, "Section A", "Section B")).isEqualTo(
            "system prompt\nSection A\nSection B\n\nState:\n" + state + "\n\nContext:\nFirst: one\nSecond: two\n");
    }

    @Test
    void testLabeledSectionIsSeparatedByBlankLine() throws Exception {
        State state = newState();

        String content = newAgent().systemMessageContent(
            state, List.of(), CopilotSpringAIAgent.labeledSection("Current value", "{}"));

        assertThat(content).isEqualTo("system prompt\n\nCurrent value:\n{}\n\nState:\n" + state + "\n\nContext:\n\n");
    }

    @Test
    void testSystemMessageProviderTakesPrecedence() throws Exception {
        TestAgent agent = new CopilotSpringAIAgent.Builder<>(TestAgent::new)
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("static prompt")
            .systemMessageProvider(localAgent -> "provided prompt")
            .state(new State(new HashMap<>()))
            .build();

        assertThat(agent.systemMessageContent(newState(), List.of())).startsWith("provided prompt\n\nState:");
    }

    @Test
    void testBuildSystemMessageAssignsIdAndContent() throws Exception {
        State state = newState();
        TestAgent agent = newAgent();

        SystemMessage systemMessage = agent.buildSystemMessage(state, CONTEXTS, "Rules");

        assertThat(systemMessage.getContent()).isEqualTo(agent.systemMessageContent(state, CONTEXTS, "Rules"));
        assertThat(systemMessage.getId()).isNotBlank();
    }

    @Test
    void testAnAgentWithoutItsOwnSystemMessageFollowsTheBuildingRules() throws Exception {
        BuildingRulePromptProvider buildingRulePromptProvider = mock(BuildingRulePromptProvider.class);

        when(buildingRulePromptProvider.fetchChatPrompt(any(), anyBoolean()))
            .thenReturn(Optional.of("Add an error handler"));

        TestAgent agent = newAgent();

        agent.setBuildingRulePromptProvider(buildingRulePromptProvider);

        State state = new State(
            new HashMap<>(
                Map.of(
                    CopilotConstants.STATE_AUTHENTICATED_USER_ID, 1L, CopilotConstants.STATE_TENANT_ID, "public",
                    CopilotConstants.STATE_WORKSPACE_ID, 1L)));

        SystemMessage systemMessage = agent.createSystemMessage(state, CONTEXTS);

        assertThat(systemMessage.getContent()).contains("Add an error handler");
    }

    private static TestAgent newAgent() throws AGUIException {
        return new CopilotSpringAIAgent.Builder<>(TestAgent::new)
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("system prompt")
            .state(new State(new HashMap<>()))
            .build();
    }

    private static State newState() {
        return new State(new HashMap<>(Map.of("key", "value")));
    }

    private static final class TestAgent extends CopilotSpringAIAgent {

        private TestAgent(Builder<TestAgent> builder) throws AGUIException {
            super(builder);
        }
    }
}
