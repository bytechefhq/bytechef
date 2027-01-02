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

package com.bytechef.platform.ai.skill.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillVersionServiceIntTest {

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @Autowired
    private AiSkillVersionRepository aiSkillVersionRepository;

    @Autowired
    private AiSkillVersionService aiSkillVersionService;

    @AfterEach
    void afterEach() {
        aiSkillRepository.deleteAll();
    }

    @Test
    void testLockAiSkillRequiresATransaction() {
        AiSkill aiSkill = saveAiSkill();

        assertThatThrownBy(() -> aiSkillVersionService.lockAiSkill(aiSkill.getId()))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void testCreateVersionRequiresATransaction() {
        AiSkill aiSkill = saveAiSkill();

        assertThatThrownBy(
            () -> aiSkillVersionService.createVersion(aiSkill, aiSkill.getSkillFile(), "a".repeat(64), null))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(aiSkillVersionRepository.count()).isZero();
    }

    private AiSkill saveAiSkill() {
        AiSkill aiSkill = new AiSkill();

        aiSkill.setName("skill");
        aiSkill.setSkillFile(new FileEntry("skill.skill", "url"));

        return aiSkillRepository.save(aiSkill);
    }
}
