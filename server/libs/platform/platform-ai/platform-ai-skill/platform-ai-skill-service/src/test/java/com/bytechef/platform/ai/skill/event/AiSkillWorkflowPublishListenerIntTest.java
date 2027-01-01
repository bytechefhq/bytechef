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

package com.bytechef.platform.ai.skill.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillWorkflowPublishListenerIntTest {

    private static final long MISSING_SKILL_ID = 987654L;
    private static final String WORKFLOW_ID = "workflow";

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @MockitoSpyBean
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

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
    void testRecordsLatestAndPinnedVersionsOfOneWorkflow() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        whenWorkflow(
            WORKFLOW_ID, skillsTask("latest_1", false, aiSkillId), pinnedSkillsTask("pinned_1", aiSkillId, 1));

        publish(true, WORKFLOW_ID);

        assertThat(findRows(WORKFLOW_ID)).containsExactlyInAnyOrder(
            tuple(aiSkillId, 0, getVersionId(aiSkillId, 2)), tuple(aiSkillId, 1, getVersionId(aiSkillId, 1)));
    }

    @Test
    void testRecordsTheVersionsOfEachWorkflow() {
        long firstAiSkillId = createAiSkillWithTwoVersions("first");
        long secondAiSkillId = createAiSkillWithTwoVersions("second");

        whenWorkflow(WORKFLOW_ID, skillsTask("skills_1", false, firstAiSkillId, firstAiSkillId));
        whenWorkflow("other", skillsTask("skills_1", false, secondAiSkillId));
        whenWorkflow("none");

        publish(true, WORKFLOW_ID, "other", "none");

        assertThat(findRows(WORKFLOW_ID)).containsExactly(tuple(firstAiSkillId, 0, getVersionId(firstAiSkillId, 2)));
        assertThat(findRows("other")).containsExactly(tuple(secondAiSkillId, 0, getVersionId(secondAiSkillId, 2)));
        assertThat(findRows("none")).isEmpty();
    }

    @Test
    void testMissingSkillUnderADisabledNodeDoesNotStopThePublish() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        whenWorkflow(
            WORKFLOW_ID, skillsTask("missing_1", true, MISSING_SKILL_ID), skillsTask("skills_1", true, aiSkillId));

        publish(true, WORKFLOW_ID);

        assertThat(findRows(WORKFLOW_ID)).containsExactly(tuple(aiSkillId, 0, getVersionId(aiSkillId, 2)));
    }

    @Test
    void testMissingSkillStopsThePublish() {
        whenWorkflow(WORKFLOW_ID, skillsTask("skills_1", false, MISSING_SKILL_ID));

        assertPublishStops(getMissingSkillMessage(MISSING_SKILL_ID), AiSkillErrorType.SKILL_NOT_FOUND);
    }

    @Test
    void testMissingSkillInAWorkflowWithoutALabelNamesTheWorkflowId() {
        String definition = "{\"tasks\": [%s]}".formatted(skillsTask("skills_1", false, MISSING_SKILL_ID));

        when(workflowService.getWorkflow(WORKFLOW_ID))
            .thenReturn(new Workflow(WORKFLOW_ID, definition, Workflow.Format.JSON));

        assertThatThrownBy(() -> publish(true, WORKFLOW_ID))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageStartingWith("Workflow \"workflow\" uses a skill");
    }

    @Test
    void testDeletedSkillStopsThePublish() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        deleteSkill(aiSkillId);

        whenWorkflow(WORKFLOW_ID, skillsTask("skills_1", false, aiSkillId));

        assertPublishStops(getMissingSkillMessage(aiSkillId), AiSkillErrorType.SKILL_NOT_FOUND);
    }

    @Test
    void testMissingOrDeletedPinnedVersionStopsThePublish() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        whenWorkflow(WORKFLOW_ID, pinnedSkillsTask("skills_1", aiSkillId, 7));

        assertPublishStops(getMissingVersionMessage(aiSkillId, 7), AiSkillErrorType.SKILL_VERSION_NOT_FOUND);

        AiSkillVersion aiSkillVersion = getVersion(aiSkillId, 1);

        aiSkillVersion.setDeleted(true);

        aiSkillVersionRepository.save(aiSkillVersion);

        whenWorkflow(WORKFLOW_ID, pinnedSkillsTask("skills_1", aiSkillId, 1));

        assertPublishStops(getMissingVersionMessage(aiSkillId, 1), AiSkillErrorType.SKILL_VERSION_NOT_FOUND);
    }

    @Test
    void testUnreadablePinnedVersionStopsThePublish(CapturedOutput capturedOutput) {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        String task = pinnedSkillsTask("skills_1", aiSkillId, 1);

        whenWorkflow(WORKFLOW_ID, task.replaceAll("\"version\"\\s*:\\s*1", "\"version\": \"latest\""));

        assertPublishStops(
            "Workflow \"Label of workflow\" has an entry without a skill or without a version number in the Skill " +
                "Versions of step \"skills_1\". Complete the entry or remove it, and publish again.",
            AiSkillErrorType.SKILL_VERSIONS_INVALID);

        publish(false, WORKFLOW_ID);

        assertThat(capturedOutput.getAll())
            .contains("Published workflow workflow has an unreadable entry in the skill versions of step skills_1");
    }

    @Test
    void testMissingSkillIsLoggedWhenThePublishMustNotFail(CapturedOutput capturedOutput) {
        long aiSkillId = createAiSkillWithTwoVersions("first");
        long deletedAiSkillId = createAiSkillWithTwoVersions("second");

        deleteSkill(deletedAiSkillId);

        whenWorkflow(
            WORKFLOW_ID, skillsTask("missing_1", false, MISSING_SKILL_ID),
            skillsTask("deleted_1", false, deletedAiSkillId), pinnedSkillsTask("pinned_1", aiSkillId, 7),
            skillsTask("skills_1", false, aiSkillId));

        publish(false, WORKFLOW_ID);

        assertThat(findRows(WORKFLOW_ID)).containsExactly(tuple(aiSkillId, 0, getVersionId(aiSkillId, 2)));
        assertThat(capturedOutput.getAll())
            .contains(
                "Published workflow workflow uses skill " + MISSING_SKILL_ID +
                    " in step missing_1, but the skill no longer exists")
            .contains(
                "Published workflow workflow uses skill " + deletedAiSkillId +
                    " in step deleted_1, but the skill no longer exists")
            .contains(
                "Published workflow workflow uses version 7 of skill " + aiSkillId +
                    " in step pinned_1, but that version no longer exists");
    }

    @Test
    void testRecordingTheSameWorkflowTwiceChangesNothing() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        whenWorkflow(
            WORKFLOW_ID, skillsTask("latest_1", false, aiSkillId), pinnedSkillsTask("pinned_1", aiSkillId, 1));

        publish(true, WORKFLOW_ID);

        List<Tuple> rows = findRows(WORKFLOW_ID);

        assertThat(rows).hasSize(2);

        aiSkillFacade.updateAiSkillContent(aiSkillId, "third.txt", "Third");

        publish(true, WORKFLOW_ID);

        assertThat(getVersion(aiSkillId, 3)).isNotNull();
        assertThat(findRows(WORKFLOW_ID)).containsExactlyInAnyOrderElementsOf(rows);
    }

    @Test
    void testDeleteRemovesTheRowsOfTheGivenWorkflows() {
        long aiSkillId = createAiSkillWithTwoVersions("first");

        whenWorkflow(WORKFLOW_ID, skillsTask("skills_1", false, aiSkillId));
        whenWorkflow("other", skillsTask("skills_1", false, aiSkillId));

        publish(true, WORKFLOW_ID, "other");

        workflowPublishListener.onPublishedWorkflowsDelete(List.of(WORKFLOW_ID));

        assertThat(findRows(WORKFLOW_ID)).isEmpty();
        assertThat(findRows("other")).hasSize(1);
    }

    @Test
    void testTwoPublishesWithTheSameSkillsInOppositeOrderBothFinish() throws Exception {
        long firstAiSkillId = createAiSkillWithTwoVersions("first");
        long secondAiSkillId = createAiSkillWithTwoVersions("second");

        whenWorkflow(WORKFLOW_ID, skillsTask("skills_1", false, firstAiSkillId, secondAiSkillId));
        whenWorkflow("other", skillsTask("skills_1", false, secondAiSkillId, firstAiSkillId));

        Answer<?> realAnswer = mockingDetails(aiSkillRepository)
            .getMockCreationSettings()
            .getDefaultAnswer();
        List<Boolean> bothHoldALock = new CopyOnWriteArrayList<>();
        CountDownLatch firstLockCountDownLatch = new CountDownLatch(2);
        Set<Thread> lockingThreads = ConcurrentHashMap.newKeySet();

        doAnswer(invocation -> {
            Object lockedId = realAnswer.answer(invocation);

            if (lockingThreads.add(Thread.currentThread())) {
                firstLockCountDownLatch.countDown();

                bothHoldALock.add(firstLockCountDownLatch.await(2, TimeUnit.SECONDS));
            }

            return lockedId;
        }).when(aiSkillRepository)
            .findIdForUpdate(anyLong());

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<?> firstFuture = executorService.submit(() -> publish(true, WORKFLOW_ID));
            Future<?> secondFuture = executorService.submit(() -> publish(true, "other"));

            firstFuture.get(30, TimeUnit.SECONDS);
            secondFuture.get(30, TimeUnit.SECONDS);
        }

        assertThat(bothHoldALock).containsExactlyInAnyOrder(false, true);
        assertThat(findRows(WORKFLOW_ID)).hasSize(2);
        assertThat(findRows("other")).hasSize(2);
    }

    private void assertPublishStops(String message, AiSkillErrorType aiSkillErrorType) {
        assertThatThrownBy(() -> publish(true, WORKFLOW_ID))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(aiSkillErrorType.getErrorKey());

        assertThat(findRows(WORKFLOW_ID)).isEmpty();
    }

    private long createAiSkillWithTwoVersions(String name) {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions(name, null, "First instructions.");

        aiSkillFacade.createAdditionalFilesInSkill(aiSkill.getId(), Map.of("second.txt", "Second"));

        return aiSkill.getId();
    }

    private void deleteSkill(long aiSkillId) {
        AiSkill aiSkill = aiSkillRepository.findById(aiSkillId)
            .orElseThrow();

        aiSkill.setDeleted(true);

        aiSkillRepository.save(aiSkill);
    }

    private List<Tuple> findRows(String workflowId) {
        return workflowAiSkillVersionRepository.findAllByWorkflowId(workflowId)
            .stream()
            .map(
                workflowAiSkillVersion -> tuple(
                    workflowAiSkillVersion.getAiSkillId(), workflowAiSkillVersion.getPinnedVersion(),
                    workflowAiSkillVersion.getAiSkillVersionId()))
            .toList();
    }

    private static String getMissingSkillMessage(long aiSkillId) {
        return ("Workflow \"Label of workflow\" uses a skill that no longer exists (id %s). Remove it from step " +
            "\"skills_1\" and publish again.").formatted(aiSkillId);
    }

    private static String getMissingVersionMessage(long aiSkillId, int version) {
        return ("Workflow \"Label of workflow\" uses version %s of a skill, which no longer exists (skill id %s). " +
            "Choose another version in step \"skills_1\" and publish again.").formatted(version, aiSkillId);
    }

    private AiSkillVersion getVersion(long aiSkillId, int version) {
        return aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkillId, version)
            .orElseThrow();
    }

    private Long getVersionId(long aiSkillId, int version) {
        AiSkillVersion aiSkillVersion = getVersion(aiSkillId, version);

        return aiSkillVersion.getId();
    }

    private void publish(boolean failOnMissingReference, String... workflowIds) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            workflowPublishListener.onBeforeWorkflowsPublish(List.of(workflowIds), failOnMissingReference);
            workflowPublishListener.onWorkflowsPublish(List.of(workflowIds));
        });
    }

    private static String pinnedSkillsTask(String name, long aiSkillId, int version) {
        return """
            {"name": "%s", "type": "aiAgentUtils/v1/skillsTool", "parameters": \
            {"skills": [%s], "skillVersions": [{"skillId": %s, "version": %s}]}}""".formatted(name, aiSkillId,
            aiSkillId, version);
    }

    private static String skillsTask(String name, boolean disabled, Long... aiSkillIds) {
        return """
            {"name": "%s", "type": "aiAgentUtils/v1/skillsTool", "disabled": %s, "parameters": {"skills": %s}}"""
            .formatted(name, disabled, List.of(aiSkillIds));
    }

    private void whenWorkflow(String workflowId, String... tasks) {
        String definition = "{\"label\": \"Label of %s\", \"tasks\": [%s]}".formatted(
            workflowId, String.join(",", tasks));

        when(workflowService.getWorkflow(workflowId))
            .thenReturn(new Workflow(workflowId, definition, Workflow.Format.JSON));
    }
}
