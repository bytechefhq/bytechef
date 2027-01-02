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

package com.bytechef.component.claude.code.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Option;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionDownload;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionSelector;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class ClaudeCodeSkillWriterTest {

    private static final String SKILL_MD = """
        ---
        name: release-notes
        description: Writes release notes.
        ---
        Group the changes by type.
        """;

    private static final AiSkillVersionSelector SELECTOR = new AiSkillVersionSelector("workflow", 5L, null);

    private final AiSkillFacade aiSkillFacade = mock(AiSkillFacade.class);

    @TempDir
    private Path skillsDirectory;

    @Test
    void testWriteWritesEveryFileOfEachSkillIntoItsOwnDirectory() throws Exception {
        mockSkill(1L, "Release Notes", zip(Map.of(
            "SKILL.md", SKILL_MD, "scripts/collect.py", "print('changes')", "templates/notes.txt", "## Changes")));
        mockSkill(2L, "Code Review", zip(Map.of("code-review/SKILL.md", SKILL_MD, "code-review/rules.md", "rules")));

        apply(List.of(1L, 2L));

        assertThat(skillsDirectory.resolve("release-notes/SKILL.md")).hasContent(SKILL_MD);
        assertThat(skillsDirectory.resolve("release-notes/scripts/collect.py")).hasContent("print('changes')");
        assertThat(skillsDirectory.resolve("release-notes/templates/notes.txt")).hasContent("## Changes");
        assertThat(skillsDirectory.resolve("code-review/SKILL.md")).hasContent(SKILL_MD);
        assertThat(skillsDirectory.resolve("code-review/rules.md")).hasContent("rules");
        assertThat(skillsDirectory.resolve("code-review/code-review")).doesNotExist();
    }

    @Test
    void testWriteNamesTheDirectoryAfterTheVersion() throws Exception {
        AiSkill renamedAiSkill = new AiSkill();

        renamedAiSkill.setId(1L);
        renamedAiSkill.setName("New Name");

        when(aiSkillFacade.getAiSkill(1L)).thenReturn(renamedAiSkill);

        mockSkill(1L, "Old Name", zip(Map.of("SKILL.md", SKILL_MD)));

        apply(List.of(1L));

        assertThat(skillsDirectory.resolve("old-name/SKILL.md")).hasContent(SKILL_MD);
        assertThat(skillsDirectory.resolve("new-name")).doesNotExist();
    }

    @Test
    void testWriteGivesSkillsWithTheSameDirectoryNameDistinctDirectories() throws Exception {
        mockSkill(1L, "Notes", zip(Map.of("SKILL.md", SKILL_MD)));
        mockSkill(2L, "notes", zip(Map.of("SKILL.md", SKILL_MD)));

        apply(List.of(1L, 2L));

        assertThat(skillsDirectory.resolve("notes/SKILL.md")).exists();
        assertThat(skillsDirectory.resolve("notes-2/SKILL.md")).exists();
    }

    @Test
    void testWriteRejectsAnArchiveWithoutSkillMd() throws Exception {
        mockSkill(1L, "Broken", zip(Map.of("README.md", "no skill here")));

        assertThatThrownBy(() -> apply(List.of(1L)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("has no SKILL.md");
    }

    @Test
    void testWriteRejectsPathTraversal() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();

        entries.put("SKILL.md", SKILL_MD);
        entries.put("../escaped.txt", "outside");

        mockSkill(1L, "Evil", zip(entries));

        assertThatThrownBy(() -> apply(List.of(1L)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("path traversal");

        assertThat(skillsDirectory.resolve("../escaped.txt")).doesNotExist();
    }

    @Test
    void testWriteWritesNothingWithoutSelectedSkills() throws Exception {
        apply(List.of());

        try (Stream<Path> paths = Files.list(skillsDirectory)) {
            assertThat(paths).isEmpty();
        }
    }

    @Test
    void testGetSkillOptionsListsEverySkillOfTheLibrary() {
        AiSkill releaseNotes = new AiSkill();

        releaseNotes.setId(1L);
        releaseNotes.setName("Release Notes");

        when(aiSkillFacade.getAiSkills()).thenReturn(List.of(releaseNotes));

        ClaudeCodeSkillWriter claudeCodeSkillWriter = new ClaudeCodeSkillWriter(aiSkillFacade);

        List<Option<Long>> options = claudeCodeSkillWriter.getSkillOptions(
            null, null, Map.of(), null, mock(ActionContext.class));

        assertThat(options).extracting(Option::getLabel, Option::getValue)
            .containsExactly(tuple("Release Notes", 1L));
    }

    @Test
    void testWriteAsksForThePinnedVersionOfASkill() throws Exception {
        byte[] bytes = zip(Map.of("SKILL.md", "pinned"));

        when(aiSkillFacade.getAiSkillVersionDownload(1L, new AiSkillVersionSelector("workflow", 5L, 3)))
            .thenReturn(new AiSkillVersionDownload("pinned", null, 3, bytes));
        mockSkill(2L, "latest", zip(Map.of("SKILL.md", "latest")));

        ClaudeCodeSkillWriter claudeCodeSkillWriter = new ClaudeCodeSkillWriter(aiSkillFacade);

        claudeCodeSkillWriter.write(List.of(1L, 2L), Map.of(1L, 3), SELECTOR, skillsDirectory);

        assertThat(skillsDirectory.resolve("pinned/SKILL.md")).hasContent("pinned");
        assertThat(skillsDirectory.resolve("latest/SKILL.md")).hasContent("latest");
    }

    private void apply(List<Long> skillIds) throws Exception {
        ClaudeCodeSkillWriter claudeCodeSkillWriter = new ClaudeCodeSkillWriter(aiSkillFacade);

        claudeCodeSkillWriter.write(skillIds, Map.of(), SELECTOR, skillsDirectory);
    }

    private void mockSkill(long id, String name, byte[] bytes) {
        when(aiSkillFacade.getAiSkillVersionDownload(id, SELECTOR))
            .thenReturn(new AiSkillVersionDownload(name, null, 1, bytes));
    }

    private static byte[] zip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(entry.getValue()
                    .getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }
        }

        return byteArrayOutputStream.toByteArray();
    }
}
