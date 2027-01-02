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

package com.bytechef.platform.ai.skill.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.SkillArchiveConstants;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillFacadeIntTest {

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @MockitoSpyBean
    private AiSkillFileStorage aiSkillFileStorage;

    @Autowired
    private Path aiSkillFileStorageBaseDirectory;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @MockitoSpyBean
    private AiSkillService aiSkillService;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void afterEach() {
        aiSkillRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @Test
    void testCreateAiSkill() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        AiSkill result = aiSkillFacade.createAiSkill("test-skill", "A test skill", "test.skill", zipBytes);

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("test-skill");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("A test skill");

        FileEntry skillFile = persistedAiSkill.getSkillFile();

        assertThat(skillFile.getName()).isEqualTo("test.skill");
        assertThat(aiSkillFileStorage.readAiSkillFileBytes(skillFile)).isEqualTo(zipBytes);
    }

    @Test
    void testCreateAiSkillWithFrontmatterOverride() {
        String skillMdContent =
            "---\nname: frontmatter-name\ndescription: Frontmatter Description\n---\n\nInstructions";

        AiSkill result = aiSkillFacade.createAiSkill(
            "original-name", "Original Description", "test.skill", createZipBytes("SKILL.md", skillMdContent));

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("frontmatter-name");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Frontmatter Description");
    }

    @Test
    void testCreateAiSkillFromInstructions() {
        AiSkill result = aiSkillFacade.createAiSkillFromInstructions(
            "my-skill", "My description", "Do something useful");

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("my-skill");

        FileEntry skillFile = persistedAiSkill.getSkillFile();

        assertThat(skillFile.getName()).isEqualTo("my-skill.skill");

        Map<String, String> entries = readStoredZipEntries(persistedAiSkill);

        assertThat(entries).containsOnlyKeys("SKILL.md");

        String content = entries.get("SKILL.md");

        assertThat(content).contains("---", "name: \"my-skill\"", "description: \"My description\"",
            "Do something useful");
    }

    @Test
    void testCreateAiSkillFromInstructionsAdoptsFrontmatter() {
        String instructions = """
            ---
            name: customer-refunds
            description: Rules for issuing refunds. Use when a customer asks for one.
            ---

            # Refund Policy

            Escalate anything over 500.
            """;

        AiSkill result = aiSkillFacade.createAiSkillFromInstructions("refund-policy", null, instructions);

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("customer-refunds");
        assertThat(persistedAiSkill.getDescription())
            .isEqualTo("Rules for issuing refunds. Use when a customer asks for one.");

        FileEntry skillFile = persistedAiSkill.getSkillFile();

        assertThat(skillFile.getName()).isEqualTo("customer-refunds.skill");

        String content = readStoredZipEntries(persistedAiSkill).get("SKILL.md");

        assertThat(content)
            .contains(
                "name: \"customer-refunds\"",
                "description: \"Rules for issuing refunds. Use when a customer asks for one.\"",
                "# Refund Policy")
            .doesNotContain("name: customer-refunds");
    }

    @Test
    void testCreateAiSkillWithSpacesAndUppercaseInNameSucceeds() {
        AiSkill result = aiSkillFacade.createAiSkill(
            "Test Skill", null, "test.skill", createZipBytes("SKILL.md", "content"));

        assertThat(findPersisted(result).getName()).isEqualTo("Test Skill");
    }

    @Test
    void testCreateAiSkillRejectsConsecutiveSpaces() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill("Test  Skill", null, "test.skill", zipBytes))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiSkillRepository.count()).isZero();
    }

    @Test
    void testCreateAiSkillRejectsLeadingSpace() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill(" skill", null, "test.skill", zipBytes))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiSkillRepository.count()).isZero();
    }

    @Test
    void testCreateAiSkillRejectsSpecialCharacters() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill("skill@name", null, "test.skill", zipBytes))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiSkillRepository.count()).isZero();
    }

    @Test
    void testCreateAiSkillWithBlankNameThrows() {
        assertThatThrownBy(() -> aiSkillFacade.createAiSkill("", "desc", "test.skill", new byte[0]))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAiSkillFromInstructionsWithBlankNameThrows() {
        assertThatThrownBy(() -> aiSkillFacade.createAiSkillFromInstructions("", "desc", "instructions"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAiSkillFromInstructionsWithBlankInstructionsThrows() {
        assertThatThrownBy(() -> aiSkillFacade.createAiSkillFromInstructions("name", "desc", ""))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAiSkillFromInstructionsWithAdditionalFiles() {
        Map<String, String> additionalFiles = Map.of(
            "scripts/extract.py", "print('hello')",
            "references/REFERENCE.md", "# Reference");

        AiSkill result = aiSkillFacade.createAiSkillFromInstructions(
            "my-skill", "My description", "Do something useful", additionalFiles);

        Map<String, String> entries = readStoredZipEntries(findPersisted(result));

        assertThat(entries).containsKey("SKILL.md");
        assertThat(entries).containsEntry("scripts/extract.py", "print('hello')");
        assertThat(entries).containsEntry("references/REFERENCE.md", "# Reference");
    }

    @Test
    void testCreateAiSkillFromInstructionsRejectsPathTraversalInAdditionalFiles() {
        assertThatThrownBy(() -> aiSkillFacade.createAiSkillFromInstructions(
            "my-skill", null, "instructions", Map.of("../etc/passwd", "bad content")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiSkillRepository.count()).isZero();
    }

    @Test
    void testCreateAiSkillFromInstructionsRejectsAbsolutePathInAdditionalFiles() {
        assertThatThrownBy(() -> aiSkillFacade.createAiSkillFromInstructions(
            "my-skill", null, "instructions", Map.of("/absolute/path.txt", "bad content")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(aiSkillRepository.count()).isZero();
    }

    @Test
    void testCreateAdditionalFilesInSkill() {
        AiSkill aiSkill = saveSkill(
            "my-skill", createZipBytes("SKILL.md", "---\nname: \"my-skill\"\ndescription: \"\"\n---\n\nInstructions"));

        FileEntry oldFileEntry = aiSkill.getSkillFile();

        Map<String, String> additionalFiles = Map.of(
            "scripts/run.py", "print('running')",
            "references/REFERENCE.md", "# Ref");

        AiSkill result = aiSkillFacade.createAdditionalFilesInSkill(aiSkill.getId(), additionalFiles);

        AiSkill persistedAiSkill = findPersisted(result);

        FileEntry newFileEntry = persistedAiSkill.getSkillFile();

        assertThat(newFileEntry).isNotEqualTo(oldFileEntry);
        assertThat(newFileEntry.getName()).isEqualTo("my-skill.skill");

        Map<String, String> entries = readStoredZipEntries(persistedAiSkill);

        assertThat(entries).containsKey("SKILL.md");
        assertThat(entries).containsEntry("scripts/run.py", "print('running')");
        assertThat(entries).containsEntry("references/REFERENCE.md", "# Ref");
    }

    @Test
    void testCreateAdditionalFilesInSkillRejectsPathTraversal() {
        assertThatThrownBy(() -> aiSkillFacade.createAdditionalFilesInSkill(1L, Map.of("../etc/passwd", "bad")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAdditionalFilesInSkillRejectsAbsolutePath() {
        assertThatThrownBy(() -> aiSkillFacade.createAdditionalFilesInSkill(1L, Map.of("/etc/passwd", "bad")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAdditionalFilesInSkillRejectsEmptyMap() {
        assertThatThrownBy(() -> aiSkillFacade.createAdditionalFilesInSkill(1L, Map.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateAiSkillGeneratesUniqueNameOnConflict() {
        saveSkill("duplicate", createZipBytes("SKILL.md", "content"));

        AiSkill result = aiSkillFacade.createAiSkill(
            "duplicate", null, "test.skill", createZipBytes("SKILL.md", "content"));

        assertThat(findPersisted(result).getName()).isEqualTo("duplicate-2");
    }

    @Test
    void testDeleteAiSkillDeletesDbThenFileAfterCommit() {
        AiSkill aiSkill = saveSkill("test-skill", createZipBytes("SKILL.md", "content"));

        FileEntry fileEntry = aiSkill.getSkillFile();

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiSkillFacade.deleteAiSkill(aiSkill.getId());

            transactionStatus.setRollbackOnly();
        });

        assertThat(aiSkillRepository.findById(aiSkill.getId())).isPresent();
        assertThat(aiSkillFileStorage.readAiSkillFileBytes(fileEntry)).isNotEmpty();

        aiSkillFacade.deleteAiSkill(aiSkill.getId());

        assertThat(aiSkillRepository.findById(aiSkill.getId())).isEmpty();
        assertThatThrownBy(() -> aiSkillFileStorage.readAiSkillFileBytes(fileEntry))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void testGetAiSkillFileContent() {
        AiSkill aiSkill = saveSkill("test-skill", createZipBytes("docs/README.md", "Hello from the skill!"));

        String content = aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "docs/README.md");

        assertThat(content).isEqualTo("Hello from the skill!");
    }

    @Test
    void testGetAiSkillFileContentFindsLowercaseSkillMd() {
        AiSkill aiSkill = saveSkill(
            "lowercase-skill",
            createZipBytes("skill.md", "---\nname: \"lowercase-skill\"\ndescription: \"d\"\n---\n\nDo X."));

        String content = aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "SKILL.md");

        assertThat(content).contains("Do X.");
    }

    @Test
    void testUpdateAiSkillKeepsSingleSkillMdEntryWhenArchiveNamesItInLowercase() {
        AiSkill aiSkill = saveSkill(
            "lowercase-rename",
            createZipBytes("skill.md", "---\nname: \"lowercase-rename\"\ndescription: \"d\"\n---\n\nDo X."));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "renamed-skill", "d");

        Map<String, String> entries = readStoredZipEntries(findPersisted(result));

        List<String> skillMdEntryNames = entries.keySet()
            .stream()
            .filter(entryName -> entryName.equalsIgnoreCase("SKILL.md"))
            .toList();

        assertThat(skillMdEntryNames).containsExactly("skill.md");
        assertThat(entries.get("skill.md")).contains("name: \"renamed-skill\"");
    }

    @Test
    void testGetAiSkillFileContentWithPathTraversal() {
        assertThatThrownBy(() -> aiSkillFacade.getAiSkillFileContent(1L, "../etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("path traversal");
    }

    @Test
    void testGetAiSkillFilePaths() {
        AiSkill aiSkill = saveSkill(
            "test-skill",
            createZipBytesWithEntries(
                new String[] {
                    "SKILL.md", "src/", "src/main.py", "../sneaky.txt", "/absolute.txt", "docs/guide.md"
                }));

        List<String> paths = aiSkillFacade.getAiSkillFilePaths(aiSkill.getId());

        assertThat(paths).isEqualTo(List.of("SKILL.md", "src/main.py", "docs/guide.md"));
    }

    @Test
    void testRemoveFileInSkill() {
        AiSkill aiSkill = saveSkill(
            "my-skill", createZipBytesWithEntries(new String[] {
                "SKILL.md", "scripts/run.py"
            }));

        AiSkill result = aiSkillFacade.removeFileInSkill(aiSkill.getId(), "scripts/run.py");

        AiSkill persistedAiSkill = findPersisted(result);

        FileEntry skillFile = persistedAiSkill.getSkillFile();

        assertThat(skillFile.getName()).isEqualTo("my-skill.skill");

        Map<String, String> entries = readStoredZipEntries(persistedAiSkill);

        assertThat(entries).containsKey("SKILL.md");
        assertThat(entries).doesNotContainKey("scripts/run.py");
    }

    @Test
    void testRemoveFileInSkillRejectsPathTraversal() {
        assertThatThrownBy(() -> aiSkillFacade.removeFileInSkill(1L, "../etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testRemoveFileInSkillRejectsAbsolutePath() {
        assertThatThrownBy(() -> aiSkillFacade.removeFileInSkill(1L, "/etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testRemoveFileInSkillRejectsBlankPath() {
        assertThatThrownBy(() -> aiSkillFacade.removeFileInSkill(1L, " "))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testRemoveFileInSkillRejectsSkillMd() {
        assertThatThrownBy(() -> aiSkillFacade.removeFileInSkill(1L, "SKILL.md"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testRemoveFileInSkillFileNotFoundThrows() {
        AiSkill aiSkill = saveSkill("my-skill", createZipBytes("SKILL.md", "content"));

        assertThatThrownBy(() -> aiSkillFacade.removeFileInSkill(aiSkill.getId(), "nonexistent.txt"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("File not found");

        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
    }

    @Test
    void testUpdateAiSkill() {
        AiSkill aiSkill = saveSkill("original-name", createZipBytes("SKILL.md", "content"));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "updated-name", "Updated Description");

        assertThat(result.getName()).isEqualTo("updated-name");

        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getName()).isEqualTo("updated-name");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Updated Description");
    }

    @Test
    void testUpdateAiSkillWithBlankNameThrows() {
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(1L, "", "description"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testToSkillFilenameConvertsZipToSkill() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        AiSkill result = aiSkillFacade.createAiSkill("test-skill", null, "uploaded.zip", zipBytes);

        FileEntry skillFile = findPersisted(result).getSkillFile();

        assertThat(skillFile.getName()).isEqualTo("uploaded.skill");
        assertThat(aiSkillFileStorage.readAiSkillFileBytes(skillFile)).isEqualTo(zipBytes);
    }

    @Test
    void testCreateAiSkillRejectsOversizedFile() {
        byte[] oversizedBytes = new byte[10 * 1024 * 1024 + 1];

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill("Test", null, "test.zip", oversizedBytes))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("maximum allowed size");
    }

    @Test
    void testCreateAiSkillRejectsInvalidZip() {
        byte[] notAZip = "this is not a zip file".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill("Test", null, "test.zip", notAZip))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("not a valid zip archive");
    }

    @Test
    void testCreateAiSkillFromInstructionsEscapesYamlSpecialCharactersInDescription() {
        AiSkill result = aiSkillFacade.createAiSkillFromInstructions(
            "evil-skill", "desc with \"quotes\"\n---\ninjected: true", "instructions");

        String content = readStoredZipEntries(findPersisted(result)).get("SKILL.md");

        assertThat(content)
            .contains("description: \"desc with \\\"quotes\\\"\\n---\\ninjected: true\"")
            .doesNotContain("\ninjected: true");
    }

    @Test
    void testUpdateAiSkillDuplicateNameThrows() {
        saveSkill("existing-name", createZipBytes("SKILL.md", "content"));

        AiSkill aiSkill = saveSkill("other-name", createZipBytes("SKILL.md", "content"));

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(aiSkill.getId(), "existing-name", "description"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("already exists");

        assertThat(findPersisted(aiSkill).getName()).isEqualTo("other-name");
    }

    @Test
    void testCreateAiSkillCleansUpFileOnRollback() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        AiSkill rolledBackAiSkill = transactionTemplate.execute(transactionStatus -> {
            AiSkill aiSkill = aiSkillFacade.createAiSkill("test-skill", null, "test.skill", zipBytes);

            assertThat(aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile())).isEqualTo(zipBytes);

            transactionStatus.setRollbackOnly();

            return aiSkill;
        });

        assertThat(rolledBackAiSkill).isNotNull();
        assertThat(aiSkillRepository.count()).isZero();
        assertThatThrownBy(() -> aiSkillFileStorage.readAiSkillFileBytes(rolledBackAiSkill.getSkillFile()))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void testCreateAiSkillRetriesOnDataIntegrityViolation() {
        saveSkill("test-skill", createZipBytes("SKILL.md", "content"));

        // Simulates a concurrent insert of the same name between the existence check and the INSERT: the first
        // existence check misses the row, so the INSERT hits the real uk_agent_skill_name constraint. The facade
        // recognises the unique violation and retries, but Postgres has already aborted the transaction, so the
        // retry's existence check fails with SQLState 25P02 and nothing is persisted.
        doReturn(false)
            .doCallRealMethod()
            .when(aiSkillService)
            .existsByName("test-skill");

        assertThatThrownBy(() -> aiSkillFacade.createAiSkill(
            "test-skill", null, "test.skill", createZipBytes("SKILL.md", "content")))
                .isInstanceOf(UncategorizedSQLException.class)
                .hasMessageContaining("current transaction is aborted");

        verify(aiSkillService, times(2)).existsByName("test-skill");

        assertThat(aiSkillService.existsByName("test-skill-2")).isFalse();
    }

    @Test
    void testUpdateAiSkillNonNameConstraintViolationPropagates() {
        AiSkill aiSkill = saveSkill("valid-name", createZipBytes("SKILL.md", "content"));

        doThrow(new DataIntegrityViolationException(
            "foreign key constraint violated", new SQLException("referential integrity violation", "23503")))
                .when(aiSkillService)
                .updateAiSkill(eq(aiSkill.getId()), eq("valid-name"), eq("description"), any(FileEntry.class));

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(aiSkill.getId(), "valid-name", "description"))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testCreateAiSkillWithNoFrontmatterUsesProvidedName() {
        AiSkill result = aiSkillFacade.createAiSkill(
            "provided-name", "Provided Desc", "test.skill",
            createZipBytes("SKILL.md", "Just some instructions without frontmatter"));

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("provided-name");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Provided Desc");
    }

    @Test
    void testCreateAiSkillWithUnclosedFrontmatterUsesProvidedName() {
        AiSkill result = aiSkillFacade.createAiSkill(
            "provided-name", "Provided Desc", "test.skill",
            createZipBytes("SKILL.md", "---\nname: Unclosed\nInstructions without closing delimiter"));

        AiSkill persistedAiSkill = findPersisted(result);

        assertThat(persistedAiSkill.getName()).isEqualTo("provided-name");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Provided Desc");
    }

    @Test
    void testGenerateUniqueNameTimestampFallback() {
        byte[] zipBytes = createZipBytes("SKILL.md", "content");

        saveSkill("popular", zipBytes);

        for (int suffix = 2; suffix <= 100; suffix++) {
            saveSkill("popular-" + suffix, zipBytes);
        }

        AiSkill result = aiSkillFacade.createAiSkill("popular", null, "test.skill", zipBytes);

        assertThat(findPersisted(result).getName()).matches("popular-\\d{13,}");
    }

    @Test
    void testGetAiSkillFileContentWithAbsolutePathThrows() {
        assertThatThrownBy(() -> aiSkillFacade.getAiSkillFileContent(1L, "/etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("path traversal");
    }

    @Test
    void testGetAiSkillFileContentFileNotFound() {
        AiSkill aiSkill = saveSkill("test-skill", createZipBytes("SKILL.md", "content"));

        assertThatThrownBy(() -> aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "nonexistent.txt"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("File not found");
    }

    @Test
    void testCreateAiSkillCreatesVersionOne() {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "versioned", "First", "versioned.skill", createZipBytes("SKILL.md", "content"));

        List<AiSkillVersion> aiSkillVersions = findVersions(aiSkill);

        assertThat(aiSkillVersions).hasSize(1);

        AiSkillVersion aiSkillVersion = aiSkillVersions.getFirst();

        assertThat(aiSkillVersion.getVersion()).isEqualTo(1);
        assertThat(aiSkillVersion.getName()).isEqualTo("versioned");
        assertThat(aiSkillVersion.getDescription()).isEqualTo("First");
        assertThat(aiSkillVersion.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
        assertThat(aiSkillVersion.getContentHash()).matches("[0-9a-f]{64}");
        assertThat(aiSkillVersion.getRestoredFromVersion()).isNull();
        assertThat(aiSkillVersion.isDeleted()).isFalse();
        assertThat(aiSkillVersion.getCreatedBy()).isEqualTo("system");
    }

    @Test
    void testEachContentChangeCreatesOneVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("changes", "First", "Do things.");

        long id = aiSkill.getId();

        aiSkillFacade.updateAiSkillContent(id, null, "---\nname: changes\n---\nDo other things.");

        assertThat(findVersionNumbers(aiSkill)).containsExactly(2, 1);

        aiSkillFacade.createAdditionalFilesInSkill(id, Map.of("a.txt", "A", "b.txt", "B"));

        assertThat(findVersionNumbers(aiSkill)).containsExactly(3, 2, 1);

        aiSkillFacade.removeFileInSkill(id, "a.txt");

        assertThat(findVersionNumbers(aiSkill)).containsExactly(4, 3, 2, 1);

        aiSkillFacade.updateAiSkill(id, "changes", "Second");

        assertThat(findVersionNumbers(aiSkill)).containsExactly(5, 4, 3, 2, 1);
        assertThat(findVersions(aiSkill))
            .extracting(AiSkillVersion::getDescription)
            .containsExactly("Second", "First", "First", "First", "First");
    }

    @Test
    void testRenameCreatesOneVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("before", "First", "Do things.");

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", "First");

        assertThat(result.getName()).isEqualTo("after");
        assertThat(findVersions(aiSkill))
            .extracting(AiSkillVersion::getName)
            .containsExactly("after", "before");
        assertThat(readStoredZipEntries(result).get("SKILL.md")).contains("name: \"after\"");
    }

    @Test
    void testRenameUpdatesSkillMdInAFolder() {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "before", null, "before.skill",
            createZipBytes(
                orderedMap(
                    "before/examples/nested/SKILL.md", "---\nname: nested\n---\nNested.",
                    "before/SKILL.md", "---\nname: before\n---\nDo things.")));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", null);

        Map<String, String> entries = readStoredZipEntries(result);

        assertThat(entries).containsOnlyKeys("before/examples/nested/SKILL.md", "before/SKILL.md");
        assertThat(entries.get("before/SKILL.md")).contains("name: \"after\"", "Do things.");
        assertThat(entries.get("before/examples/nested/SKILL.md")).contains("name: nested");
        assertThat(findVersionNumbers(aiSkill)).containsExactly(2, 1);
    }

    @Test
    void testRenamePrefersTheExactSkillMdName() {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "before", null, "before.skill",
            createZipBytes(
                orderedMap(
                    "skill.md", "---\nname: before\n---\nLowercase.",
                    "folder/SKILL.md", "---\nname: before\n---\nExact.")));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", null);

        Map<String, String> entries = readStoredZipEntries(result);

        assertThat(entries.get("folder/SKILL.md")).contains("name: \"after\"", "Exact.");
        assertThat(entries.get("skill.md")).contains("name: before", "Lowercase.");
    }

    @Test
    void testRenameOfAnArchiveWithoutSkillMdSucceeds() {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "before", null, "before.skill", createZipBytes("notes.txt", "Notes"));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", null);

        assertThat(findPersisted(result).getName()).isEqualTo("after");
        assertThat(readStoredZipEntries(result)).containsOnly(Map.entry("notes.txt", "Notes"));
        assertThat(findVersionNumbers(aiSkill)).containsExactly(2, 1);
    }

    @Test
    void testRenameFailsWhenTheArchiveCannotBeRead() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("before", null, "Do things.");

        aiSkillFileStorage.deleteAiSkillFile(aiSkill.getSkillFile());

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", null))
            .isInstanceOf(RuntimeException.class);

        assertThat(findPersisted(aiSkill).getName()).isEqualTo("before");
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testUnchangedSaveCreatesNoVersion() throws IOException {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "unchanged", null, "unchanged.skill",
            createZipBytes(
                orderedMap(
                    "SKILL.md", "---\nname: unchanged\ndescription: First\n---\n\nDo things.",
                    "a.txt", "A")));

        long id = aiSkill.getId();

        for (int round = 0; round < 2; round++) {
            List<Path> storedFiles = findStoredFiles();

            aiSkillFacade.updateAiSkill(id, "unchanged", "First");
            aiSkillFacade.updateAiSkillContent(id, "a.txt", "A");
            aiSkillFacade.createAdditionalFilesInSkill(id, Map.of("a.txt", "A"));

            AiSkill result = aiSkillFacade.updateAiSkill(id, "unchanged", "First", Map.of("a.txt", "A"));

            assertThat(result.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
            assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
            assertThat(findStoredFiles()).isEqualTo(storedFiles);

            AiSkillVersion aiSkillVersion = findVersions(aiSkill).getFirst();

            aiSkillVersion.setContentHash(null);

            aiSkillVersionRepository.save(aiSkillVersion);
        }

        assertThat(findVersions(aiSkill).getFirst()
            .getContentHash()).isNull();
    }

    @Test
    void testUpdateWithSeveralFilesCreatesOneVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("before", "First", "Do things.");

        AiSkill result = aiSkillFacade.updateAiSkill(
            aiSkill.getId(), "after", "Second",
            Map.of("SKILL.md", "---\nname: other\n---\nDo other things.", "a.txt", "A", "b.txt", "B"));

        assertThat(result.getName()).isEqualTo("after");
        assertThat(result.getDescription()).isEqualTo("Second");

        Map<String, String> entries = readStoredZipEntries(findPersisted(aiSkill));

        assertThat(entries).containsOnlyKeys("SKILL.md", "a.txt", "b.txt");
        assertThat(entries.get("SKILL.md"))
            .contains("name: \"after\"", "description: \"Second\"", "Do other things.");
        assertThat(findVersions(aiSkill))
            .extracting(AiSkillVersion::getName)
            .containsExactly("after", "before");
    }

    @Test
    void testUpdateWithOnlyFilesKeepsTheSuppliedSkillMd() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("kept", "First", "Do things.");

        String skillMdContent = "---\nname: kept\ndescription: Another\n---\nDo other things.";

        AiSkill result = aiSkillFacade.updateAiSkill(
            aiSkill.getId(), null, null, Map.of("SKILL.md", skillMdContent, "a.txt", "A"));

        assertThat(result.getName()).isEqualTo("kept");

        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getName()).isEqualTo("kept");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("First");
        assertThat(readStoredZipEntries(persistedAiSkill))
            .containsOnly(Map.entry("SKILL.md", skillMdContent), Map.entry("a.txt", "A"));
        assertThat(findVersionNumbers(aiSkill)).containsExactly(2, 1);
    }

    @Test
    void testUpdateWithOnlyFilesAfterARenameKeepsTheNewName() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("before", "First", "Do things.");

        aiSkillFacade.updateAiSkill(aiSkill.getId(), "after", "Second");
        aiSkillFacade.updateAiSkill(aiSkill.getId(), null, null, Map.of("a.txt", "A"));

        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getName()).isEqualTo("after");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Second");

        AiSkillVersion aiSkillVersion = findVersions(aiSkill).getFirst();

        assertThat(aiSkillVersion.getVersion()).isEqualTo(3);
        assertThat(aiSkillVersion.getName()).isEqualTo("after");
        assertThat(aiSkillVersion.getDescription()).isEqualTo("Second");
    }

    @Test
    void testUpdateWithOnlyADescriptionKeepsTheName() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("kept", "First", "Do things.");

        aiSkillFacade.updateAiSkill(aiSkill.getId(), null, "Second", Map.of());

        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getName()).isEqualTo("kept");
        assertThat(persistedAiSkill.getDescription()).isEqualTo("Second");
        assertThat(readStoredZipEntries(persistedAiSkill).get("SKILL.md"))
            .contains("name: \"kept\"", "description: \"Second\"");
        assertThat(findVersionNumbers(aiSkill)).containsExactly(2, 1);
    }

    @Test
    void testUpdateWithoutAnyInputCreatesNoVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("kept", "First", "Do things.");

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), null, null, Map.of());

        assertThat(result.getName()).isEqualTo("kept");
        assertThat(result.getDescription()).isEqualTo("First");
        assertThat(result.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testUpdateWithFilesRejectsInvalidInput() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("guarded", null, "Do things.");

        long id = aiSkill.getId();

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "not@valid", null, Map.of("a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "", null, Map.of("a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "guarded", "d".repeat(1025), Map.of("a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "guarded", null, Map.of("../a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "guarded", null, Map.of("a.txt", " ")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(id, "guarded", null, Map.of("SKILL.md", "No header")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
            () -> aiSkillFacade.updateAiSkill(
                id, "guarded", null, Map.of("a.txt", "A".repeat(SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE + 1))))
                    .isInstanceOf(IllegalArgumentException.class);

        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testUnchangedSaveOfAnArchiveWithAnOversizedEntryCreatesNoVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "oversized", null, "oversized.skill",
            createZipBytes("a.txt", "A".repeat(SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE + 100)));

        AiSkill result = aiSkillFacade.updateAiSkill(aiSkill.getId(), "oversized", null);

        assertThat(result.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testCreateRejectsTooManyEntries() throws IOException {
        String[] entryNames = new String[SkillArchiveConstants.MAX_ZIP_ENTRIES + 1];

        entryNames[0] = "SKILL.md";

        for (int index = 1; index < entryNames.length; index++) {
            entryNames[index] = "file-" + index;
        }

        List<Path> storedFiles = findStoredFiles();

        assertThatThrownBy(
            () -> aiSkillFacade.createAiSkill(
                "crowded", null, "crowded.skill", createZipBytesWithEntries(entryNames)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Skill archive exceeds maximum allowed number of entries (10000)");

        assertThat(aiSkillRepository.count()).isZero();
        assertThat(aiSkillVersionRepository.count()).isZero();
        assertThat(findStoredFiles()).isEqualTo(storedFiles);
    }

    @Test
    void testChangeRejectsTooManyEntries() {
        String[] entryNames = new String[SkillArchiveConstants.MAX_ZIP_ENTRIES];

        for (int index = 0; index < entryNames.length; index++) {
            entryNames[index] = "file-" + index;
        }

        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "crowded", null, "crowded.skill", createZipBytesWithEntries(entryNames));

        assertThatThrownBy(() -> aiSkillFacade.createAdditionalFilesInSkill(aiSkill.getId(), Map.of("a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("number of entries");

        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testOldVersionFileStaysReadableAfterAnEdit() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions(
            "history", null, "Do things.", Map.of("a.txt", "A"));

        aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "a.txt", "A2");
        aiSkillFacade.removeFileInSkill(aiSkill.getId(), "a.txt");

        List<AiSkillVersion> aiSkillVersions = findVersions(aiSkill);

        assertThat(readVersionEntries(aiSkillVersions.get(2))).containsEntry("a.txt", "A");
        assertThat(readVersionEntries(aiSkillVersions.get(1))).containsEntry("a.txt", "A2");
        assertThat(readVersionEntries(aiSkillVersions.get(0))).doesNotContainKey("a.txt");
    }

    @Test
    void testSkillFileEqualsLatestVersionFile() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("latest", null, "Do things.");

        long id = aiSkill.getId();

        assertSkillFileEqualsLatestVersionFile(aiSkill);

        aiSkillFacade.createAdditionalFilesInSkill(id, Map.of("a.txt", "A"));

        assertSkillFileEqualsLatestVersionFile(aiSkill);

        aiSkillFacade.updateAiSkill(id, "renamed", null);

        assertSkillFileEqualsLatestVersionFile(aiSkill);

        aiSkillFacade.updateAiSkill(id, "renamed", "Second", Map.of("a.txt", "A2"));

        assertSkillFileEqualsLatestVersionFile(aiSkill);
    }

    @Test
    void testTagsChangeCreatesNoVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("tagged", null, "Do things.");

        AiSkill result = aiSkillFacade.updateAiSkillTags(aiSkill.getId(), List.of(new Tag("marketing")));

        assertThat(result.getTagIds()).hasSize(1);
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testTwoSavesAtOnceKeepBothEdits() throws Exception {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("shared", null, "Do things.");

        CountDownLatch readCountDownLatch = new CountDownLatch(2);

        doAnswer(invocation -> {
            Object bytes = invocation.callRealMethod();

            readCountDownLatch.countDown();

            return bytes;
        }).when(aiSkillFileStorage)
            .readAiSkillFileBytes(any(FileEntry.class));

        AtomicBoolean bothReadBeforeStore = new AtomicBoolean();

        doAnswer(invocation -> {
            if (readCountDownLatch.getCount() > 0 && readCountDownLatch.await(2, TimeUnit.SECONDS)) {
                bothReadBeforeStore.set(true);
            }

            return invocation.callRealMethod();
        }).when(aiSkillFileStorage)
            .storeAiSkillFile(anyString(), any(byte[].class));

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<AiSkill> firstFuture = executorService.submit(
                () -> aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "a.txt", "A"));
            Future<AiSkill> secondFuture = executorService.submit(
                () -> aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "b.txt", "B"));

            firstFuture.get(30, TimeUnit.SECONDS);
            secondFuture.get(30, TimeUnit.SECONDS);
        }

        List<AiSkillVersion> aiSkillVersions = findVersions(aiSkill);

        assertThat(aiSkillVersions)
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(3, 2, 1);
        assertThat(readVersionEntries(aiSkillVersions.getFirst())).containsOnlyKeys("SKILL.md", "a.txt", "b.txt");
        assertThat(bothReadBeforeStore).isFalse();
    }

    @Test
    void testFailedSaveLeavesNoVersionAndNoFile() throws IOException {
        aiSkillFacade.createAiSkillFromInstructions("taken", null, "Do things.");

        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("other", null, "Do things.");

        List<Path> storedFiles = findStoredFiles();

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(aiSkill.getId(), "taken", null, Map.of("a.txt", "A")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("already exists");

        verify(aiSkillFileStorage).storeAiSkillFile(eq("taken.skill"), argThat(bytes -> hasEntry(bytes, "a.txt")));

        assertThat(findPersisted(aiSkill).getSkillFile()).isEqualTo(aiSkill.getSkillFile());
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
        assertThat(findStoredFiles()).isEqualTo(storedFiles);
    }

    @Test
    void testChangeOfADeletedSkillThrowsNotFound() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("removed", null, "Do things.");

        long id = aiSkill.getId();

        AiSkill deletedAiSkill = findPersisted(aiSkill);

        deletedAiSkill.setDeleted(true);

        aiSkillRepository.save(deletedAiSkill);

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkillContent(id, "a.txt", "A"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
        assertThatThrownBy(() -> aiSkillFacade.updateAiSkillTags(id, List.of(new Tag("marketing"))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
        assertThatThrownBy(() -> aiSkillFacade.deleteAiSkill(id))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);

        assertThat(findPersisted(aiSkill).getTagIds()).isEmpty();
        assertThat(findVersionNumbers(aiSkill)).containsExactly(1);
    }

    @Test
    void testDeleteAiSkillDeletesTheFilesOfAllVersions() throws IOException {
        List<Path> storedFiles = findStoredFiles();

        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("removed", null, "Do things.");

        aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "a.txt", "A");

        assertThat(findStoredFiles()).hasSize(storedFiles.size() + 2);

        aiSkillFacade.deleteAiSkill(aiSkill.getId());

        assertThat(findVersions(aiSkill)).isEmpty();
        assertThat(findStoredFiles()).isEqualTo(storedFiles);
    }

    private void assertSkillFileEqualsLatestVersionFile(AiSkill aiSkill) {
        AiSkill persistedAiSkill = findPersisted(aiSkill);

        assertThat(persistedAiSkill.getSkillFile()).isEqualTo(findVersions(aiSkill).getFirst()
            .getSkillFile());
    }

    private List<Path> findStoredFiles() throws IOException {
        try (Stream<Path> paths = Files.walk(aiSkillFileStorageBaseDirectory)) {
            return paths.filter(Files::isRegularFile)
                .sorted()
                .toList();
        }
    }

    private List<Integer> findVersionNumbers(AiSkill aiSkill) {
        return findVersions(aiSkill).stream()
            .map(AiSkillVersion::getVersion)
            .toList();
    }

    private List<AiSkillVersion> findVersions(AiSkill aiSkill) {
        return aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkill.getId());
    }

    private Map<String, String> readVersionEntries(AiSkillVersion aiSkillVersion) {
        return readZipEntries(aiSkillFileStorage.readAiSkillFileBytes(aiSkillVersion.getSkillFile()));
    }

    private AiSkill findPersisted(AiSkill aiSkill) {
        return aiSkillRepository.findById(aiSkill.getId())
            .orElseThrow();
    }

    private Map<String, String> readStoredZipEntries(AiSkill aiSkill) {
        return readZipEntries(aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile()));
    }

    private AiSkill saveSkill(String name, byte[] zipBytes) {
        AiSkill aiSkill = new AiSkill();

        aiSkill.setName(name);
        aiSkill.setSkillFile(aiSkillFileStorage.storeAiSkillFile(name + ".skill", zipBytes));

        aiSkill = aiSkillRepository.save(aiSkill);

        AiSkillVersion aiSkillVersion = new AiSkillVersion();

        aiSkillVersion.setAiSkillId(aiSkill.getId());
        aiSkillVersion.setName(name);
        aiSkillVersion.setSkillFile(aiSkill.getSkillFile());
        aiSkillVersion.setVersion(1);

        aiSkillVersionRepository.save(aiSkillVersion);

        return aiSkill;
    }

    private static byte[] createZipBytes(String entryName, String content) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry(entryName));
            zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to create test zip", ioException);
        }
    }

    private static byte[] createZipBytes(Map<String, String> entries) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            for (Map.Entry<String, String> entry : entries.entrySet()) {
                String content = entry.getValue();

                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to create test zip", ioException);
        }
    }

    private static boolean hasEntry(byte[] zipBytes, String entryName) {
        Map<String, String> entries = readZipEntries(zipBytes);

        return entries.containsKey(entryName);
    }

    private static Map<String, String> orderedMap(
        String firstKey, String firstValue, String secondKey, String secondValue) {

        Map<String, String> orderedMap = new LinkedHashMap<>();

        orderedMap.put(firstKey, firstValue);
        orderedMap.put(secondKey, secondValue);

        return orderedMap;
    }

    private static byte[] createZipBytesWithEntries(String[] entryNames) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            for (String entryName : entryNames) {
                zipOutputStream.putNextEntry(new ZipEntry(entryName));

                if (!entryName.endsWith("/")) {
                    zipOutputStream.write(("content of " + entryName).getBytes(StandardCharsets.UTF_8));
                }

                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to create test zip", ioException);
        }
    }

    private static Map<String, String> readZipEntries(byte[] zipBytes) {
        Map<String, String> entries = new HashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (!zipEntry.isDirectory()) {
                    entries.put(
                        zipEntry.getName(), new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to read test zip", ioException);
        }

        return entries;
    }
}
