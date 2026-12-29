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
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.configuration.workflow.WorkflowPreDeleteListener;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillDeleteIntTest {

    private static final String OTHER_WORKFLOW_ID = "other";
    private static final String WORKFLOW_ID = "workflow";

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @MockitoSpyBean
    private AiSkillFileStorage aiSkillFileStorage;

    @MockitoSpyBean
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillService aiSkillService;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    @Autowired
    private ObjectProvider<WorkflowPreDeleteListener> workflowPreDeleteListenerProvider;

    @Autowired
    private WorkflowPublishListener workflowPublishListener;

    @MockitoBean
    private WorkflowService workflowService;

    @AfterEach
    void afterEach() {
        workflowAiSkillVersionRepository.deleteAll();
        aiSkillRepository.deleteAll();
    }

    @Test
    void testUnusedSkillIsRemovedWithAllFiles() {
        long aiSkillId = createAiSkill("notes", 3);

        List<FileEntry> fileEntries = getFileEntries(aiSkillId);

        aiSkillFacade.deleteAiSkill(aiSkillId);

        assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();
        assertThat(getVersionNumbers(aiSkillId)).isEmpty();
        assertThat(fileEntries)
            .hasSize(3)
            .noneMatch(this::isReadable);
    }

    @Test
    void testUsedSkillKeepsOnlyTheVersionsInUse() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        changeAiSkill(aiSkillId, 2);
        changeAiSkill(aiSkillId, 3);
        changeAiSkill(aiSkillId, 4);

        publish(OTHER_WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 2));

        FileEntry unusedFileEntry = getVersion(aiSkillId, 3).getSkillFile();

        aiSkillFacade.deleteAiSkill(aiSkillId);

        AiSkill aiSkill = aiSkillRepository.findById(aiSkillId)
            .orElseThrow();

        assertThat(aiSkill.isDeleted()).isTrue();
        assertThat(aiSkill.getName()).isEqualTo("deleted:" + aiSkillId);
        assertThat(getVersionNumbers(aiSkillId)).containsExactly(2, 1);
        assertThat(aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkillId))
            .allMatch(AiSkillVersion::isDeleted);
        assertThat(isReadable(unusedFileEntry)).isFalse();

        assertThat(getDownload(aiSkillId, WORKFLOW_ID, null).version()).isEqualTo(1);
        assertThat(getDownload(aiSkillId, WORKFLOW_ID, null).name()).isEqualTo("notes");
        assertThat(getDownload(aiSkillId, OTHER_WORKFLOW_ID, 2).version()).isEqualTo(2);
    }

    @Test
    void testDeletedSkillCannotBeFoundOrChanged() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        assertThat(aiSkillFacade.getAiSkills()).isEmpty();
        assertThat(aiSkillService.existsByName("notes")).isFalse();

        assertNotFound(aiSkillId, () -> aiSkillFacade.getAiSkill(aiSkillId));
        assertNotFound(aiSkillId, () -> aiSkillFacade.getAiSkillDownload(aiSkillId));
        assertNotFound(aiSkillId, () -> aiSkillFacade.getAiSkillWithDownload(aiSkillId));
        assertNotFound(aiSkillId, () -> aiSkillFacade.getAiSkillFileContent(aiSkillId, "SKILL.md"));
        assertNotFound(aiSkillId, () -> aiSkillFacade.getAiSkillFilePaths(aiSkillId));
        assertNotFound(aiSkillId, () -> aiSkillFacade.updateAiSkill(aiSkillId, "renamed", null));
        assertNotFound(aiSkillId, () -> aiSkillFacade.updateAiSkillContent(aiSkillId, "a.txt", "A"));
        assertNotFound(aiSkillId, () -> aiSkillFacade.updateAiSkillTags(aiSkillId, List.of(new Tag("tag"))));
        assertNotFound(aiSkillId, () -> aiSkillFacade.deleteAiSkill(aiSkillId));
        assertNotFound(aiSkillId, () -> aiSkillService.updateAiSkillTags(aiSkillId, List.of()));
        assertNotFound(aiSkillId, () -> getDownload(aiSkillId, null, null));
        assertNotFound(aiSkillId, () -> getDownload(aiSkillId, "draft", null));

        assertThatThrownBy(() -> publish(OTHER_WORKFLOW_ID, skillsTask(aiSkillId)))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testNameCanBeReusedAfterDelete() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        long newAiSkillId = createAiSkill("notes", 1);

        assertThat(newAiSkillId).isNotEqualTo(aiSkillId);
        assertThat(aiSkillFacade.getAiSkills())
            .extracting(AiSkill::getName)
            .containsExactly("notes");
    }

    @Test
    void testLastReleaseRemovesRowsAndFiles() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        changeAiSkill(aiSkillId, 2);

        List<FileEntry> fileEntries = getFileEntries(aiSkillId);

        aiSkillFacade.deleteAiSkill(aiSkillId);

        release(WORKFLOW_ID);

        assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
        assertThat(getVersionNumbers(aiSkillId)).isEmpty();
        assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();
        assertThat(fileEntries)
            .hasSize(2)
            .noneMatch(this::isReadable);

        release(WORKFLOW_ID);
    }

    @Test
    void testReleaseKeepsAVersionAnotherWorkflowUses() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));
        publish(OTHER_WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 1));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        release(WORKFLOW_ID);

        assertThat(workflowAiSkillVersionRepository.findAllByWorkflowId(WORKFLOW_ID)).isEmpty();
        assertThat(aiSkillRepository.findById(aiSkillId)).isPresent();
        assertThat(getDownload(aiSkillId, OTHER_WORKFLOW_ID, 1).version()).isEqualTo(1);
    }

    @Test
    void testReleaseKeepsTheVersionsOfASkillThatIsNotDeleted() {
        long aiSkillId = createAiSkill("notes", 2);

        publish(WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 1));

        release(WORKFLOW_ID);

        assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
        assertThat(getVersionNumbers(aiSkillId)).containsExactly(2, 1);
        assertThat(getFileEntries(aiSkillId)).allMatch(this::isReadable);
    }

    @Test
    void testLastReleaseRemovesADeletedVersionOfASkillThatIsNotDeleted() {
        long aiSkillId = createAiSkill("notes", 2);

        publish(WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 1));

        AiSkillVersion aiSkillVersion = getVersion(aiSkillId, 1);

        aiSkillVersion.setDeleted(true);

        aiSkillVersionRepository.save(aiSkillVersion);

        release(WORKFLOW_ID);

        assertThat(getVersionNumbers(aiSkillId)).containsExactly(2);
        assertThat(isReadable(aiSkillVersion.getSkillFile())).isFalse();
        assertThat(getDownload(aiSkillId, null, null).version()).isEqualTo(2);
    }

    @Test
    void testFileSharedWithTheSkillRowIsNotDeletedTwice() {
        long aiSkillId = createAiSkill("notes", 2);

        publish(WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 1));

        FileEntry latestFileEntry = getVersion(aiSkillId, 2).getSkillFile();

        AiSkill aiSkill = aiSkillFacade.getAiSkill(aiSkillId);

        assertThat(aiSkill.getSkillFile()).isEqualTo(latestFileEntry);

        aiSkillFacade.deleteAiSkill(aiSkillId);

        assertThat(getVersionNumbers(aiSkillId)).containsExactly(1);

        verify(aiSkillFileStorage, never()).deleteAiSkillFile(latestFileEntry);

        release(WORKFLOW_ID);

        verify(aiSkillFileStorage, times(1)).deleteAiSkillFile(latestFileEntry);

        assertThat(isReadable(latestFileEntry)).isFalse();
    }

    @Test
    void testFileSharedWithAKeptVersionIsNotDeleted() {
        long aiSkillId = createAiSkill("notes", 2);

        AiSkillVersion secondAiSkillVersion = getVersion(aiSkillId, 2);

        FileEntry firstFileEntry = getVersion(aiSkillId, 1).getSkillFile();

        secondAiSkillVersion.setSkillFile(firstFileEntry);

        aiSkillVersionRepository.save(secondAiSkillVersion);

        publish(WORKFLOW_ID, pinnedSkillsTask(aiSkillId, 1));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        assertThat(getVersionNumbers(aiSkillId)).containsExactly(1);
        assertThat(isReadable(firstFileEntry)).isTrue();

        release(WORKFLOW_ID);

        verify(aiSkillFileStorage, times(1)).deleteAiSkillFile(firstFileEntry);
    }

    @Test
    void testRolledBackReleaseKeepsRowsAndFiles() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            release(WORKFLOW_ID);

            assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
            assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();

            transactionStatus.setRollbackOnly();
        });

        verify(aiSkillFileStorage, never()).deleteAiSkillFile(any());

        assertThat(getDownload(aiSkillId, WORKFLOW_ID, null).version()).isEqualTo(1);
    }

    @Test
    void testFilesAreDeletedOnlyAfterTheCommitAndAFailureIsNotReported() {
        long aiSkillId = createAiSkill("notes", 2);

        FileEntry firstFileEntry = getVersion(aiSkillId, 1).getSkillFile();
        FileEntry secondFileEntry = getVersion(aiSkillId, 2).getSkillFile();

        doThrow(new IllegalStateException("failed")).when(aiSkillFileStorage)
            .deleteAiSkillFile(firstFileEntry);
        doThrow(new IllegalStateException("failed")).when(aiSkillFileStorage)
            .deleteAiSkillFile(secondFileEntry);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            aiSkillFacade.deleteAiSkill(aiSkillId);

            verify(aiSkillFileStorage, never()).deleteAiSkillFile(any());
        });

        verify(aiSkillFileStorage).deleteAiSkillFile(firstFileEntry);
        verify(aiSkillFileStorage).deleteAiSkillFile(secondFileEntry);

        assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();
    }

    @Test
    void testReleaseLocksTheSkillsOfAllWorkflowsInAscendingOrder() {
        long firstAiSkillId = createAiSkill("first", 1);
        long secondAiSkillId = createAiSkill("second", 1);

        publish(WORKFLOW_ID, skillsTask(secondAiSkillId));
        publish(OTHER_WORKFLOW_ID, skillsTask(firstAiSkillId));

        aiSkillFacade.deleteAiSkill(firstAiSkillId);
        aiSkillFacade.deleteAiSkill(secondAiSkillId);

        clearInvocations(aiSkillRepository);

        release(WORKFLOW_ID, OTHER_WORKFLOW_ID);

        InOrder inOrder = inOrder(aiSkillRepository);

        inOrder.verify(aiSkillRepository)
            .findIdForUpdate(firstAiSkillId);
        inOrder.verify(aiSkillRepository)
            .findIdForUpdate(secondAiSkillId);
        inOrder.verify(aiSkillRepository, never())
            .findIdForUpdate(firstAiSkillId);

        assertThat(aiSkillRepository.findAll()).isEmpty();
    }

    @Test
    void testReleaseCleansASkillRecordedAfterTheFirstRead() {
        long firstAiSkillId = createAiSkill("first", 1);
        long secondAiSkillId = createAiSkill("second", 1);

        publish(WORKFLOW_ID, skillsTask(secondAiSkillId));

        List<FileEntry> fileEntries = getFileEntries(firstAiSkillId);

        whenWorkflow(OTHER_WORKFLOW_ID, skillsTask(firstAiSkillId));

        Answer<?> realAnswer = mockingDetails(aiSkillRepository)
            .getMockCreationSettings()
            .getDefaultAnswer();
        AtomicBoolean recorded = new AtomicBoolean();

        doAnswer(invocation -> {
            if (recorded.compareAndSet(false, true)) {
                try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
                    Future<?> future = executorService.submit(() -> {
                        publish(OTHER_WORKFLOW_ID);

                        aiSkillFacade.deleteAiSkill(firstAiSkillId);
                    });

                    future.get(30, TimeUnit.SECONDS);
                }

                clearInvocations(aiSkillRepository);
            }

            return realAnswer.answer(invocation);
        }).when(aiSkillRepository)
            .findIdForUpdate(secondAiSkillId);

        release(WORKFLOW_ID, OTHER_WORKFLOW_ID);

        assertThat(recorded).isTrue();
        assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
        assertThat(aiSkillRepository.findById(firstAiSkillId)).isEmpty();
        assertThat(aiSkillRepository.findById(secondAiSkillId)).isPresent();
        assertThat(fileEntries)
            .hasSize(1)
            .noneMatch(this::isReadable);

        verify(aiSkillRepository).findIdForUpdate(firstAiSkillId);
    }

    @Test
    void testTwoReleasesAtTheSameTimeCleanTheSharedSkills() throws Exception {
        for (int round = 0; round < 20; round++) {
            long firstAiSkillId = createAiSkill("first", 1);
            long secondAiSkillId = createAiSkill("second", 1);

            publish(WORKFLOW_ID, skillsTask(firstAiSkillId), skillsTask(secondAiSkillId));
            publish(OTHER_WORKFLOW_ID, skillsTask(secondAiSkillId), skillsTask(firstAiSkillId));

            List<FileEntry> fileEntries = new ArrayList<>(getFileEntries(firstAiSkillId));

            fileEntries.addAll(getFileEntries(secondAiSkillId));

            aiSkillFacade.deleteAiSkill(firstAiSkillId);
            aiSkillFacade.deleteAiSkill(secondAiSkillId);

            CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

            try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
                Future<?> firstFuture = executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    release(WORKFLOW_ID);

                    return null;
                });
                Future<?> secondFuture = executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    release(OTHER_WORKFLOW_ID);

                    return null;
                });

                firstFuture.get(30, TimeUnit.SECONDS);
                secondFuture.get(30, TimeUnit.SECONDS);
            }

            assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
            assertThat(aiSkillRepository.findAll()).isEmpty();
            assertThat(fileEntries)
                .hasSize(2)
                .noneMatch(this::isReadable);
        }
    }

    @Test
    void testDeletingAWorkflowReleasesItsVersions() {
        long aiSkillId = createAiSkill("notes", 1);

        publish(WORKFLOW_ID, skillsTask(aiSkillId));

        aiSkillFacade.deleteAiSkill(aiSkillId);

        WorkflowPreDeleteListener workflowPreDeleteListener = workflowPreDeleteListenerProvider.getObject();

        workflowPreDeleteListener.onWorkflowPreDelete(WORKFLOW_ID);

        assertThat(workflowAiSkillVersionRepository.findAll()).isEmpty();
        assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();
    }

    @Test
    void testPublishAndDeleteAtTheSameTime() throws Exception {
        for (int round = 0; round < 20; round++) {
            String workflowId = WORKFLOW_ID + round;

            long aiSkillId = createAiSkill("notes", 1);

            CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
            boolean published;

            try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
                Future<?> publishFuture = executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    publish(workflowId, skillsTask(aiSkillId));

                    return null;
                });
                Future<?> deleteFuture = executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    aiSkillFacade.deleteAiSkill(aiSkillId);

                    return null;
                });

                deleteFuture.get(30, TimeUnit.SECONDS);

                published = isPublished(publishFuture);
            }

            if (published) {
                assertThat(workflowAiSkillVersionRepository.findAllByWorkflowId(workflowId)).hasSize(1);
                assertThat(getDownload(aiSkillId, workflowId, null).bytes()).isNotEmpty();
            } else {
                assertThat(workflowAiSkillVersionRepository.findAllByWorkflowId(workflowId)).isEmpty();
                assertThat(aiSkillRepository.findById(aiSkillId)).isEmpty();
            }
        }
    }

    private static void assertNotFound(long aiSkillId, Runnable runnable) {
        assertThatThrownBy(runnable::run)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + aiSkillId);
    }

    private void changeAiSkill(long aiSkillId, int version) {
        aiSkillFacade.updateAiSkillContent(aiSkillId, "notes.txt", "Notes of version " + version);
    }

    private long createAiSkill(String name, int versionCount) {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions(name, null, "Read the notes.");

        for (int version = 2; version <= versionCount; version++) {
            changeAiSkill(aiSkill.getId(), version);
        }

        return aiSkill.getId();
    }

    private AiSkillVersionDownload getDownload(
        long aiSkillId, @Nullable String workflowId, @Nullable Integer pinnedVersion) {

        return aiSkillFacade.getAiSkillVersionDownload(
            aiSkillId, new AiSkillVersionSelector(workflowId, null, pinnedVersion));
    }

    private List<FileEntry> getFileEntries(long aiSkillId) {
        return aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkillId)
            .stream()
            .map(AiSkillVersion::getSkillFile)
            .toList();
    }

    private AiSkillVersion getVersion(long aiSkillId, int version) {
        return aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkillId, version)
            .orElseThrow();
    }

    private List<Integer> getVersionNumbers(long aiSkillId) {
        return aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkillId)
            .stream()
            .map(AiSkillVersion::getVersion)
            .toList();
    }

    private static boolean isPublished(Future<?> publishFuture) throws Exception {
        try {
            publishFuture.get(30, TimeUnit.SECONDS);

            return true;
        } catch (ExecutionException executionException) {
            assertThat(executionException).hasCauseInstanceOf(ConfigurationException.class);

            return false;
        }
    }

    private boolean isReadable(FileEntry fileEntry) {
        try {
            byte[] bytes = aiSkillFileStorage.readAiSkillFileBytes(fileEntry);

            return bytes.length > 0;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static String pinnedSkillsTask(long aiSkillId, int version) {
        return """
            {"name": "skills_1", "type": "aiAgentUtils/v1/skillsTool", "parameters": \
            {"skills": [%s], "skillVersions": [{"skillId": %s, "version": %s}]}}""".formatted(aiSkillId, aiSkillId,
            version);
    }

    private void publish(String workflowId, String... tasks) {
        if (tasks.length > 0) {
            whenWorkflow(workflowId, tasks);
        }

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            workflowPublishListener.onBeforeWorkflowsPublish(List.of(workflowId), true);
            workflowPublishListener.onWorkflowsPublish(List.of(workflowId));
        });
    }

    private void release(String... workflowIds) {
        workflowPublishListener.onPublishedWorkflowsDelete(List.of(workflowIds));
    }

    private static String skillsTask(long aiSkillId) {
        return """
            {"name": "skills_1", "type": "aiAgentUtils/v1/skillsTool", "parameters": {"skills": [%s]}}"""
            .formatted(aiSkillId);
    }

    private void whenWorkflow(String workflowId, String... tasks) {
        String definition = "{\"tasks\": [%s]}".formatted(String.join(",", tasks));

        when(workflowService.getWorkflow(workflowId))
            .thenReturn(new Workflow(workflowId, definition, Workflow.Format.JSON));
    }
}
