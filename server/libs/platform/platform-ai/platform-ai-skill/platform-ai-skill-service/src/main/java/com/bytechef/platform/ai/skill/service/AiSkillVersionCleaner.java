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
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.repository.AiSkillVersionRepository;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class AiSkillVersionCleaner {

    private static final Logger log = LoggerFactory.getLogger(AiSkillVersionCleaner.class);

    private final AiSkillFileStorage aiSkillFileStorage;
    private final AiSkillRepository aiSkillRepository;
    private final AiSkillVersionRepository aiSkillVersionRepository;
    private final AiSkillVersionService aiSkillVersionService;
    private final WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;

    @SuppressFBWarnings("EI")
    public AiSkillVersionCleaner(
        AiSkillFileStorage aiSkillFileStorage, AiSkillRepository aiSkillRepository,
        AiSkillVersionRepository aiSkillVersionRepository, AiSkillVersionService aiSkillVersionService,
        WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository) {

        this.aiSkillFileStorage = aiSkillFileStorage;
        this.aiSkillRepository = aiSkillRepository;
        this.aiSkillVersionRepository = aiSkillVersionRepository;
        this.aiSkillVersionService = aiSkillVersionService;
        this.workflowAiSkillVersionRepository = workflowAiSkillVersionRepository;
    }

    public void release(List<String> workflowIds) {
        if (workflowIds.isEmpty()) {
            return;
        }

        Set<Long> lockedAiSkillIds = new TreeSet<>();
        List<WorkflowAiSkillVersion> workflowAiSkillVersions = workflowAiSkillVersionRepository.findAllByWorkflowIdIn(
            workflowIds);
        Set<Long> unlockedAiSkillIds = getUnlockedAiSkillIds(workflowAiSkillVersions, lockedAiSkillIds);

        while (!unlockedAiSkillIds.isEmpty()) {
            aiSkillVersionService.lockExistingAiSkills(unlockedAiSkillIds);

            lockedAiSkillIds.addAll(unlockedAiSkillIds);

            workflowAiSkillVersions = workflowAiSkillVersionRepository.findAllByWorkflowIdIn(workflowIds);
            unlockedAiSkillIds = getUnlockedAiSkillIds(workflowAiSkillVersions, lockedAiSkillIds);
        }

        for (WorkflowAiSkillVersion workflowAiSkillVersion : workflowAiSkillVersions) {
            workflowAiSkillVersionRepository.deleteById(workflowAiSkillVersion.getId());
        }

        for (long aiSkillId : lockedAiSkillIds) {
            removeUnusedVersions(aiSkillId);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void removeUnusedVersions(long lockedAiSkillId) {
        Optional<AiSkill> fetchedAiSkill = aiSkillRepository.findById(lockedAiSkillId);

        if (fetchedAiSkill.isEmpty()) {
            return;
        }

        AiSkill aiSkill = fetchedAiSkill.get();

        Set<FileEntry> keptFileEntries = new HashSet<>();
        Set<FileEntry> removedFileEntries = new LinkedHashSet<>();

        for (AiSkillVersion aiSkillVersion : aiSkillVersionRepository.findAllByAiSkillIdOrderByVersionDesc(
            lockedAiSkillId)) {

            if (isRemovable(aiSkill, aiSkillVersion)) {
                aiSkillVersionRepository.deleteById(aiSkillVersion.getId());

                removedFileEntries.add(aiSkillVersion.getSkillFile());

                continue;
            }

            keptFileEntries.add(aiSkillVersion.getSkillFile());

            if (aiSkill.isDeleted() && !aiSkillVersion.isDeleted()) {
                aiSkillVersion.setDeleted(true);

                aiSkillVersionRepository.save(aiSkillVersion);
            }
        }

        if (aiSkill.isDeleted() && keptFileEntries.isEmpty()) {
            aiSkillRepository.deleteById(lockedAiSkillId);

            removedFileEntries.add(aiSkill.getSkillFile());
        } else {
            keptFileEntries.add(aiSkill.getSkillFile());
        }

        removedFileEntries.removeAll(keptFileEntries);

        deleteFilesAfterCommit(removedFileEntries);
    }

    private void deleteFilesAfterCommit(Set<FileEntry> fileEntries) {
        if (fileEntries.isEmpty()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                for (FileEntry fileEntry : fileEntries) {
                    try {
                        aiSkillFileStorage.deleteAiSkillFile(fileEntry);
                    } catch (RuntimeException exception) {
                        log.error("Failed to delete skill file after DB commit, fileEntry={}", fileEntry, exception);
                    }
                }
            }
        });
    }

    private static Set<Long> getUnlockedAiSkillIds(
        List<WorkflowAiSkillVersion> workflowAiSkillVersions, Set<Long> lockedAiSkillIds) {

        Set<Long> unlockedAiSkillIds = new TreeSet<>();

        for (WorkflowAiSkillVersion workflowAiSkillVersion : workflowAiSkillVersions) {
            if (!lockedAiSkillIds.contains(workflowAiSkillVersion.getAiSkillId())) {
                unlockedAiSkillIds.add(workflowAiSkillVersion.getAiSkillId());
            }
        }

        return unlockedAiSkillIds;
    }

    private boolean isRemovable(AiSkill aiSkill, AiSkillVersion aiSkillVersion) {
        if (!aiSkill.isDeleted() && !aiSkillVersion.isDeleted()) {
            return false;
        }

        return !workflowAiSkillVersionRepository.existsByAiSkillVersionId(aiSkillVersion.getId());
    }
}
