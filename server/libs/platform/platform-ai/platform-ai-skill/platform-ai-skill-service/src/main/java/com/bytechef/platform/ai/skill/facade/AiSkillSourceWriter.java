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
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.facade.AiSkillImportFacade.ImportRequest;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.ai.skill.service.AiSkillSourceService;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.service.AiSkillWriter;
import com.bytechef.platform.ai.skill.util.AiSkillArchive;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Component
@Transactional
public class AiSkillSourceWriter {

    private final AiSkillFacade aiSkillFacade;
    private final AiSkillService aiSkillService;
    private final AiSkillSourceService aiSkillSourceService;
    private final AiSkillVersionService aiSkillVersionService;
    private final AiSkillWriter aiSkillWriter;

    @SuppressFBWarnings("EI")
    public AiSkillSourceWriter(
        AiSkillFacade aiSkillFacade, AiSkillService aiSkillService, AiSkillSourceService aiSkillSourceService,
        AiSkillVersionService aiSkillVersionService, AiSkillWriter aiSkillWriter) {

        this.aiSkillFacade = aiSkillFacade;
        this.aiSkillService = aiSkillService;
        this.aiSkillSourceService = aiSkillSourceService;
        this.aiSkillVersionService = aiSkillVersionService;
        this.aiSkillWriter = aiSkillWriter;
    }

    public List<AiSkill> importSkills(ImportRequest importRequest, List<SkillContent> skillContents) {
        List<AiSkill> aiSkills = new ArrayList<>();

        for (SkillContent skillContent : skillContents) {
            byte[] zipBytes = AiSkillArchive.writeEntries(skillContent.files());

            AiSkill aiSkill = aiSkillFacade.createAiSkill(
                skillContent.name(), skillContent.description(), skillContent.name() + ".skill", zipBytes);

            aiSkills.add(aiSkill);

            if (importRequest.linked()) {
                AiSkillSource aiSkillSource = new AiSkillSource();

                aiSkillSource.setAiSkillId(aiSkill.getId());
                aiSkillSource.setAiSkillVersion(getLatestVersion(aiSkill.getId()));
                aiSkillSource.setBranch(importRequest.branch());
                aiSkillSource.setCheckedDate(Instant.now());
                aiSkillSource.setCommitSha(importRequest.commitSha());
                aiSkillSource.setConnectionId(importRequest.connectionId());
                aiSkillSource.setPath(skillContent.path());
                aiSkillSource.setRepositoryName(importRequest.repositoryName());
                aiSkillSource.setRepositoryOwner(importRequest.repositoryOwner());
                aiSkillSource.setTreeSha(skillContent.treeSha());

                aiSkillSourceService.saveAiSkillSource(aiSkillSource);
            }
        }

        return aiSkills;
    }

    public AiSkillSource markChecked(long aiSkillId, String availableTreeSha) {
        AiSkillSource aiSkillSource = getSource(aiSkillId);

        aiSkillSource.setAvailableTreeSha(availableTreeSha);
        aiSkillSource.setCheckedDate(Instant.now());

        return aiSkillSourceService.saveAiSkillSource(aiSkillSource);
    }

    public SkillContent prepareContent(AiSkill aiSkill, SkillContent skillContent) {
        Map<String, byte[]> files = new LinkedHashMap<>(skillContent.files());
        String name = skillContent.name();

        if (!name.equals(aiSkill.getName()) && aiSkillService.existsByName(name)) {
            name = aiSkill.getName();
        }

        AiSkillArchive.syncSkillMdFrontmatter(files, name, skillContent.description());

        return new SkillContent(
            skillContent.path(), skillContent.treeSha(), name, skillContent.description(), files);
    }

    public AiSkill updateSkill(long aiSkillId, String commitSha, int version, SkillContent repositoryContent) {
        AiSkill aiSkill = aiSkillWriter.lockExistingAiSkill(aiSkillId);
        AiSkillSource aiSkillSource = getSource(aiSkillId);

        if (getLatestVersion(aiSkillId) != version) {
            throw new ConfigurationException(
                "The skill was changed in the meantime. Review the update again.", AiSkillErrorType.IMPORT_SKILL);
        }

        String latestContentHash = aiSkillWriter.getLatestContentHash(aiSkill);
        SkillContent skillContent = prepareContent(aiSkill, repositoryContent);

        aiSkill.setDescription(StringUtils.trimToNull(skillContent.description()));
        aiSkill.setName(skillContent.name());

        AiSkill updatedAiSkill = aiSkillWriter.saveContent(
            aiSkill, AiSkillArchive.writeEntries(skillContent.files()), latestContentHash, null);

        aiSkillSource.setAiSkillVersion(getLatestVersion(aiSkillId));
        aiSkillSource.setCheckedDate(Instant.now());
        aiSkillSource.setCommitSha(commitSha);
        aiSkillSource.setTreeSha(skillContent.treeSha());

        aiSkillSourceService.saveAiSkillSource(aiSkillSource);

        return updatedAiSkill;
    }

    private int getLatestVersion(long aiSkillId) {
        return aiSkillVersionService.fetchLatestVersion(aiSkillId)
            .map(AiSkillVersion::getVersion)
            .orElseThrow();
    }

    private AiSkillSource getSource(long aiSkillId) {
        return aiSkillSourceService.fetchAiSkillSource(aiSkillId)
            .orElseThrow(
                () -> new ConfigurationException(
                    "The skill is not linked to a repository", AiSkillErrorType.IMPORT_SKILL));
    }

    @SuppressFBWarnings("EI")
    public record SkillContent(
        String path, String treeSha, String name, @Nullable String description, Map<String, byte[]> files) {
    }
}
