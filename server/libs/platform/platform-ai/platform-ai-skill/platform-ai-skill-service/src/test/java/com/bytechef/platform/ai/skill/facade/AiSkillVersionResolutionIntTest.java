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
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.domain.WorkflowAiSkillVersion;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillVersionResolutionIntTest {

    private static final String WORKFLOW_ID = "workflow";

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @Autowired
    private AiSkillFileStorage aiSkillFileStorage;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @MockitoBean
    private JobService jobService;

    @Autowired
    private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    @AfterEach
    void afterEach() {
        workflowAiSkillVersionRepository.deleteAll();
        aiSkillRepository.deleteAll();
    }

    @Test
    void testDraftUsesLatest() {
        long id = createAiSkillWithTwoVersions();

        AiSkillVersionDownload download = getDownload(id, "draft", null, null);

        assertThat(download.version()).isEqualTo(2);
        assertThat(download.bytes()).isEqualTo(readVersionBytes(id, 2));
    }

    @Test
    void testPublishedWorkflowUsesRecordedVersion() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);

        AiSkillVersionDownload download = getDownload(id, WORKFLOW_ID, null, null);

        assertThat(download.version()).isEqualTo(1);
        assertThat(download.bytes()).isEqualTo(readVersionBytes(id, 1));
    }

    @Test
    void testPinWinsOverRecordedVersion() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);

        assertThat(getDownload(id, WORKFLOW_ID, null, 2).version()).isEqualTo(2);
        assertThatThrownBy(() -> getDownload(id, WORKFLOW_ID, null, 7))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Version 7 of AiSkill with id: " + id + " not found");
    }

    @Test
    void testPinnedAndUnpinnedStepOfOneWorkflow() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 2, 0);
        saveRow(id, 1, 1);

        assertThat(getDownload(id, WORKFLOW_ID, null, 1).version()).isEqualTo(1);
        assertThat(getDownload(id, WORKFLOW_ID, null, null).version()).isEqualTo(2);
    }

    @Test
    void testMissingWorkflowIdIsReadFromTheJob() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);

        whenJobHasWorkflowId(WORKFLOW_ID);

        assertThat(getDownload(id, null, 5L, null).version()).isEqualTo(1);
    }

    @Test
    void testUnknownWorkflowOfAJobFails() {
        long id = createAiSkillWithTwoVersions();

        String message = "Cannot determine the workflow of job 5, so the version of skill " + id + " is unknown";
        RuntimeException jobException = new IllegalStateException("No job");

        when(jobService.getJob(5L)).thenThrow(jobException);

        assertThatThrownBy(() -> getDownload(id, null, 5L, null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(message)
            .hasCause(jobException);

        when(jobService.getJob(6L)).thenReturn(new Job());

        assertThatThrownBy(() -> getDownload(id, null, 6L, 1))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Cannot determine the workflow of job 6, so the version of skill " + id + " is unknown");
    }

    @Test
    void testNoWorkflowAndNoJobUsesLatest() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);

        assertThat(getDownload(id, null, null, null).version()).isEqualTo(2);
    }

    @Test
    void testDeletedSkillRunsOnlyForAWorkflowWithARow() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);
        deleteSkill(id);

        assertThat(getDownload(id, WORKFLOW_ID, null, null).version()).isEqualTo(1);
        assertThat(getDownload(id, WORKFLOW_ID, null, 1).version()).isEqualTo(1);
        assertThatThrownBy(() -> getDownload(id, "draft", null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
        assertThatThrownBy(() -> getDownload(id, null, null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
    }

    @Test
    void testRecordedVersionRunsAfterItIsDeleted() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 1, 0);

        AiSkillVersion aiSkillVersion = getVersion(id, 1);

        aiSkillVersion.setDeleted(true);

        aiSkillVersionRepository.save(aiSkillVersion);

        AiSkillVersionDownload download = getDownload(id, WORKFLOW_ID, null, null);

        assertThat(download.version()).isEqualTo(1);
        assertThat(download.bytes()).isEqualTo(readVersionBytes(id, 1));
    }

    @Test
    void testDraftPinnedToADeletedVersionFails() {
        long id = createAiSkillWithTwoVersions();

        AiSkillVersion aiSkillVersion = getVersion(id, 1);

        aiSkillVersion.setDeleted(true);

        aiSkillVersionRepository.save(aiSkillVersion);

        assertThatThrownBy(() -> getDownload(id, "draft", null, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Version 1 of AiSkill with id: " + id + " not found");
        assertThatThrownBy(() -> getDownload(id, null, null, 1))
            .isInstanceOf(IllegalArgumentException.class);

        saveRow(id, 1, 1);

        assertThat(getDownload(id, WORKFLOW_ID, null, 1).version()).isEqualTo(1);
    }

    @Test
    void testDraftPinnedToAKeptVersionOfADeletedSkillFails() {
        long id = createAiSkillWithTwoVersions();

        saveRow(id, 2, 0);
        deleteSkill(id);

        assertThatThrownBy(() -> getDownload(id, "draft", null, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
        assertThatThrownBy(() -> getDownload(id, WORKFLOW_ID, null, 1))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("AiSkill not found with id: " + id);
    }

    @Test
    void testNameAndDescriptionComeFromTheVersion() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("original", null, "Do things.");

        long id = aiSkill.getId();

        aiSkillFacade.updateAiSkill(id, "renamed", "Second");

        AiSkillVersionDownload firstDownload = getDownload(id, null, null, 1);
        AiSkillVersionDownload latestDownload = getDownload(id, null, null, null);

        assertThat(firstDownload.name()).isEqualTo("original");
        assertThat(firstDownload.description()).isNull();
        assertThat(latestDownload.name()).isEqualTo("renamed");
        assertThat(latestDownload.description()).isEqualTo("Second");
    }

    private long createAiSkillWithTwoVersions() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("versioned", null, "First instructions.");

        aiSkillFacade.createAdditionalFilesInSkill(aiSkill.getId(), Map.of("second.txt", "Second"));

        return aiSkill.getId();
    }

    private void deleteSkill(long id) {
        AiSkill aiSkill = aiSkillRepository.findById(id)
            .orElseThrow();

        aiSkill.setDeleted(true);

        aiSkillRepository.save(aiSkill);
    }

    private AiSkillVersionDownload getDownload(long id, String workflowId, Long jobId, Integer pinnedVersion) {
        return aiSkillFacade.getAiSkillVersionDownload(
            id, new AiSkillVersionSelector(workflowId, jobId, pinnedVersion));
    }

    private AiSkillVersion getVersion(long id, int version) {
        return aiSkillVersionRepository.findByAiSkillIdAndVersion(id, version)
            .orElseThrow();
    }

    private byte[] readVersionBytes(long id, int version) {
        AiSkillVersion aiSkillVersion = getVersion(id, version);

        return aiSkillFileStorage.readAiSkillFileBytes(aiSkillVersion.getSkillFile());
    }

    private void saveRow(long id, int version, int pinnedVersion) {
        AiSkillVersion aiSkillVersion = getVersion(id, version);

        WorkflowAiSkillVersion workflowAiSkillVersion = new WorkflowAiSkillVersion();

        workflowAiSkillVersion.setWorkflowId(WORKFLOW_ID);
        workflowAiSkillVersion.setAiSkillId(id);
        workflowAiSkillVersion.setPinnedVersion(pinnedVersion);
        workflowAiSkillVersion.setAiSkillVersionId(aiSkillVersion.getId());

        workflowAiSkillVersionRepository.save(workflowAiSkillVersion);
    }

    private void whenJobHasWorkflowId(String workflowId) {
        Job job = new Job();

        job.setWorkflowId(workflowId);

        when(jobService.getJob(5L)).thenReturn(job);
    }
}
