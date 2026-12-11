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

package com.bytechef.ai.copilot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.CopilotGenerationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * @author Ivica Cardic
 */
class CopilotAiSkillGeneratorTest {

    private static final String SKILL_MD = """
        ---
        name: meeting-notes
        description: Summarizes meeting notes
        ---

        # Meeting Notes
        """;

    private final ChatModel chatModel = mock(ChatModel.class);
    private final OverrideChatClientResolver overrideChatClientResolver = mock(OverrideChatClientResolver.class);
    private final CopilotAiSkillGeneratorImpl generator = new CopilotAiSkillGeneratorImpl(overrideChatClientResolver);

    @Test
    void testGenerateAiSkillInstructionsAsksTheEnvironmentModelToWriteTheBriefAsASkill() {
        when(overrideChatClientResolver.resolveDefaultChatModel(1)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(response(SKILL_MD));

        assertThat(generator.generateAiSkillInstructions("meeting notes", 1L)).isEqualTo(SKILL_MD.strip());

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);

        verify(chatModel).call(promptCaptor.capture());

        List<Message> messages = promptCaptor.getValue()
            .getInstructions();

        assertThat(messages).extracting(Message::getMessageType)
            .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(messages).extracting(Message::getText)
            .containsExactly(CopilotAiSkillGeneratorImpl.SYSTEM_PROMPT, "meeting notes");
    }

    @Test
    void testGenerateAiSkillInstructionsUnwrapsACodeFence() {
        when(overrideChatClientResolver.resolveDefaultChatModel(1)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(response("```markdown\n" + SKILL_MD + "```\n"));

        assertThat(generator.generateAiSkillInstructions("meeting notes", 1L)).isEqualTo(SKILL_MD.strip());
    }

    @Test
    void testGenerateAiSkillInstructionsFailsWhenTheModelReturnsNoSkill() {
        when(overrideChatClientResolver.resolveDefaultChatModel(1)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(response("I need more details first."));

        assertThatThrownBy(() -> generator.generateAiSkillInstructions("meeting notes", 1L))
            .isInstanceOf(CopilotGenerationException.class);
    }

    @Test
    void testGenerateAiSkillInstructionsFailsWithoutAnEnabledModel() {
        assertThatThrownBy(() -> generator.generateAiSkillInstructions("meeting notes", 1L))
            .isInstanceOf(ChatModelUnavailableException.class);
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
