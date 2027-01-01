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

package com.bytechef.platform.ai.skill.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiSkillPinUtilsTest {

    @Test
    void testReadsTheVersionOfEachSkill() {
        Map<String, Object> parameters = Map.of(
            "skills", List.of(1, 2),
            "skillVersions", List.of(Map.of("skillId", 1, "version", 3), Map.of("skillId", "2", "version", "4")));

        assertThat(AiSkillPinUtils.getPinnedVersions(parameters)).isEqualTo(Map.of(1L, 3, 2L, 4));
    }

    @Test
    void testReadsWholeNumbersWithADecimalPoint() {
        Map<String, Object> parameters = Map.of(
            "skillVersions", List.of(Map.of("skillId", 1.0, "version", 3.0)));

        assertThat(AiSkillPinUtils.getPinnedVersions(parameters)).isEqualTo(Map.of(1L, 3));
    }

    @Test
    void testIsEmptyWithoutVersions() {
        assertThat(AiSkillPinUtils.getPinnedVersions(Map.of("skills", List.of(1)))).isEmpty();
    }

    @Test
    void testRejectsUnreadableEntries() {
        List<Object> unreadableEntries = List.of(
            Map.of(), Map.of("skillId", 1), Map.of("version", 3), "text", Map.of("skillId", "a", "version", 3),
            Map.of("skillId", 1, "version", "latest"), Map.of("skillId", 1, "version", 0),
            Map.of("skillId", 1, "version", 3_000_000_000L), Map.of("skillId", 1, "version", 2.5),
            Map.of("skillId", 1.5, "version", 2), Map.of("skillId", 1, "version", Double.NaN));

        for (Object unreadableEntry : unreadableEntries) {
            Map<String, Object> parameters = Map.of(
                "skillVersions", List.of(Map.of("skillId", 2, "version", 4), unreadableEntry));

            assertThat(AiSkillPinUtils.hasUnreadableVersions(parameters)).isTrue();
            assertThat(AiSkillPinUtils.getReadablePinnedVersions(parameters)).isEqualTo(Map.of(2L, 4));
            assertThatThrownBy(() -> AiSkillPinUtils.getPinnedVersions(parameters))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("without a version number");
        }
    }

    @Test
    void testRejectsVersionsThatAreNotAList() {
        assertThat(AiSkillPinUtils.hasUnreadableVersions(Map.of("skillVersions", "text"))).isTrue();
    }
}
