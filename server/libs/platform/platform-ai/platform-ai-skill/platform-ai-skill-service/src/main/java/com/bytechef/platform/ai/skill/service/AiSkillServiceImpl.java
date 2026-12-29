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

import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
class AiSkillServiceImpl implements AiSkillService {

    private static final String DELETED_NAME_PREFIX = "deleted:";

    private final AiSkillRepository aiSkillRepository;

    AiSkillServiceImpl(AiSkillRepository aiSkillRepository) {
        this.aiSkillRepository = aiSkillRepository;
    }

    @Override
    public AiSkill createAiSkill(AiSkill aiSkill) {
        return aiSkillRepository.save(aiSkill);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByName(String name) {
        return aiSkillRepository.existsByName(name);
    }

    @Override
    @Transactional(readOnly = true)
    public AiSkill getAiSkill(long id) {
        return aiSkillRepository.findById(id)
            .filter(aiSkill -> !aiSkill.isDeleted())
            .orElseThrow(() -> new IllegalArgumentException("AiSkill not found with id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkill> getAiSkills() {
        return aiSkillRepository.findAllByDeletedFalse();
    }

    @Override
    public void markAiSkillDeleted(long id) {
        AiSkill existingAiSkill = getAiSkill(id);

        existingAiSkill.setDeleted(true);
        existingAiSkill.setName(DELETED_NAME_PREFIX + id);

        aiSkillRepository.save(existingAiSkill);
    }

    @Override
    public AiSkill updateAiSkill(long id, String name, @Nullable String description, FileEntry skillFile) {
        AiSkill existingAiSkill = getAiSkill(id);

        existingAiSkill.setName(name);
        existingAiSkill.setDescription(description);
        existingAiSkill.setSkillFile(skillFile);

        return aiSkillRepository.save(existingAiSkill);
    }

    @Override
    public AiSkill updateAiSkillTags(long id, List<Long> tagIds) {
        AiSkill existingAiSkill = getAiSkill(id);

        existingAiSkill.setTagIds(tagIds);

        return aiSkillRepository.save(existingAiSkill);
    }
}
