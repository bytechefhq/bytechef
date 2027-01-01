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
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillImportCandidateDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillImportPreviewDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateFileDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateFileDTO.ChangeType;
import com.bytechef.platform.ai.skill.facade.AiSkillImportFacade.ImportRequest;
import com.bytechef.platform.ai.skill.github.GitHubLocation;
import com.bytechef.platform.ai.skill.github.GitHubPublicClient;
import com.bytechef.platform.ai.skill.github.dto.GitHubResponse;
import com.bytechef.platform.ai.skill.github.facade.GitHubConnectionFacade;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillSourceRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillImportFacadeIntTest {

    private static final String FIRST_COMMIT = "a".repeat(40);
    private static final String SECOND_COMMIT = "b".repeat(40);
    private static final String THIRD_COMMIT = "c".repeat(40);

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @Autowired
    private AiSkillImportFacade aiSkillImportFacade;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillSourceRepository aiSkillSourceRepository;

    @Autowired
    private AiSkillVersionFacade aiSkillVersionFacade;

    @MockitoBean
    private GitHubConnectionFacade gitHubConnectionFacade;

    @MockitoBean
    private GitHubPublicClient gitHubPublicClient;

    private final Map<String, List<Map<String, Object>>> trees = new HashMap<>();
    private final Map<String, String> contents = new HashMap<>();
    private String headCommit = FIRST_COMMIT;
    private boolean truncated;

    @BeforeEach
    void beforeEach() {
        when(gitHubPublicClient.get(anyString(), anyMap()))
            .thenAnswer(invocation -> respond(invocation.getArgument(0)));
        when(gitHubPublicClient.getFile(any(GitHubLocation.class), anyString(), anyString()))
            .thenAnswer(invocation -> {
                String content = contents.get(invocation.getArgument(1) + ":" + invocation.getArgument(2));

                return new GitHubResponse(200, content.getBytes(StandardCharsets.UTF_8));
            });
        when(gitHubConnectionFacade.get(anyLong(), anyString(), anyMap()))
            .thenAnswer(invocation -> respond(invocation.getArgument(1)));

        addFile(FIRST_COMMIT, "README.md", "Readme", "100644");
        addSkill(FIRST_COMMIT, "skills/refunds", "refunds", "Refund rules", "tree-1");
        addFile(FIRST_COMMIT, "skills/refunds/scripts/run.sh", "echo 1", "100755");
        addSkill(FIRST_COMMIT, "skills/shipping", "shipping", "Shipping rules", "tree-2");
    }

    @AfterEach
    void afterEach() {
        aiSkillRepository.deleteAll();
    }

    @Test
    void testPreview() {
        AiSkillImportPreviewDTO preview = aiSkillImportFacade.previewAiSkillImport("acme/skills", null, null, null);

        assertThat(preview.branch()).isEqualTo("main");
        assertThat(preview.commitSha()).isEqualTo(FIRST_COMMIT);
        assertThat(preview.candidates())
            .extracting(
                AiSkillImportCandidateDTO::path, AiSkillImportCandidateDTO::name,
                AiSkillImportCandidateDTO::description, AiSkillImportCandidateDTO::fileCount,
                AiSkillImportCandidateDTO::problem)
            .containsExactly(
                tuple("skills/refunds", "refunds", "Refund rules", 2, null),
                tuple("skills/shipping", "shipping", "Shipping rules", 1, null));
        assertThat(aiSkillRepository.findAll()).isEmpty();
    }

    @Test
    void testPreviewCountsTheScriptsThatAnAgentCanRun() {
        addFile(FIRST_COMMIT, "skills/refunds/scripts/lookup.py", "def perform(input, context): pass", "100644");
        addFile(FIRST_COMMIT, "skills/refunds/examples/other.py", "x", "100644");

        AiSkillImportPreviewDTO preview = aiSkillImportFacade.previewAiSkillImport("acme/skills", null, null, null);

        assertThat(preview.candidates())
            .extracting(AiSkillImportCandidateDTO::scriptCount)
            .containsExactly(1, 0);
    }

    @Test
    void testPreviewOfAFolder() {
        AiSkillImportPreviewDTO preview = aiSkillImportFacade.previewAiSkillImport(
            "https://github.com/acme/skills/tree/main/skills/shipping", null, null, null);

        assertThat(preview.candidates())
            .extracting(AiSkillImportCandidateDTO::path)
            .containsExactly("skills/shipping");
    }

    @Test
    void testPreviewNamesProblems() {
        addFile(FIRST_COMMIT, "skills/refunds/link", "/etc/passwd", "120000");
        addSkill(FIRST_COMMIT, "bad/module", "module", "x", "tree-6");
        addEntry(FIRST_COMMIT, "bad/module/library", "160000", "commit", "c".repeat(40), 0);
        addSkill(FIRST_COMMIT, "bad/name", "not_valid!", "x", "tree-3");
        addSkill(FIRST_COMMIT, "bad/path", "path", "x", "tree-4");
        addFile(FIRST_COMMIT, "bad/path/../../x", "x", "100644");
        addSkill(FIRST_COMMIT, "bad/many", "many", "x", "tree-5");

        for (int index = 0; index < 200; index++) {
            addFile(FIRST_COMMIT, "bad/many/" + index + ".md", "x", "100644");
        }

        AiSkillImportPreviewDTO preview = aiSkillImportFacade.previewAiSkillImport("acme/skills", null, null, null);

        Map<String, String> problems = new HashMap<>();

        for (AiSkillImportCandidateDTO candidate : preview.candidates()) {
            problems.put(candidate.path(), candidate.problem());
        }

        assertThat(problems.get("skills/refunds")).contains("symbolic link");
        assertThat(problems.get("skills/shipping")).isNull();
        assertThat(problems.get("bad/module")).contains("Git submodule");
        assertThat(problems.get("bad/name")).contains("must contain only letters");
        assertThat(problems.get("bad/path")).contains("unsafe path");
        assertThat(problems.get("bad/many")).contains("more than 200 files");
    }

    @Test
    void testImportRefusesASkillWithAProblem() {
        addFile(FIRST_COMMIT, "skills/refunds/link", "/etc/passwd", "120000");

        assertThatThrownBy(() -> importSkills(true, "skills/shipping", "skills/refunds"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("symbolic link");

        assertThat(aiSkillRepository.findAll()).isEmpty();
    }

    @Test
    void testTruncatedTreeIsRefused() {
        truncated = true;

        assertThatThrownBy(() -> aiSkillImportFacade.previewAiSkillImport("acme/skills", null, null, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("too many files");
    }

    @Test
    void testImport() {
        List<AiSkill> aiSkills = importSkills(true, "skills/refunds", "skills/shipping");

        assertThat(aiSkills)
            .extracting(AiSkill::getName)
            .containsExactly("refunds", "shipping");

        AiSkill aiSkill = aiSkills.getFirst();

        assertThat(aiSkillFacade.getAiSkillFilePaths(aiSkill.getId()))
            .containsExactlyInAnyOrder("SKILL.md", "scripts/run.sh");
        assertThat(aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "scripts/run.sh")).isEqualTo("echo 1");

        AiSkillSource aiSkillSource = getSource(aiSkill);

        assertThat(aiSkillSource.getTreeSha()).isEqualTo("tree-1");
        assertThat(aiSkillSource.isUpdateAvailable()).isFalse();
    }

    @Test
    void testImportWithoutLink() {
        List<AiSkill> aiSkills = importSkills(false, "skills/refunds");

        assertThat(aiSkills).hasSize(1);
        assertThat(aiSkillSourceRepository.findAll()).isEmpty();
    }

    @Test
    void testImportThroughAConnection() {
        List<AiSkill> aiSkills = aiSkillImportFacade.importAiSkills(
            new ImportRequest("acme", "skills", "main", FIRST_COMMIT, List.of("skills/refunds"), 7L, true));

        AiSkill aiSkill = aiSkills.getFirst();

        assertThat(aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "scripts/run.sh")).isEqualTo("echo 1");
        assertThat(getSource(aiSkill).getConnectionId()).isEqualTo(7L);

        verify(gitHubPublicClient, never()).get(anyString(), anyMap());
        verify(gitHubPublicClient, never()).getFile(any(), anyString(), anyString());
    }

    @Test
    void testUnrelatedCommitIsNoUpdate() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        addSkill(SECOND_COMMIT, "skills/refunds", "refunds", "Refund rules", "tree-1");

        headCommit = SECOND_COMMIT;

        AiSkillSource aiSkillSource = aiSkillImportFacade.checkAiSkillUpdate(aiSkill.getId());

        assertThat(aiSkillSource.isUpdateAvailable()).isFalse();
    }

    @Test
    void testReviewAndAcceptUpdate() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        addSkill(SECOND_COMMIT, "skills/refunds", "refunds", "New rules", "tree-9");
        addFile(SECOND_COMMIT, "skills/refunds/notes.md", "Notes", "100644");

        headCommit = SECOND_COMMIT;

        AiSkillSource aiSkillSource = aiSkillImportFacade.checkAiSkillUpdate(aiSkill.getId());

        assertThat(aiSkillSource.isUpdateAvailable()).isTrue();

        AiSkillUpdateDTO update = aiSkillImportFacade.getAiSkillUpdate(aiSkill.getId());

        assertThat(update.commitSha()).isEqualTo(SECOND_COMMIT);
        assertThat(update.editedSinceImport()).isFalse();
        assertThat(update.files())
            .extracting(AiSkillUpdateFileDTO::path, AiSkillUpdateFileDTO::changeType)
            .containsExactly(
                tuple("SKILL.md", ChangeType.CHANGED), tuple("notes.md", ChangeType.ADDED),
                tuple("scripts/run.sh", ChangeType.REMOVED));

        AiSkill updatedAiSkill = aiSkillImportFacade.acceptAiSkillUpdate(
            aiSkill.getId(), update.commitSha(), update.version());

        assertThat(updatedAiSkill.getDescription()).isEqualTo("New rules");
        assertThat(aiSkillFacade.getAiSkillFilePaths(aiSkill.getId()))
            .containsExactlyInAnyOrder("SKILL.md", "notes.md");
        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkill.getId()))
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(2, 1);
        assertThat(getSource(aiSkill).isUpdateAvailable()).isFalse();
    }

    @Test
    void testUpdateSaysThatTheSkillWasEdited() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "scripts/run.sh", "echo 2");

        AiSkillUpdateDTO update = aiSkillImportFacade.getAiSkillUpdate(aiSkill.getId());

        assertThat(update.editedSinceImport()).isTrue();
        assertThat(update.files())
            .extracting(
                AiSkillUpdateFileDTO::path, AiSkillUpdateFileDTO::currentContent, AiSkillUpdateFileDTO::newContent)
            .containsExactly(tuple("scripts/run.sh", "echo 2", "echo 1"));
    }

    @Test
    void testUpdateKeepsTheNameWhenAnotherSkillUsesIt() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        importSkills(false, "skills/shipping");
        addSkill(SECOND_COMMIT, "skills/refunds", "shipping", "New rules", "tree-9");

        headCommit = SECOND_COMMIT;

        AiSkillUpdateDTO update = aiSkillImportFacade.getAiSkillUpdate(aiSkill.getId());

        assertThat(update.name()).isEqualTo("refunds");
        assertThat(update.files())
            .filteredOn(file -> "SKILL.md".equals(file.path()))
            .singleElement()
            .extracting(AiSkillUpdateFileDTO::newContent)
            .asString()
            .contains("name: \"refunds\"", "New rules");

        AiSkill updatedAiSkill = aiSkillImportFacade.acceptAiSkillUpdate(
            aiSkill.getId(), SECOND_COMMIT, update.version());

        assertThat(updatedAiSkill.getName()).isEqualTo("refunds");
    }

    @Test
    void testUpdateIsRefusedWhenTheSkillChangedDuringTheReview() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        addSkill(SECOND_COMMIT, "skills/refunds", "refunds", "New rules", "tree-9");

        headCommit = SECOND_COMMIT;

        AiSkillUpdateDTO update = aiSkillImportFacade.getAiSkillUpdate(aiSkill.getId());

        aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "scripts/run.sh", "echo 2");

        assertThatThrownBy(
            () -> aiSkillImportFacade.acceptAiSkillUpdate(aiSkill.getId(), update.commitSha(), update.version()))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("changed in the meantime");

        assertThat(aiSkillFacade.getAiSkillFileContent(aiSkill.getId(), "scripts/run.sh")).isEqualTo("echo 2");
        assertThat(getSource(aiSkill).getTreeSha()).isEqualTo("tree-1");
    }

    @Test
    void testANewerUpdateStaysAvailableAfterAnOlderOneIsAccepted() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        addSkill(SECOND_COMMIT, "skills/refunds", "refunds", "New rules", "tree-9");
        addSkill(THIRD_COMMIT, "skills/refunds", "refunds", "Newest rules", "tree-10");

        headCommit = SECOND_COMMIT;

        AiSkillUpdateDTO update = aiSkillImportFacade.getAiSkillUpdate(aiSkill.getId());

        headCommit = THIRD_COMMIT;

        aiSkillImportFacade.checkAiSkillUpdate(aiSkill.getId());
        aiSkillImportFacade.acceptAiSkillUpdate(aiSkill.getId(), update.commitSha(), update.version());

        assertThat(getSource(aiSkill).getTreeSha()).isEqualTo("tree-9");
        assertThat(getSource(aiSkill).isUpdateAvailable()).isTrue();
    }

    @Test
    void testImportIsLimitedInTotal() {
        List<String> paths = new ArrayList<>();

        for (int skillIndex = 0; skillIndex < 3; skillIndex++) {
            String path = "large/skill-" + skillIndex;

            addSkill(FIRST_COMMIT, path, "skill-" + skillIndex, "x", "tree-large-" + skillIndex);

            for (int fileIndex = 0; fileIndex < 180; fileIndex++) {
                addFile(FIRST_COMMIT, path + "/" + fileIndex + ".md", "x", "100644");
            }

            paths.add(path);
        }

        assertThatThrownBy(() -> importSkills(true, paths.toArray(String[]::new)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("up to 500 files and 50 MB");

        verify(gitHubPublicClient, never()).getFile(any(), anyString(), anyString());
    }

    @Test
    void testRenamedRepository() {
        when(gitHubConnectionFacade.get(anyLong(), anyString(), anyMap())).thenReturn(new GitHubResponse(301, null));

        assertThatThrownBy(() -> aiSkillImportFacade.previewAiSkillImport("acme/old", null, null, 7L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("moved or renamed");
    }

    @Test
    void testFolderRemovedFromTheRepository() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        addSkill(SECOND_COMMIT, "skills/shipping", "shipping", "Shipping rules", "tree-2");

        headCommit = SECOND_COMMIT;

        assertThatThrownBy(() -> aiSkillImportFacade.checkAiSkillUpdate(aiSkill.getId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("no longer has a SKILL.md");
    }

    @Test
    void testDeleteSourceKeepsTheSkill() {
        AiSkill aiSkill = importSkills(true, "skills/refunds").getFirst();

        aiSkillImportFacade.deleteAiSkillSource(aiSkill.getId());

        assertThat(aiSkillImportFacade.fetchAiSkillSource(aiSkill.getId())).isEmpty();
        assertThat(aiSkillFacade.getAiSkill(aiSkill.getId())).isNotNull();
    }

    @Test
    void testPrivateRepositoryNeedsAConnection() {
        when(gitHubPublicClient.get(anyString(), anyMap())).thenReturn(new GitHubResponse(404, null));

        assertThatThrownBy(() -> aiSkillImportFacade.previewAiSkillImport("acme/secret", null, null, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("needs a GitHub connection");
    }

    private void addEntry(String commitSha, String path, String mode, String type, String sha, int size) {
        List<Map<String, Object>> entries = trees.computeIfAbsent(commitSha, key -> new ArrayList<>());

        entries.add(Map.of("path", path, "mode", mode, "type", type, "sha", sha, "size", size));
    }

    private void addFile(String commitSha, String path, String content, String mode) {
        contents.put(commitSha + ":" + path, content);
        contents.put("blob-" + content.hashCode(), content);

        addEntry(commitSha, path, mode, "blob", "blob-" + content.hashCode(), content.length());
    }

    private void addSkill(String commitSha, String path, String name, String description, String treeSha) {
        addEntry(commitSha, path, "040000", "tree", treeSha, 0);
        addFile(
            commitSha, path + "/SKILL.md",
            "---\nname: \"%s\"\ndescription: \"%s\"\n---\n\nText".formatted(name, description), "100644");
    }

    private AiSkillSource getSource(AiSkill aiSkill) {
        return aiSkillImportFacade.fetchAiSkillSource(Objects.requireNonNull(aiSkill.getId()))
            .orElseThrow();
    }

    private List<AiSkill> importSkills(boolean linked, String... paths) {
        return aiSkillImportFacade.importAiSkills(
            new ImportRequest("acme", "skills", "main", FIRST_COMMIT, List.of(paths), null, linked));
    }

    private @Nullable GitHubResponse respond(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);

        if (path.contains("/git/trees/")) {
            return new GitHubResponse(200, Map.of("tree", trees.get(name), "truncated", truncated));
        }

        if (path.contains("/git/blobs/")) {
            Base64.Encoder encoder = Base64.getMimeEncoder();
            String content = contents.get(name);

            return new GitHubResponse(
                200, Map.of("content", encoder.encodeToString(content.getBytes(StandardCharsets.UTF_8))));
        }

        if (path.contains("/commits/")) {
            return new GitHubResponse(200, Map.of("sha", headCommit));
        }

        return new GitHubResponse(200, Map.of("default_branch", "main"));
    }
}
