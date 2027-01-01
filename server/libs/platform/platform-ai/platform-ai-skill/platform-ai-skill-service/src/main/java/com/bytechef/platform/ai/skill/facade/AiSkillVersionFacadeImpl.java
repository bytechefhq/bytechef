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

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillUsagesDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillVersionFileDTO;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.ai.skill.service.AiSkillVersionCleaner;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.service.AiSkillWriter;
import com.bytechef.platform.ai.skill.usage.AiSkillUsageFinder;
import com.bytechef.platform.ai.skill.util.AiSkillArchive;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
class AiSkillVersionFacadeImpl implements AiSkillVersionFacade {

    private final AiSkillFileStorage aiSkillFileStorage;
    private final AiSkillService aiSkillService;
    private final ObjectProvider<AiSkillUsageFinder> aiSkillUsageFinderProvider;
    private final AiSkillVersionCleaner aiSkillVersionCleaner;
    private final AiSkillVersionService aiSkillVersionService;
    private final AiSkillWriter aiSkillWriter;

    AiSkillVersionFacadeImpl(
        AiSkillFileStorage aiSkillFileStorage, AiSkillService aiSkillService,
        ObjectProvider<AiSkillUsageFinder> aiSkillUsageFinderProvider, AiSkillVersionCleaner aiSkillVersionCleaner,
        AiSkillVersionService aiSkillVersionService, AiSkillWriter aiSkillWriter) {

        this.aiSkillFileStorage = aiSkillFileStorage;
        this.aiSkillService = aiSkillService;
        this.aiSkillUsageFinderProvider = aiSkillUsageFinderProvider;
        this.aiSkillVersionCleaner = aiSkillVersionCleaner;
        this.aiSkillVersionService = aiSkillVersionService;
        this.aiSkillWriter = aiSkillWriter;
    }

    @Override
    public void deleteAiSkillVersion(long id, int version) {
        aiSkillWriter.lockExistingAiSkill(id);

        AiSkillVersion aiSkillVersion = getExistingVersion(id, version);

        if (isLatest(aiSkillVersion)) {
            throw new ConfigurationException(
                "Version %s is the latest version and cannot be deleted. Restore another version first."
                    .formatted(version),
                AiSkillErrorType.LATEST_VERSION_DELETE);
        }

        aiSkillVersionService.markVersionDeleted(aiSkillVersion.getId());
        aiSkillVersionCleaner.removeUnusedVersions(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiSkillUsagesDTO getAiSkillUsages(long id, @Nullable Integer version) {
        aiSkillService.getAiSkill(id);

        AiSkillUsageFinder aiSkillUsageFinder = aiSkillUsageFinderProvider.getObject();

        return aiSkillUsageFinder.findUsages(id, version);
    }

    @Override
    @Transactional(readOnly = true)
    public String getAiSkillVersionFileContent(long id, int version, String path) {
        AiSkillArchive.validatePath(path);

        return AiSkillArchive.getFileContent(readZipBytes(id, version), path);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkillVersionFileDTO> getAiSkillVersionFiles(long id, int version) {
        return AiSkillArchive.getFiles(readZipBytes(id, version));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkillVersion> getAiSkillVersions(long id) {
        aiSkillService.getAiSkill(id);

        return aiSkillVersionService.getVersions(id)
            .stream()
            .filter(aiSkillVersion -> !aiSkillVersion.isDeleted())
            .toList();
    }

    @Override
    public RestoreResult restoreAiSkillVersion(long id, int version) {
        AiSkill aiSkill = aiSkillWriter.lockExistingAiSkill(id);

        AiSkillVersion aiSkillVersion = getExistingVersion(id, version);

        String currentName = aiSkill.getName();
        String versionName = aiSkillVersion.getName();

        boolean nameKept = !versionName.equals(currentName) && aiSkillService.existsByName(versionName);
        String restoredName = nameKept ? currentName : versionName;

        byte[] zipBytes = aiSkillFileStorage.readAiSkillFileBytes(aiSkillVersion.getSkillFile());

        String latestContentHash = aiSkillWriter.getLatestContentHash(aiSkill);

        aiSkill.setName(restoredName);
        aiSkill.setDescription(aiSkillVersion.getDescription());

        AiSkill restoredAiSkill;

        if (nameKept) {
            Map<String, byte[]> entries = AiSkillArchive.readEntries(zipBytes);

            AiSkillArchive.syncSkillMdFrontmatter(entries, restoredName, aiSkillVersion.getDescription());

            restoredAiSkill = aiSkillWriter.saveEntries(aiSkill, entries, latestContentHash, version);
        } else {
            restoredAiSkill = aiSkillWriter.saveContent(aiSkill, zipBytes, latestContentHash, version);
        }

        int latestVersion = aiSkillVersionService.fetchLatestVersion(id)
            .map(AiSkillVersion::getVersion)
            .orElseThrow();

        return new RestoreResult(restoredAiSkill, latestVersion, nameKept);
    }

    private AiSkillVersion getExistingVersion(long id, int version) {
        return aiSkillVersionService.fetchSelectableVersion(id, version)
            .orElseThrow(
                () -> new ConfigurationException(
                    "Version %s of the skill no longer exists".formatted(version),
                    AiSkillErrorType.SKILL_VERSION_NOT_FOUND));
    }

    private boolean isLatest(AiSkillVersion aiSkillVersion) {
        return aiSkillVersionService.fetchLatestVersion(aiSkillVersion.getAiSkillId())
            .filter(aiSkillVersion::equals)
            .isPresent();
    }

    private byte[] readZipBytes(long id, int version) {
        aiSkillService.getAiSkill(id);

        AiSkillVersion aiSkillVersion = getExistingVersion(id, version);

        return aiSkillFileStorage.readAiSkillFileBytes(aiSkillVersion.getSkillFile());
    }
}
