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
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.jspecify.annotations.Nullable;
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
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class SkillVersionRunIntTest {

    private static final String AGENT_DEFINITION = """
        {"tasks": [{"name": "aiAgent_1", "type": "aiAgent/v1/chat", "clusterElements": {"tools": [%s]}}]}
        """;
    private static final String NESTED_AGENT = """
        {"name": "aiAgent_2", "type": "aiAgent/v1/aiAgent", "clusterElements": {"tools": [%s]}}
        """;
    private static final String NOTES = "notes.txt";
    private static final String SKILLS_TOOL = """
        {"name": "skillsTool_1", "type": "aiAgentUtils/v1/skillsTool", "parameters": {"skills": [%s]}}
        """;

    private long aiSkillId;

    @Autowired
    private AiSkillFacade aiSkillFacade;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @MockitoBean
    private JobService jobService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    @Autowired
    private WorkflowPublishListener workflowPublishListener;

    @MockitoBean
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        AiSkill aiSkill = aiSkillFacade.createAiSkillFromInstructions("notes", null, "Read the notes.");

        aiSkillId = aiSkill.getId();

        aiSkillFacade.updateAiSkillContent(aiSkillId, NOTES, "Old");
    }

    @AfterEach
    void afterEach() {
        workflowAiSkillVersionRepository.deleteAll();
        aiSkillRepository.deleteAll();
    }

    @Test
    void testAPublishedWorkflowRunsTheRecordedVersionAndTheDraftTheLatest() throws IOException {
        publish("published", SKILLS_TOOL.formatted(aiSkillId));

        aiSkillFacade.updateAiSkillContent(aiSkillId, NOTES, "New");

        assertThat(readNotes("published", 5L)).isEqualTo("Old");
        assertThat(readNotes("published", null)).isEqualTo("Old");
        assertThat(readNotes("draft", null)).isEqualTo("New");
        assertThat(readNotes(null, null)).isEqualTo("New");
    }

    @Test
    void testASuspendedRunKeepsItsVersionAfterASecondPublish() throws IOException {
        publish("first", SKILLS_TOOL.formatted(aiSkillId));

        Job suspendedJob = new Job();

        suspendedJob.setWorkflowId("first");

        when(jobService.getJob(5L)).thenReturn(suspendedJob);

        aiSkillFacade.updateAiSkillContent(aiSkillId, NOTES, "New");

        publish("second", SKILLS_TOOL.formatted(aiSkillId));

        aiSkillFacade.updateAiSkillContent(aiSkillId, NOTES, "Newest");

        assertThat(readNotes("first", 5L)).isEqualTo("Old");
        assertThat(readNotes(null, 5L)).isEqualTo("Old");
        assertThat(readNotes("second", 6L)).isEqualTo("New");
        assertThat(readNotes("draft", null)).isEqualTo("Newest");
    }

    @Test
    void testANestedAgentRunsTheVersionRecordedForTheOuterWorkflow() throws IOException {
        publish("published", NESTED_AGENT.formatted(SKILLS_TOOL.formatted(aiSkillId)));

        aiSkillFacade.updateAiSkillContent(aiSkillId, NOTES, "New");

        assertThat(readNotes("published", 5L)).isEqualTo("Old");
    }

    private void publish(String workflowId, String tool) {
        when(workflowService.getWorkflow(workflowId))
            .thenReturn(new Workflow(workflowId, AGENT_DEFINITION.formatted(tool), Workflow.Format.JSON));

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            workflowPublishListener.onBeforeWorkflowsPublish(List.of(workflowId), true);
            workflowPublishListener.onWorkflowsPublish(List.of(workflowId));
        });
    }

    private String readNotes(@Nullable String workflowId, @Nullable Long jobId) throws IOException {
        AiSkillVersionDownload aiSkillVersionDownload = aiSkillFacade.getAiSkillVersionDownload(
            aiSkillId, new AiSkillVersionSelector(workflowId, jobId, null));

        try (ZipInputStream zipInputStream = new ZipInputStream(
            new ByteArrayInputStream(aiSkillVersionDownload.bytes()))) {

            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (NOTES.equals(zipEntry.getName())) {
                    return new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }

        throw new IllegalStateException("The skill has no " + NOTES);
    }
}
