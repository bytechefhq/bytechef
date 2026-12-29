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

package com.bytechef.platform.ai.skill.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.domain.WorkflowAiSkillVersion;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
class AiSkillVersionRepositoryIntTest {

    @Nested
    @SpringBootTest(classes = AiSkillIntTestConfiguration.class)
    @Import(PostgreSQLContainerConfiguration.class)
    class PostgreSqlTest extends TestCases {
    }

    @Nested
    @SpringBootTest(classes = AiSkillIntTestConfiguration.class)
    @Import(H2DataSourceConfiguration.class)
    class H2Test extends TestCases {
    }

    abstract static class TestCases {

        @Autowired
        private AiSkillRepository aiSkillRepository;

        @Autowired
        private AiSkillVersionRepository aiSkillVersionRepository;

        @Autowired
        private PlatformTransactionManager platformTransactionManager;

        @Autowired
        private WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

        @AfterEach
        void afterEach() {
            workflowAiSkillVersionRepository.deleteAll();
            aiSkillRepository.deleteAll();
        }

        @Test
        void testVersionNumberIsUniquePerSkill() {
            AiSkill aiSkill = saveAiSkill("Unique Version Skill");

            saveAiSkillVersion(aiSkill, 1, false);

            assertThatThrownBy(() -> saveAiSkillVersion(aiSkill, 1, false))
                .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        void testWorkflowHasOneUnpinnedRowPerSkill() {
            AiSkill aiSkill = saveAiSkill("Unpinned Skill");

            AiSkillVersion aiSkillVersion = saveAiSkillVersion(aiSkill, 1, false);

            saveWorkflowAiSkillVersion("workflow", aiSkillVersion, 0);

            assertThatThrownBy(() -> saveWorkflowAiSkillVersion("workflow", aiSkillVersion, 0))
                .isInstanceOf(DataIntegrityViolationException.class);

            saveWorkflowAiSkillVersion("workflow", aiSkillVersion, 2);

            assertThat(workflowAiSkillVersionRepository.findAllByWorkflowId("workflow")).hasSize(2);
            assertThat(workflowAiSkillVersionRepository.findAllByAiSkillId(aiSkill.getId())).hasSize(2);
            assertThat(
                workflowAiSkillVersionRepository.findByWorkflowIdAndAiSkillIdAndPinnedVersion(
                    "workflow", aiSkill.getId(), 2))
                        .map(WorkflowAiSkillVersion::getAiSkillVersionId)
                        .contains(aiSkillVersion.getId());
        }

        @Test
        void testVersionInUseCannotBeDeleted() {
            AiSkill aiSkill = saveAiSkill("Used Skill");

            AiSkillVersion aiSkillVersion = saveAiSkillVersion(aiSkill, 1, false);

            saveWorkflowAiSkillVersion("workflow", aiSkillVersion, 0);

            assertThat(workflowAiSkillVersionRepository.existsByAiSkillVersionId(aiSkillVersion.getId())).isTrue();
            assertThatThrownBy(() -> aiSkillVersionRepository.deleteById(aiSkillVersion.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);

            workflowAiSkillVersionRepository.deleteAllByWorkflowId("workflow");

            aiSkillVersionRepository.deleteById(aiSkillVersion.getId());

            assertThat(workflowAiSkillVersionRepository.existsByAiSkillVersionId(aiSkillVersion.getId())).isFalse();
        }

        @Test
        void testFindMaxVersionCountsDeletedVersions() {
            AiSkill aiSkill = saveAiSkill("Deleted Version Skill");

            assertThat(aiSkillVersionRepository.findMaxVersion(aiSkill.getId())).isEmpty();

            AiSkillVersion firstAiSkillVersion = saveAiSkillVersion(aiSkill, 1, false);
            AiSkillVersion secondAiSkillVersion = saveAiSkillVersion(aiSkill, 2, true);

            assertThat(aiSkillVersionRepository.findMaxVersion(aiSkill.getId())).contains(2);
            assertThat(
                aiSkillVersionRepository.findFirstByAiSkillIdAndDeletedFalseOrderByVersionDesc(aiSkill.getId()))
                    .contains(firstAiSkillVersion);
            assertThat(aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkill.getId(), 2))
                .contains(secondAiSkillVersion);
            assertThat(aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkill.getId()))
                .containsExactly(secondAiSkillVersion, firstAiSkillVersion);
        }

        @Test
        void testDeletingSkillRemovesItsVersions() {
            AiSkill aiSkill = saveAiSkill("Removed Skill");

            AiSkillVersion aiSkillVersion = saveAiSkillVersion(aiSkill, 1, false);

            aiSkillRepository.deleteById(aiSkill.getId());

            assertThat(aiSkillVersionRepository.findById(aiSkillVersion.getId())).isEmpty();
        }

        @Test
        void testFindIdForUpdate() {
            AiSkill aiSkill = saveAiSkill("Locked Skill");

            TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

            transactionTemplate.executeWithoutResult(
                transactionStatus -> assertThat(aiSkillRepository.findIdForUpdate(aiSkill.getId()))
                    .contains(aiSkill.getId()));
        }

        @Test
        void testFindAllByDeletedFalse() {
            AiSkill aiSkill = saveAiSkill("Kept Skill");
            AiSkill deletedAiSkill = saveAiSkill("Deleted Skill");

            deletedAiSkill.setDeleted(true);

            aiSkillRepository.save(deletedAiSkill);

            assertThat(aiSkillRepository.findAllByDeletedFalse()).containsExactly(aiSkill);
        }

        private AiSkill saveAiSkill(String name) {
            AiSkill aiSkill = new AiSkill();

            aiSkill.setName(name);
            aiSkill.setSkillFile(newSkillFile(name));

            return aiSkillRepository.save(aiSkill);
        }

        private AiSkillVersion saveAiSkillVersion(AiSkill aiSkill, int version, boolean deleted) {
            AiSkillVersion aiSkillVersion = new AiSkillVersion();

            aiSkillVersion.setAiSkillId(aiSkill.getId());
            aiSkillVersion.setVersion(version);
            aiSkillVersion.setName(aiSkill.getName());
            aiSkillVersion.setSkillFile(newSkillFile(aiSkill.getName()));
            aiSkillVersion.setDeleted(deleted);

            return aiSkillVersionRepository.save(aiSkillVersion);
        }

        private WorkflowAiSkillVersion saveWorkflowAiSkillVersion(
            String workflowId, AiSkillVersion aiSkillVersion, int pinnedVersion) {

            WorkflowAiSkillVersion workflowAiSkillVersion = new WorkflowAiSkillVersion();

            workflowAiSkillVersion.setWorkflowId(workflowId);
            workflowAiSkillVersion.setAiSkillId(aiSkillVersion.getAiSkillId());
            workflowAiSkillVersion.setPinnedVersion(pinnedVersion);
            workflowAiSkillVersion.setAiSkillVersionId(aiSkillVersion.getId());

            return workflowAiSkillVersionRepository.save(workflowAiSkillVersion);
        }

        private static FileEntry newSkillFile(String name) {
            return new FileEntry("skill", "application/zip", name + ".skill", "url-" + name);
        }
    }
}
