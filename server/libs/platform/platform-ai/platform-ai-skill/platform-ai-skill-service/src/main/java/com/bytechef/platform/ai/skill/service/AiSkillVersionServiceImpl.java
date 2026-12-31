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
import com.bytechef.platform.ai.skill.domain.WorkflowAiSkillVersion;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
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

    private static final int UNPINNED_VERSION = 0;

    private final AiSkillRepository aiSkillRepository;
    private final AiSkillVersionRepository aiSkillVersionRepository;
    private final WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    AiSkillVersionServiceImpl(
        AiSkillRepository aiSkillRepository, AiSkillVersionRepository aiSkillVersionRepository,
        WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository) {

        this.aiSkillRepository = aiSkillRepository;
        this.aiSkillVersionRepository = aiSkillVersionRepository;
        this.workflowAiSkillVersionRepository = workflowAiSkillVersionRepository;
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
    public Optional<AiSkillVersion> fetchSelectableVersion(long aiSkillId, @Nullable Integer pinnedVersion) {
        boolean selectable = aiSkillRepository.findById(aiSkillId)
            .filter(aiSkill -> !aiSkill.isDeleted())
            .isPresent();

        if (!selectable) {
            return Optional.empty();
        }

        if (pinnedVersion == null) {
            return aiSkillVersionRepository.findFirstByAiSkillIdAndDeletedFalseOrderByVersionDesc(aiSkillId);
        }

        return aiSkillVersionRepository.findByAiSkillIdAndVersion(aiSkillId, pinnedVersion)
            .filter(aiSkillVersion -> !aiSkillVersion.isDeleted());
    }

    @Override
    @Transactional(readOnly = true)
    public AiSkillVersion getAiSkillVersion(
        long aiSkillId, @Nullable String workflowId, @Nullable Integer pinnedVersion) {

        AiSkill aiSkill = aiSkillRepository.findById(aiSkillId)
            .orElseThrow(() -> toAiSkillNotFoundException(aiSkillId));

        if (pinnedVersion != null) {
            return getPinnedVersion(aiSkill, workflowId, pinnedVersion);
        }

        if (workflowId != null) {
            Optional<AiSkillVersion> recordedVersion = fetchRecordedVersion(aiSkillId, workflowId);

            if (recordedVersion.isPresent()) {
                return recordedVersion.get();
            }
        }

        if (aiSkill.isDeleted()) {
            throw toAiSkillNotFoundException(aiSkillId);
        }

        return aiSkillVersionRepository.findFirstByAiSkillIdAndDeletedFalseOrderByVersionDesc(aiSkillId)
            .orElseThrow(() -> toAiSkillNotFoundException(aiSkillId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkillVersion> getVersions(long aiSkillId) {
        return aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(aiSkillId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkflowAiSkillVersion> getWorkflowVersions(long aiSkillId) {
        return workflowAiSkillVersionRepository.findAllByAiSkillId(aiSkillId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AiSkill lockAiSkill(long id) {
        return aiSkillRepository.findIdForUpdate(id)
            .flatMap(aiSkillRepository::findById)
            .orElseThrow(() -> toAiSkillNotFoundException(id));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Set<Long> lockExistingAiSkills(Collection<Long> ids) {
        Set<Long> existingIds = new LinkedHashSet<>();

        for (long id : new TreeSet<>(ids)) {
            aiSkillRepository.findIdForUpdate(id)
                .flatMap(aiSkillRepository::findById)
                .filter(aiSkill -> !aiSkill.isDeleted())
                .ifPresent(aiSkill -> existingIds.add(aiSkill.getId()));
        }

        return existingIds;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void markVersionDeleted(long id) {
        AiSkillVersion aiSkillVersion = aiSkillVersionRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("AiSkillVersion not found with id: " + id));

        aiSkillVersion.setDeleted(true);

        aiSkillVersionRepository.save(aiSkillVersion);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordVersion(String workflowId, long aiSkillId, @Nullable Integer pinnedVersion) {
        int recordedPinnedVersion = pinnedVersion == null ? UNPINNED_VERSION : pinnedVersion;

        Optional<WorkflowAiSkillVersion> recordedVersion =
            workflowAiSkillVersionRepository.findByWorkflowIdAndAiSkillIdAndPinnedVersion(
                workflowId, aiSkillId, recordedPinnedVersion);

        if (recordedVersion.isPresent()) {
            return;
        }

        Optional<AiSkillVersion> selectableVersion = fetchSelectableVersion(aiSkillId, pinnedVersion);

        if (selectableVersion.isEmpty()) {
            return;
        }

        AiSkillVersion aiSkillVersion = selectableVersion.get();

        WorkflowAiSkillVersion workflowAiSkillVersion = new WorkflowAiSkillVersion();

        workflowAiSkillVersion.setAiSkillId(aiSkillId);
        workflowAiSkillVersion.setAiSkillVersionId(aiSkillVersion.getId());
        workflowAiSkillVersion.setPinnedVersion(recordedPinnedVersion);
        workflowAiSkillVersion.setWorkflowId(workflowId);

        workflowAiSkillVersionRepository.save(workflowAiSkillVersion);
    }

    private Optional<AiSkillVersion> fetchRecordedVersion(long aiSkillId, String workflowId) {
        return workflowAiSkillVersionRepository
            .findByWorkflowIdAndAiSkillIdAndPinnedVersion(workflowId, aiSkillId, UNPINNED_VERSION)
            .flatMap(
                workflowAiSkillVersion -> aiSkillVersionRepository.findById(
                    workflowAiSkillVersion.getAiSkillVersionId()));
    }

    private AiSkillVersion getPinnedVersion(AiSkill aiSkill, @Nullable String workflowId, int pinnedVersion) {
        AiSkillVersion aiSkillVersion = aiSkillVersionRepository
            .findByAiSkillIdAndVersion(aiSkill.getId(), pinnedVersion)
            .orElseThrow(() -> toVersionNotFoundException(aiSkill.getId(), pinnedVersion));

        if ((!aiSkill.isDeleted() && !aiSkillVersion.isDeleted()) || isRecorded(workflowId, aiSkillVersion)) {
            return aiSkillVersion;
        }

        if (aiSkill.isDeleted()) {
            throw toAiSkillNotFoundException(aiSkill.getId());
        }

        throw toVersionNotFoundException(aiSkill.getId(), pinnedVersion);
    }

    private boolean isRecorded(@Nullable String workflowId, AiSkillVersion aiSkillVersion) {
        if (workflowId == null) {
            return false;
        }

        return workflowAiSkillVersionRepository.findAllByWorkflowId(workflowId)
            .stream()
            .anyMatch(
                workflowAiSkillVersion -> Objects.equals(
                    workflowAiSkillVersion.getAiSkillVersionId(), aiSkillVersion.getId()));
    }

    private static IllegalArgumentException toAiSkillNotFoundException(long aiSkillId) {
        return new IllegalArgumentException("AiSkill not found with id: " + aiSkillId);
    }

    private static IllegalArgumentException toVersionNotFoundException(long aiSkillId, int version) {
        return new IllegalArgumentException("Version " + version + " of AiSkill with id: " + aiSkillId + " not found");
    }
}
