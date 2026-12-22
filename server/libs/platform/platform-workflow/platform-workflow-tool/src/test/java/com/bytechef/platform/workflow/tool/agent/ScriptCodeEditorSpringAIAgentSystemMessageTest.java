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

package com.bytechef.platform.workflow.tool.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.agui.core.context.Context;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
class ScriptCodeEditorSpringAIAgentSystemMessageTest {

    @Test
    void testCreateSystemMessageContent() throws Exception {
        State state = newState();
        List<Context> contexts = newContexts();

        SystemMessage systemMessage = newAgent().createSystemMessage(state, contexts);

        assertThat(systemMessage.getContent()).isEqualTo(
            "%s%n%s%n%s%n%nState:%n%s%n%nContext:%n%s%n".formatted(
                "system prompt", "The language you have to assist with is Python.",
                ScriptCodeEditorSpringAIAgent.ADDITIONAL_RULES, state, join(contexts)));
        assertThat(systemMessage.getId()).isNotBlank();
    }

    @Test
    void testCreateSystemMessageDescribesThePlainScriptRuntime() throws Exception {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("parameters", Map.of("language", "ruby"));

        ScriptCodeEditorSpringAIAgent agent = newAgent();

        SystemMessage systemMessage = agent.createSystemMessage(new State(stateMap), newContexts());

        assertThat(systemMessage.getContent()).contains("The language you have to assist with is Ruby.")
            .contains("There is no `perform` function")
            .contains("BYTECHEF_OUTPUT_DIR");
    }

    @Test
    void testCreateSystemMessageRejectsUnknownLanguage() throws Exception {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("parameters", Map.of("language", "cobol"));

        ScriptCodeEditorSpringAIAgent agent = newAgent();

        assertThatThrownBy(() -> agent.createSystemMessage(new State(stateMap), newContexts()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Unexpected value: cobol");
    }

    private static ScriptCodeEditorSpringAIAgent newAgent() throws Exception {
        return ScriptCodeEditorSpringAIAgent.builder()
            .agentId("test")
            .chatModel(mock(ChatModel.class))
            .systemMessage("system prompt")
            .state(new State(new HashMap<>()))
            .build();
    }

    private static State newState() {
        Map<String, Object> stateMap = new HashMap<>();

        stateMap.put("parameters", Map.of("language", "python"));

        return new State(stateMap);
    }

    private static List<Context> newContexts() {
        List<Context> contexts = new ArrayList<>();

        contexts.add(new Context("First", "one"));
        contexts.add(new Context("Second", "two"));

        return contexts;
    }

    private static String join(List<Context> contexts) {
        List<String> contextStrings = contexts.stream()
            .map(Context::toString)
            .toList();

        return String.join("\n", contextStrings);
    }
}
