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

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiSkillArchiveTest {

    @Test
    void testParseFrontmatterStyles() {
        assertDescription("description: Plain text", "Plain text");
        assertDescription("description: \"Double \\\"quoted\\\"\"", "Double \"quoted\"");
        assertDescription("description: 'It''s quoted'", "It's quoted");
        assertDescription("description: >\n  First line\n  second line", "First line second line");
        assertDescription("description: |-\n  First line\n  second line", "First line\nsecond line");
        assertDescription("description: First line\n  second line", "First line second line");
        assertDescription("description: Use when: always", "Use when: always");
        assertDescription("description: 2026-12-31", "2026-12-31");
    }

    @Test
    void testParseFrontmatterIgnoresNestedFields() {
        Map<String, String> frontmatter = AiSkillArchive.parseFrontmatter(
            "---\nmetadata:\n  name: other\nname: notes\nallowed-tools: [Read, Write]\n---\nText");

        assertThat(frontmatter).containsExactly(Map.entry("name", "notes"));
    }

    @Test
    void testParseFrontmatterWithWindowsLineEndings() {
        assertThat(AiSkillArchive.parseFrontmatter("---\r\nname: notes\r\ndescription: Text\r\n---\r\nBody"))
            .containsEntry("name", "notes")
            .containsEntry("description", "Text");
    }

    @Test
    void testSyncReplacesABlockDescription() {
        String content = "---\nname: notes\ndescription: >\n  First line\n\n  second line\nlicense: MIT\n---\n\nText";

        assertThat(sync(content, "notes", "New")).isEqualTo(
            "---\nname: notes\ndescription: \"New\"\nlicense: MIT\n---\n\nText");
    }

    @Test
    void testSyncKeepsAnUnchangedFile() {
        String content = "---\nname: 'notes'\ndescription: >\n  First line\n  second line\n---\nText";

        assertThat(sync(content, "notes", "First line second line")).isEqualTo(content);
    }

    private static void assertDescription(String field, String description) {
        assertThat(AiSkillArchive.parseFrontmatter("---\nname: notes\n" + field + "\n---\nText"))
            .containsEntry("name", "notes")
            .containsEntry("description", description);
    }

    private static String sync(String content, String name, String description) {
        Map<String, byte[]> entries = new HashMap<>();

        entries.put("SKILL.md", content.getBytes(StandardCharsets.UTF_8));

        AiSkillArchive.syncSkillMdFrontmatter(entries, name, description);

        return new String(entries.get("SKILL.md"), StandardCharsets.UTF_8);
    }
}
