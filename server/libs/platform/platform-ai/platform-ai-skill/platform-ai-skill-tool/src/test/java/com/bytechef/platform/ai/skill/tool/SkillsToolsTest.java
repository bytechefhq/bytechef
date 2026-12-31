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

package com.bytechef.platform.ai.skill.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade.RestoreResult;
import com.bytechef.platform.ai.skill.tool.SkillsTools.AiSkillVersionInfo;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SkillsToolsTest {

    private final AiSkillVersionFacade aiSkillVersionFacade = mock(AiSkillVersionFacade.class);
    private final SkillsTools skillsTools = new SkillsTools(mock(AiSkillFacade.class), aiSkillVersionFacade);

    @Test
    void testGetAiSkillVersions() {
        AiSkillVersion aiSkillVersion = mock(AiSkillVersion.class);

        when(aiSkillVersion.getVersion()).thenReturn(2);
        when(aiSkillVersion.getName()).thenReturn("notes");
        when(aiSkillVersion.getRestoredFromVersion()).thenReturn(1);
        when(aiSkillVersion.getCreatedBy()).thenReturn("ana");
        when(aiSkillVersionFacade.getAiSkillVersions(7)).thenReturn(List.of(aiSkillVersion));

        assertThat(skillsTools.getAiSkillVersions(7)).containsExactly(
            new AiSkillVersionInfo(2, "notes", null, 1, "ana", null));
    }

    @Test
    void testRestoreAiSkillVersion() {
        RestoreResult restoreResult = new RestoreResult(mock(AiSkill.class), 3, true);

        when(aiSkillVersionFacade.restoreAiSkillVersion(7, 1)).thenReturn(restoreResult);

        assertThat(skillsTools.restoreAiSkillVersion(7, 1)).isSameAs(restoreResult);
    }

    @Test
    void testFailuresBecomeToolErrors() {
        when(aiSkillVersionFacade.getAiSkillVersions(7)).thenThrow(new IllegalArgumentException("AiSkill not found"));
        when(aiSkillVersionFacade.restoreAiSkillVersion(7, 9))
            .thenThrow(new IllegalArgumentException("Version 9 does not exist"));

        assertThatThrownBy(() -> skillsTools.getAiSkillVersions(7))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("AiSkill not found");
        assertThatThrownBy(() -> skillsTools.restoreAiSkillVersion(7, 9))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("Version 9 does not exist");
    }
}
