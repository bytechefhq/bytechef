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

package com.bytechef.platform.ai.skill.tool.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;

/**
 * @author Ivica Cardic
 */
class SkillsSpringAIAgentTest {

    private static final String CREATE_INSTRUCTION = "A draft skill with id 1061 was already saved";

    @Test
    void testSystemMessageCarriesCreateSkillIntent() throws AGUIException {
        SystemMessage systemMessage = buildAgent().createSystemMessage(createSkillState(), List.of());

        assertThat(systemMessage.getContent()).contains(CREATE_INSTRUCTION)
            .contains("always using id 1061")
            .contains("Never call createAiSkill")
            .contains("never ask a question before the skill is written")
            .doesNotContain("%s");
    }

    @Test
    void testSystemMessageOmitsCreateInstructionWithoutDraftSkillId() throws AGUIException {
        State state = new State();

        state.set("parameters", Map.of("intent", "create_skill"));

        SystemMessage systemMessage = buildAgent().createSystemMessage(state, List.of());

        assertThat(systemMessage.getContent()).doesNotContain(CREATE_INSTRUCTION);
    }

    @Test
    void testSystemMessageOmitsIntentWhenParametersAbsent() throws AGUIException {
        SystemMessage systemMessage = buildAgent().createSystemMessage(new State(), List.of());

        assertThat(systemMessage.getContent()).doesNotContain(CREATE_INSTRUCTION);
    }

    @Test
    void testSystemMessageOmitsIntentForAnotherIntent() throws AGUIException {
        State state = new State();

        state.set("parameters", Map.of("intent", "something_else"));

        SystemMessage systemMessage = buildAgent().createSystemMessage(state, List.of());

        assertThat(systemMessage.getContent()).doesNotContain(CREATE_INSTRUCTION);
    }

    @Test
    void testSystemMessageDoesNotContainLiteralFormatSpecifier() throws AGUIException {
        SystemMessage systemMessage = buildAgent().createSystemMessage(createSkillState(), List.of());

        assertThat(systemMessage.getContent()).doesNotContain("%n");
    }

    @Test
    void testSystemMessageOmitsCreateInstructionInAskMode() throws AGUIException {
        SystemMessage systemMessage = buildAgent("skills_ask").createSystemMessage(createSkillState(), List.of());

        assertThat(systemMessage.getContent()).doesNotContain(CREATE_INSTRUCTION);
    }

    private static SkillsSpringAIAgent buildAgent() throws AGUIException {
        return buildAgent("test");
    }

    private static SkillsSpringAIAgent buildAgent(String agentId) throws AGUIException {
        return SkillsSpringAIAgent.builder()
            .agentId(agentId)
            .chatModel(mock(ChatModel.class))
            .systemMessage("system")
            .state(new State())
            .build();
    }

    private static State createSkillState() {
        State state = new State();

        state.set("parameters", Map.of("intent", "create_skill", "skillId", "1061"));

        return state;
    }
}
