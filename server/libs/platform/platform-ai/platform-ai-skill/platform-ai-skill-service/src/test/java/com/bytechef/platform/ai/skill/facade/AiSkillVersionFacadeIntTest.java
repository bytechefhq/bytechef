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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.SkillArchiveConstants;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillUsageDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUsagesDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillVersionFileDTO;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade.RestoreResult;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.platform.ai.skill.usage.AiSkillUsageFinder;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.platform.configuration.workflow.WorkflowOwnerContributor;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import({
    AiSkillUsageFinder.class, PostgreSQLContainerConfiguration.class
})
class AiSkillVersionFacadeIntTest {

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @Autowired
    private AiSkillFileStorage aiSkillFileStorage;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillVersionFacade aiSkillVersionFacade;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    @MockitoBean
    private WorkflowOwnerContributor workflowOwnerContributor;

    @Autowired
    private WorkflowPublishListener workflowPublishListener;

    @MockitoBean
    private WorkflowService workflowService;

    private final List<String> draftWorkflowIds = new ArrayList<>();
    private final Map<String, WorkflowOwner> workflowOwners = new HashMap<>();
    private final Map<String, Workflow> workflows = new HashMap<>();

    @BeforeEach
    void beforeEach() {
        when(workflowOwnerContributor.getDraftWorkflowIds()).thenReturn(draftWorkflowIds);
        when(workflowOwnerContributor.getWorkflowOwners(anyCollection())).thenAnswer(invocation -> {
            Collection<String> workflowIds = invocation.getArgument(0);

            return workflowIds.stream()
                .filter(workflowOwners::containsKey)
                .map(workflowOwners::get)
                .toList();
        });
        when(workflowService.getWorkflows(anyList())).thenAnswer(invocation -> {
            List<String> workflowIds = invocation.getArgument(0);

            return workflowIds.stream()
                .map(workflows::get)
                .toList();
        });
    }

    @AfterEach
    void afterEach() {
        workflowAiSkillVersionRepository.deleteAll();
        aiSkillRepository.deleteAll();
    }

    @Test
    void testVersionsAreListedNewestFirstWithoutDeletedOnes() {
        long aiSkillId = createAiSkill("notes", 3);

        publish("published", "Project", 1, true, pinnedSkillsTask(aiSkillId, 2));

        aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 2);

        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId))
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(3, 1);
        assertVersionNotFound(() -> aiSkillVersionFacade.getAiSkillVersionFiles(aiSkillId, 2));
        assertVersionNotFound(() -> aiSkillVersionFacade.getAiSkillVersionFileContent(aiSkillId, 2, "SKILL.md"));
        assertVersionNotFound(() -> aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 2));
        assertVersionNotFound(() -> aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 2));
    }

    @Test
    void testDeletedSkillIsNotFound() {
        long aiSkillId = createAiSkill("notes", 2);

        publish("published", "Project", 1, true, skillsTask(aiSkillId));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        assertSkillNotFound(() -> aiSkillVersionFacade.getAiSkillVersions(aiSkillId));
        assertSkillNotFound(() -> aiSkillVersionFacade.getAiSkillVersionFiles(aiSkillId, 2));
        assertSkillNotFound(() -> aiSkillVersionFacade.getAiSkillVersionFileContent(aiSkillId, 2, "SKILL.md"));
        assertSkillNotFound(() -> aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 1));
        assertSkillNotFound(() -> aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 1));
        assertSkillNotFound(() -> aiSkillVersionFacade.getAiSkillUsages(aiSkillId, null));
    }

    @Test
    void testFilesOfAVersion() throws IOException {
        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "notes", null, "notes.zip",
            zip(
                Map.of(
                    "SKILL.md", "Instructions".getBytes(StandardCharsets.UTF_8), "same.txt",
                    "same".getBytes(StandardCharsets.UTF_8), "logo.png", new byte[] {
                        1, 0, 2
                    })));

        long aiSkillId = aiSkill.getId();

        aiSkillFacade.updateAiSkillContent(aiSkillId, "script.py", "print(1)");
        aiSkillFacade.updateAiSkillContent(aiSkillId, "script.py", "print(2)");

        Map<String, AiSkillVersionFileDTO> firstFiles = getFiles(aiSkillId, 1);
        Map<String, AiSkillVersionFileDTO> secondFiles = getFiles(aiSkillId, 2);
        Map<String, AiSkillVersionFileDTO> thirdFiles = getFiles(aiSkillId, 3);

        assertThat(firstFiles).containsOnlyKeys("SKILL.md", "same.txt", "logo.png");
        assertThat(secondFiles).containsOnlyKeys("SKILL.md", "same.txt", "logo.png", "script.py");
        assertThat(firstFiles.get("same.txt")).isEqualTo(thirdFiles.get("same.txt"));
        assertThat(secondFiles.get("script.py")).isNotEqualTo(thirdFiles.get("script.py"));
        assertThat(firstFiles.get("logo.png")
            .binary()).isTrue();
        assertThat(firstFiles.get("same.txt")
            .binary()).isFalse();
        assertThat(aiSkillVersionFacade.getAiSkillVersionFileContent(aiSkillId, 2, "script.py")).isEqualTo("print(1)");
        assertThat(aiSkillVersionFacade.getAiSkillVersionFileContent(aiSkillId, 3, "script.py")).isEqualTo("print(2)");
    }

    @Test
    void testFileContentRejectsPathTraversal() {
        long aiSkillId = createAiSkill("notes", 1);

        assertThatThrownBy(() -> aiSkillVersionFacade.getAiSkillVersionFileContent(aiSkillId, 1, "../secret"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("path traversal");
    }

    @Test
    void testRestoreCreatesANewVersion() {
        long aiSkillId = createAiSkill("notes", 2);

        aiSkillFacade.updateAiSkill(aiSkillId, "renamed", "Changed");

        RestoreResult restoreResult = aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 1);

        assertThat(restoreResult.version()).isEqualTo(4);
        assertThat(restoreResult.nameKept()).isFalse();

        AiSkill aiSkill = restoreResult.aiSkill();

        assertThat(aiSkill.getName()).isEqualTo("notes");
        assertThat(aiSkill.getDescription()).isEqualTo("Description");
        assertThat(aiSkillFacade.getAiSkillFilePaths(aiSkillId)).containsExactly("SKILL.md");

        List<AiSkillVersion> aiSkillVersions = aiSkillVersionFacade.getAiSkillVersions(aiSkillId);

        AiSkillVersion latestAiSkillVersion = aiSkillVersions.getFirst();

        assertThat(aiSkillVersions)
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(4, 3, 2, 1);
        assertThat(latestAiSkillVersion.getRestoredFromVersion()).isEqualTo(1);
        assertThat(latestAiSkillVersion.getName()).isEqualTo("notes");
        assertThat(aiSkill.getSkillFile()).isEqualTo(latestAiSkillVersion.getSkillFile());
    }

    @Test
    void testRestoreKeepsTheNameWhenAnotherSkillUsesTheOldOne() {
        long aiSkillId = createAiSkill("notes", 1);

        aiSkillFacade.updateAiSkill(aiSkillId, "renamed", "Changed");

        createAiSkill("notes", 1);

        RestoreResult restoreResult = aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 1);

        AiSkill aiSkill = restoreResult.aiSkill();

        assertThat(restoreResult.nameKept()).isTrue();
        assertThat(aiSkill.getName()).isEqualTo("renamed");
        assertThat(aiSkill.getDescription()).isEqualTo("Description");
        assertThat(aiSkillFacade.getAiSkillFileContent(aiSkillId, "SKILL.md"))
            .contains("name: \"renamed\"")
            .contains("description: \"Description\"");
    }

    @Test
    void testAFileOverTheSizeLimitIsListedButNotShown() throws IOException {
        byte[] largeBytes = new byte[SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE + 1];

        Arrays.fill(largeBytes, (byte) 'a');

        AiSkill aiSkill = aiSkillFacade.createAiSkill(
            "orders", "Orders", "orders.skill",
            zip(
                Map.of(
                    "SKILL.md", "---\nname: orders\ndescription: Orders\n---\n\nbody".getBytes(StandardCharsets.UTF_8),
                    "orders.csv", largeBytes)));

        long aiSkillId = aiSkill.getId();

        Map<String, AiSkillVersionFileDTO> files = getFiles(aiSkillId, 1);

        assertThat(files.get("orders.csv")
            .binary()).isTrue();
        assertThat(files.get("SKILL.md")
            .binary()).isFalse();

        assertThatThrownBy(() -> aiSkillFacade.updateAiSkill(aiSkillId, "orders", "Changed"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("orders.csv");
        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId)).hasSize(1);

        aiSkillFacade.removeFileInSkill(aiSkillId, "orders.csv");
        aiSkillFacade.updateAiSkill(aiSkillId, "invoices", "Invoices");

        createAiSkill("orders", 1);

        assertThatThrownBy(() -> aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("orders.csv");
        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId)).hasSize(3);
    }

    @Test
    void testRestoreAndEditAtTheSameTimeBothBecomeVersions() {
        long aiSkillId = createAiSkill("notes", 2);

        CompletableFuture<Void> restoreFuture = CompletableFuture.runAsync(
            () -> aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 1));
        CompletableFuture<Void> editFuture = CompletableFuture.runAsync(
            () -> aiSkillFacade.updateAiSkillContent(
                aiSkillId, "SKILL.md", "---\nname: notes\ndescription: Notes\n---\n\nedited meanwhile"));

        CompletableFuture<Void> allFutures = CompletableFuture.allOf(restoreFuture, editFuture);

        allFutures.join();

        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId))
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(4, 3, 2, 1);
    }

    @Test
    void testRestoreOfTheLatestContentCreatesNothing() {
        long aiSkillId = createAiSkill("notes", 2);

        RestoreResult restoreResult = aiSkillVersionFacade.restoreAiSkillVersion(aiSkillId, 2);

        assertThat(restoreResult.version()).isEqualTo(2);
        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId)).hasSize(2);
    }

    @Test
    void testLatestVersionCannotBeDeleted() {
        long aiSkillId = createAiSkill("notes", 2);

        assertThatThrownBy(() -> aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 2))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(
                    AiSkillErrorType.LATEST_VERSION_DELETE.getErrorKey()));

        aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 1);

        assertThatThrownBy(() -> aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 2))
            .isInstanceOf(ConfigurationException.class);
        assertThat(aiSkillVersionFacade.getAiSkillVersions(aiSkillId))
            .extracting(AiSkillVersion::getVersion)
            .containsExactly(2);
    }

    @Test
    void testUnusedVersionIsRemovedWithItsFile() {
        long aiSkillId = createAiSkill("notes", 3);

        FileEntry fileEntry = getVersion(aiSkillId, 2).getSkillFile();

        aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 2);

        assertThat(aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkillId, 2)).isEmpty();
        assertThatThrownBy(() -> aiSkillFileStorage.readAiSkillFileBytes(fileEntry))
            .isInstanceOf(RuntimeException.class);
        assertThat(aiSkillFacade.getAiSkillFilePaths(aiSkillId)).contains("SKILL.md");
    }

    @Test
    void testUsedVersionIsMarkedDeletedAndStillRuns() {
        long aiSkillId = createAiSkill("notes", 1);

        publish("published", "Project", 1, true, skillsTask(aiSkillId));

        aiSkillFacade.updateAiSkillContent(aiSkillId, "file.txt", "2");

        aiSkillVersionFacade.deleteAiSkillVersion(aiSkillId, 1);

        assertThat(getVersion(aiSkillId, 1).isDeleted()).isTrue();

        AiSkillVersionDownload aiSkillVersionDownload = aiSkillFacade.getAiSkillVersionDownload(
            aiSkillId, new AiSkillVersionSelector("published", null, null));

        assertThat(aiSkillVersionDownload.version()).isEqualTo(1);
    }

    @Test
    void testUsages() {
        long aiSkillId = createAiSkill("notes", 1);
        long otherAiSkillId = createAiSkill("other", 1);

        publish("old", "Support", 1, true, skillsTask(aiSkillId));

        aiSkillFacade.updateAiSkillContent(aiSkillId, "file.txt", "2");

        publish("new", "Support", 2, true, skillsTask(aiSkillId));
        publish("hidden", "Secret", 1, false, skillsTask(aiSkillId), pinnedSkillsTask(aiSkillId, 1));
        publish("unrelated", "Other", 1, true, skillsTask(otherAiSkillId));

        addDraft("draft", "Support", 3, true, skillsTask(aiSkillId));
        addDraft("pinnedDraft", "Another", 1, true, pinnedSkillsTask(aiSkillId, 1));
        addDraft("hiddenDraft", "Secret", 2, false, skillsTask(aiSkillId));
        addDraft("unrelatedDraft", "Other", 2, true, skillsTask(otherAiSkillId));
        addDraft("disabledDraft", "Other", 2, true, disabled(skillsTask(aiSkillId)));

        AiSkillUsagesDTO aiSkillUsagesDTO = aiSkillVersionFacade.getAiSkillUsages(aiSkillId, null);

        assertThat(aiSkillUsagesDTO.published()).containsExactly(
            new AiSkillUsageDTO("new", "Label new", "PROJECT", "Support", 2, 2, false, false),
            new AiSkillUsageDTO("old", "Label old", "PROJECT", "Support", 1, 1, false, true));
        assertThat(aiSkillUsagesDTO.hiddenPublishedCount()).isEqualTo(1);
        assertThat(aiSkillUsagesDTO.drafts()).containsExactly(
            new AiSkillUsageDTO("pinnedDraft", "Label pinnedDraft", "PROJECT", "Another", 1, 1, true, true),
            new AiSkillUsageDTO("draft", "Label draft", "PROJECT", "Support", 3, 2, false, false));
        assertThat(aiSkillUsagesDTO.hiddenDraftCount()).isEqualTo(1);
    }

    @Test
    void testUsagesOfOneVersion() {
        long aiSkillId = createAiSkill("notes", 1);

        publish("old", "Support", 1, true, skillsTask(aiSkillId));

        aiSkillFacade.updateAiSkillContent(aiSkillId, "file.txt", "2");

        publish("hidden", "Secret", 1, false, skillsTask(aiSkillId));

        addDraft("draft", "Support", 2, true, skillsTask(aiSkillId));
        addDraft("pinnedDraft", "Another", 1, true, pinnedSkillsTask(aiSkillId, 1));

        AiSkillUsagesDTO aiSkillUsagesDTO = aiSkillVersionFacade.getAiSkillUsages(aiSkillId, 1);

        assertThat(aiSkillUsagesDTO.published())
            .extracting(AiSkillUsageDTO::workflowId)
            .containsExactly("old");
        assertThat(aiSkillUsagesDTO.hiddenPublishedCount()).isZero();
        assertThat(aiSkillUsagesDTO.drafts())
            .extracting(AiSkillUsageDTO::workflowId)
            .containsExactly("pinnedDraft");
        assertThat(aiSkillUsagesDTO.hiddenDraftCount()).isZero();
    }

    @Test
    void testUsagesSkipADraftThatCannotBeRead() {
        long aiSkillId = createAiSkill("notes", 1);

        addDraft("draft", "Support", 1, true, skillsTask(aiSkillId));
        addDraft("broken", "Broken", 1, true, skillsTask(aiSkillId));

        when(workflows.get("broken")
            .getDefinition()).thenReturn("{");

        AiSkillUsagesDTO aiSkillUsagesDTO = aiSkillVersionFacade.getAiSkillUsages(aiSkillId, null);

        assertThat(aiSkillUsagesDTO.drafts())
            .extracting(AiSkillUsageDTO::workflowId)
            .containsExactly("draft");
    }

    private void addDraft(String workflowId, String ownerName, int ownerVersion, boolean visible, String... tasks) {
        addWorkflow(workflowId, ownerName, ownerVersion, true, visible, tasks);

        draftWorkflowIds.add(workflowId);
    }

    private void addWorkflow(
        String workflowId, String ownerName, int ownerVersion, boolean draft, boolean visible, String... tasks) {

        Workflow workflow = mock(Workflow.class);

        when(workflow.getDefinition()).thenReturn("{\"tasks\": [" + String.join(",", tasks) + "]}");
        when(workflow.getFormat()).thenReturn(Workflow.Format.JSON);
        when(workflow.getId()).thenReturn(workflowId);

        workflows.put(workflowId, workflow);
        workflowOwners.put(
            workflowId,
            new WorkflowOwner(
                workflowId, "Label " + workflowId, "PROJECT", ownerName, ownerVersion, draft, visible));

        when(workflowService.getWorkflow(workflowId)).thenReturn(workflow);
    }

    private static void assertSkillNotFound(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("AiSkill not found");
    }

    private static void assertVersionNotFound(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey()).isEqualTo(
                    AiSkillErrorType.SKILL_VERSION_NOT_FOUND.getErrorKey()));
    }

    private long createAiSkill(String name, int versionCount) {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions(name, "Description", "Instructions");

        for (int version = 2; version <= versionCount; version++) {
            aiSkillFacade.updateAiSkillContent(aiSkill.getId(), "file.txt", String.valueOf(version));
        }

        return aiSkill.getId();
    }

    private static String disabled(String task) {
        return task.replaceFirst("\\{", "{\"disabled\": true, ");
    }

    private Map<String, AiSkillVersionFileDTO> getFiles(long aiSkillId, int version) {
        Map<String, AiSkillVersionFileDTO> files = new HashMap<>();

        for (AiSkillVersionFileDTO file : aiSkillVersionFacade.getAiSkillVersionFiles(aiSkillId, version)) {
            files.put(file.path(), file);
        }

        return files;
    }

    private AiSkillVersion getVersion(long aiSkillId, int version) {
        return aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkillId, version)
            .orElseThrow();
    }

    private static String pinnedSkillsTask(long aiSkillId, int version) {
        return """
            {"name": "claudeCode_2", "type": "claudeCode/v1/chat", "parameters": {"skills": [%s],
            "skillVersions": [{"skillId": %s, "version": %s}]}}""".formatted(aiSkillId, aiSkillId, version);
    }

    private void publish(
        String workflowId, String ownerName, int ownerVersion, boolean visible, String... tasks) {

        addWorkflow(workflowId, ownerName, ownerVersion, false, visible, tasks);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            workflowPublishListener.onBeforeWorkflowsPublish(List.of(workflowId), true);
            workflowPublishListener.onWorkflowsPublish(List.of(workflowId));
        });
    }

    private static String skillsTask(long aiSkillId) {
        return """
            {"name": "claudeCode_1", "type": "claudeCode/v1/chat", "parameters": {"skills": [%s]}}"""
            .formatted(aiSkillId);
    }

    private static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(entry.getValue());
                zipOutputStream.closeEntry();
            }
        }

        return byteArrayOutputStream.toByteArray();
    }
}
