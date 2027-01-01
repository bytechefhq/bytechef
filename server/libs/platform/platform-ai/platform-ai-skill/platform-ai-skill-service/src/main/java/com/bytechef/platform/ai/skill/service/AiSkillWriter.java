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
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.util.AiSkillArchive;
import com.bytechef.platform.ai.skill.util.AiSkillContentHash;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.SQLException;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AiSkillWriter {

    public static final int MAX_SKILL_FILE_SIZE = 10 * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(AiSkillWriter.class);

    private final AiSkillFileStorage aiSkillFileStorage;
    private final AiSkillService aiSkillService;
    private final AiSkillVersionService aiSkillVersionService;

    @SuppressFBWarnings("EI")
    public AiSkillWriter(
        AiSkillFileStorage aiSkillFileStorage, AiSkillService aiSkillService,
        AiSkillVersionService aiSkillVersionService) {

        this.aiSkillFileStorage = aiSkillFileStorage;
        this.aiSkillService = aiSkillService;
        this.aiSkillVersionService = aiSkillVersionService;
    }

    public static boolean isUniqueNameViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception.getMostSpecificCause();

        if (cause instanceof SQLException sqlException) {
            return "23505".equals(sqlException.getSQLState());
        }

        String message = exception.getMessage();

        return message != null && message.contains("agent_skill_name");
    }

    public static String toSkillFilename(String filename) {
        if (filename.endsWith(".zip")) {
            return filename.substring(0, filename.length() - 4) + ".skill";
        }

        if (filename.endsWith(".skill")) {
            return filename;
        }

        return filename + ".skill";
    }

    public String getLatestContentHash(AiSkill aiSkill) {
        return aiSkillVersionService.fetchLatestVersion(aiSkill.getId())
            .map(AiSkillVersion::getContentHash)
            .orElseGet(
                () -> AiSkillContentHash.of(
                    aiSkill.getName(), aiSkill.getDescription(),
                    aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile())));
    }

    public AiSkill lockExistingAiSkill(long id) {
        AiSkill aiSkill = aiSkillVersionService.lockAiSkill(id);

        if (aiSkill.isDeleted()) {
            throw new IllegalArgumentException("AiSkill not found with id: " + id);
        }

        return aiSkill;
    }

    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS",
        justification = "The content hash detects unchanged saves and is not a secret")
    public AiSkill saveContent(
        AiSkill lockedAiSkill, byte[] zipBytes, String latestContentHash, @Nullable Integer restoredFromVersion) {

        long id = lockedAiSkill.getId();
        String name = lockedAiSkill.getName();
        String description = lockedAiSkill.getDescription();

        if (zipBytes.length > MAX_SKILL_FILE_SIZE) {
            throw new IllegalArgumentException(
                "Updated skill archive exceeds maximum allowed size of "
                    + (MAX_SKILL_FILE_SIZE / 1024 / 1024) + " MB");
        }

        String contentHash = AiSkillContentHash.of(name, description, zipBytes);

        if (contentHash.equals(latestContentHash)) {
            return aiSkillService.getAiSkill(id);
        }

        FileEntry skillFile = storeSkillFile(toSkillFilename(name), zipBytes);

        AiSkill updatedAiSkill = saveExistingAiSkill(id, name, description, skillFile);

        aiSkillVersionService.createVersion(updatedAiSkill, skillFile, contentHash, restoredFromVersion);

        return updatedAiSkill;
    }

    public FileEntry storeSkillFile(String filename, byte[] zipBytes) {
        FileEntry fileEntry = aiSkillFileStorage.storeAiSkillFile(filename, zipBytes);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        aiSkillFileStorage.deleteAiSkillFile(fileEntry);
                    } catch (RuntimeException exception) {
                        log.error(
                            "Failed to clean up skill file after rollback, fileEntry={}", fileEntry, exception);
                    }
                }
            }
        });

        return fileEntry;
    }

    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS",
        justification = "The content hash detects unchanged saves and is not a secret")
    public AiSkill saveEntries(
        AiSkill lockedAiSkill, Map<String, byte[]> entries, String latestContentHash,
        @Nullable Integer restoredFromVersion) {

        byte[] zipBytes = AiSkillArchive.writeEntries(entries);

        String contentHash = AiSkillContentHash.of(
            lockedAiSkill.getName(), lockedAiSkill.getDescription(), zipBytes);

        if (!contentHash.equals(latestContentHash)) {
            entries.forEach(AiSkillArchive::validateEntrySize);
        }

        return saveContent(lockedAiSkill, zipBytes, latestContentHash, restoredFromVersion);
    }

    private AiSkill saveExistingAiSkill(
        long id, String name, @Nullable String description, FileEntry skillFile) {

        try {
            return aiSkillService.updateAiSkill(id, name, description, skillFile);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            if (!isUniqueNameViolation(dataIntegrityViolationException)) {
                throw dataIntegrityViolationException;
            }

            throw new IllegalArgumentException(
                "A skill with the name '" + name + "' already exists", dataIntegrityViolationException);
        }
    }
}
