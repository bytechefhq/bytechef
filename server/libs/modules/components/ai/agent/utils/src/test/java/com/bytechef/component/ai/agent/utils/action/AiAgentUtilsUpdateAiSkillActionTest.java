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

package com.bytechef.component.ai.agent.utils.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiAgentUtilsUpdateAiSkillActionTest {

    private final AiSkillFacade aiSkillFacade = mock(AiSkillFacade.class);

    @BeforeEach
    void beforeEach() {
        when(aiSkillFacade.getAiSkill(1L)).thenReturn(newAiSkill("old-name", "Old description"));
        when(aiSkillFacade.updateAiSkill(anyLong(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String name = invocation.getArgument(1);

                return newAiSkill(name == null ? "old-name" : name, invocation.getArgument(2));
            });
    }

    @Test
    void testPerformUpdatesNameDescriptionAndFilesInOneCall() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of(
                "id", 1L, "name", "new-name", "description", "New description",
                "files", List.of(
                    Map.of("path", "SKILL.md", "content", "Do things."),
                    Map.of("path", "a.txt", "content", "A"))));

        Object result = AiAgentUtilsUpdateAiSkillAction.perform(inputParameters, aiSkillFacade);

        assertThat(result).isEqualTo(Map.of("id", 1L, "name", "new-name", "description", "New description"));

        verify(aiSkillFacade).updateAiSkill(
            1L, "new-name", "New description",
            Map.of(
                "SKILL.md", "---\nname: new-name\ndescription: New description\n---\nDo things.",
                "a.txt", "A"));
        verifyNoMoreInteractions(aiSkillFacade);
    }

    @Test
    void testPerformPassesNullsWhenOnlyFilesAreGiven() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of("id", 1L, "files", List.of(Map.of("path", "a.txt", "content", "A"))));

        AiAgentUtilsUpdateAiSkillAction.perform(inputParameters, aiSkillFacade);

        verify(aiSkillFacade).updateAiSkill(1L, null, null, Map.of("a.txt", "A"));
        verifyNoMoreInteractions(aiSkillFacade);
    }

    @Test
    void testPerformPassesANullNameWhenOnlyTheDescriptionIsGiven() {
        Parameters inputParameters = MockParametersFactory.create(Map.of("id", 1L, "description", "New description"));

        AiAgentUtilsUpdateAiSkillAction.perform(inputParameters, aiSkillFacade);

        verify(aiSkillFacade).updateAiSkill(1L, null, "New description", Map.of());
        verifyNoMoreInteractions(aiSkillFacade);
    }

    @Test
    void testPerformBuildsFrontmatterFromTheCurrentSkillWhenOnlyFilesAreGiven() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of("id", 1L, "files", List.of(Map.of("path", "SKILL.md", "content", "Do things."))));

        AiAgentUtilsUpdateAiSkillAction.perform(inputParameters, aiSkillFacade);

        verify(aiSkillFacade).updateAiSkill(
            1L, null, null,
            Map.of("SKILL.md", "---\nname: old-name\ndescription: Old description\n---\nDo things."));
    }

    @Test
    void testPerformChangesNothingWithoutInput() {
        Parameters inputParameters = MockParametersFactory.create(Map.of("id", 1L));

        Object result = AiAgentUtilsUpdateAiSkillAction.perform(inputParameters, aiSkillFacade);

        assertThat(result).isEqualTo(Map.of("id", 1L, "name", "old-name", "description", "Old description"));

        verify(aiSkillFacade).getAiSkill(1L);
        verifyNoMoreInteractions(aiSkillFacade);
    }

    private static AiSkill newAiSkill(String name, String description) {
        AiSkill aiSkill = new AiSkill();

        aiSkill.setDescription(description);
        aiSkill.setId(1L);
        aiSkill.setName(name);

        return aiSkill;
    }
}
