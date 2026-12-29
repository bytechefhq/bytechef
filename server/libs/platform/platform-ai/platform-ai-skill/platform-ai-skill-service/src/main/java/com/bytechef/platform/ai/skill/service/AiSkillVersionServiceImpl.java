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
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
class AiSkillVersionServiceImpl implements AiSkillVersionService {

    private final AiSkillRepository aiSkillRepository;
    private final AiSkillVersionRepository aiSkillVersionRepository;

    AiSkillVersionServiceImpl(
        AiSkillRepository aiSkillRepository, AiSkillVersionRepository aiSkillVersionRepository) {

        this.aiSkillRepository = aiSkillRepository;
        this.aiSkillVersionRepository = aiSkillVersionRepository;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AiSkillVersion createVersion(
        AiSkill aiSkill, FileEntry skillFile, String contentHash, @Nullable Integer restoredFromVersion) {

        int maxVersion = aiSkillVersionRepository.findMaxVersion(aiSkill.getId())
            .orElse(0);

        AiSkillVersion aiSkillVersion = new AiSkillVersion();

        aiSkillVersion.setAiSkillId(aiSkill.getId());
        aiSkillVersion.setContentHash(contentHash);
        aiSkillVersion.setDescription(aiSkill.getDescription());
        aiSkillVersion.setName(aiSkill.getName());
        aiSkillVersion.setRestoredFromVersion(restoredFromVersion);
        aiSkillVersion.setSkillFile(skillFile);
        aiSkillVersion.setVersion(maxVersion + 1);

        return aiSkillVersionRepository.save(aiSkillVersion);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AiSkillVersion> fetchLatestVersion(long aiSkillId) {
        return aiSkillVersionRepository.findFirstByAiSkillIdAndDeletedFalseOrderByVersionDesc(aiSkillId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkillVersion> getVersions(long aiSkillId) {
        return aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkillId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AiSkill lockAiSkill(long id) {
        return aiSkillRepository.findIdForUpdate(id)
            .flatMap(aiSkillRepository::findById)
            .orElseThrow(() -> new IllegalArgumentException("AiSkill not found with id: " + id));
    }
}
