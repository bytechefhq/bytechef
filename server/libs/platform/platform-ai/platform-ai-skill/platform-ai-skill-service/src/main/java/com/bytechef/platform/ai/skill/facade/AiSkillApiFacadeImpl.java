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

import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillImportPreviewDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUsagesDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillVersionFileDTO;
import com.bytechef.platform.ai.skill.facade.AiSkillImportFacade.ImportRequest;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade.RestoreResult;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Enforces per-user owner-isolation on the AI skill HTTP entry points. Every by-id operation is authorized against the
 * skill's {@code createdBy} login (tenant/system admins bypass) before delegating to the shared {@link AiSkillFacade};
 * {@link #getAiSkills()} is filtered to the caller's own skills. The runtime AI agent tools keep calling
 * {@link AiSkillFacade} directly and are unaffected.
 *
 * @author Ivica Cardic
 */
@Service
class AiSkillApiFacadeImpl implements AiSkillApiFacade {

    private final AiSkillFacade aiSkillFacade;
    private final AiSkillImportFacade aiSkillImportFacade;
    private final AiSkillVersionFacade aiSkillVersionFacade;

    AiSkillApiFacadeImpl(
        AiSkillFacade aiSkillFacade, AiSkillImportFacade aiSkillImportFacade,
        AiSkillVersionFacade aiSkillVersionFacade) {

        this.aiSkillFacade = aiSkillFacade;
        this.aiSkillImportFacade = aiSkillImportFacade;
        this.aiSkillVersionFacade = aiSkillVersionFacade;
    }

    @Override
    public AiSkill createAiSkill(String name, @Nullable String description, String filename, byte[] bytes) {
        return aiSkillFacade.createAiSkill(name, description, filename, bytes);
    }

    @Override
    public AiSkill createAiSkillFromInstructions(String name, @Nullable String description, String instructions) {
        return aiSkillFacade.createAiSkillFromInstructions(name, description, instructions);
    }

    @Override
    public AiSkill createAdditionalFilesInSkill(long id, Map<String, String> additionalFiles) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.createAdditionalFilesInSkill(id, additionalFiles);
    }

    @Override
    public void deleteAiSkill(long id) {
        checkOwnerOrAdmin(id);

        aiSkillFacade.deleteAiSkill(id);
    }

    @Override
    public void deleteAiSkillVersion(long id, int version) {
        checkOwnerOrAdmin(id);

        aiSkillVersionFacade.deleteAiSkillVersion(id, version);
    }

    @Override
    public AiSkill getAiSkill(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.getAiSkill(id);
    }

    @Override
    public AiSkillFacade.AiSkillDownload getAiSkillWithDownload(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.getAiSkillWithDownload(id);
    }

    @Override
    public String getAiSkillFileContent(long id, String path) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.getAiSkillFileContent(id, path);
    }

    @Override
    public List<String> getAiSkillFilePaths(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.getAiSkillFilePaths(id);
    }

    @Override
    public AiSkillUsagesDTO getAiSkillUsages(long id, @Nullable Integer version) {
        checkOwnerOrAdmin(id);

        return aiSkillVersionFacade.getAiSkillUsages(id, version);
    }

    @Override
    public String getAiSkillVersionFileContent(long id, int version, String path) {
        checkOwnerOrAdmin(id);

        return aiSkillVersionFacade.getAiSkillVersionFileContent(id, version, path);
    }

    @Override
    public List<AiSkillVersionFileDTO> getAiSkillVersionFiles(long id, int version) {
        checkOwnerOrAdmin(id);

        return aiSkillVersionFacade.getAiSkillVersionFiles(id, version);
    }

    @Override
    public List<AiSkillVersion> getAiSkillVersions(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillVersionFacade.getAiSkillVersions(id);
    }

    @Override
    public List<AiSkill> getAiSkills() {
        if (isAdmin()) {
            return aiSkillFacade.getAiSkills();
        }

        String currentUserLogin = SecurityUtils.fetchCurrentUserLogin()
            .orElse(null);

        if (currentUserLogin == null) {
            return List.of();
        }

        return aiSkillFacade.getAiSkills()
            .stream()
            .filter(aiSkill -> currentUserLogin.equals(aiSkill.getCreatedBy()))
            .toList();
    }

    @Override
    public List<Tag> getAiSkillTags() {
        return aiSkillFacade.getTags(
            getAiSkills()
                .stream()
                .flatMap(aiSkill -> aiSkill.getTagIds()
                    .stream())
                .distinct()
                .toList());
    }

    @Override
    public List<Tag> getTags(List<Long> tagIds) {
        return aiSkillFacade.getTags(tagIds);
    }

    @Override
    public AiSkill removeFileInSkill(long id, String path) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.removeFileInSkill(id, path);
    }

    @Override
    public RestoreResult restoreAiSkillVersion(long id, int version) {
        checkOwnerOrAdmin(id);

        try {
            return aiSkillVersionFacade.restoreAiSkillVersion(id, version);
        } catch (IllegalArgumentException illegalArgumentException) {
            if (!(illegalArgumentException.getCause() instanceof DataIntegrityViolationException)) {
                throw illegalArgumentException;
            }

            return aiSkillVersionFacade.restoreAiSkillVersion(id, version);
        }
    }

    @Override
    public AiSkill updateAiSkill(long id, String name, @Nullable String description) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.updateAiSkill(id, name, description);
    }

    @Override
    public AiSkill updateAiSkillTags(long id, List<Tag> tags) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.updateAiSkillTags(id, tags);
    }

    @Override
    public AiSkill updateAiSkillContent(long id, @Nullable String path, String content) {
        checkOwnerOrAdmin(id);

        return aiSkillFacade.updateAiSkillContent(id, path, content);
    }

    @Override
    public AiSkill acceptAiSkillUpdate(long id, String commitSha, int version) {
        checkOwnerOrAdmin(id);

        return aiSkillImportFacade.acceptAiSkillUpdate(id, commitSha, version);
    }

    @Override
    public AiSkillSource checkAiSkillUpdate(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillImportFacade.checkAiSkillUpdate(id);
    }

    @Override
    public void deleteAiSkillSource(long id) {
        checkOwnerOrAdmin(id);

        aiSkillImportFacade.deleteAiSkillSource(id);
    }

    @Override
    public Optional<AiSkillSource> fetchAiSkillSource(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillImportFacade.fetchAiSkillSource(id);
    }

    @Override
    public List<AiSkillSource> getAiSkillSources() {
        Set<Long> aiSkillIds = getAiSkills()
            .stream()
            .map(AiSkill::getId)
            .collect(Collectors.toSet());

        return aiSkillImportFacade.getAiSkillSources()
            .stream()
            .filter(aiSkillSource -> aiSkillIds.contains(aiSkillSource.getAiSkillId()))
            .toList();
    }

    @Override
    public AiSkillUpdateDTO getAiSkillUpdate(long id) {
        checkOwnerOrAdmin(id);

        return aiSkillImportFacade.getAiSkillUpdate(id);
    }

    @Override
    public List<AiSkill> importAiSkills(ImportRequest importRequest) {
        return aiSkillImportFacade.importAiSkills(importRequest);
    }

    @Override
    public AiSkillImportPreviewDTO previewAiSkillImport(
        String repository, @Nullable String branch, @Nullable String path, @Nullable Long connectionId) {

        return aiSkillImportFacade.previewAiSkillImport(repository, branch, path, connectionId);
    }

    /**
     * Authorizes the current user against the skill's owner. Tenant/system admins bypass; otherwise the caller's login
     * must equal the skill's {@code createdBy}. Fails closed (throws {@code AccessDeniedException}) when there is no
     * authenticated user or the skill has no recorded owner.
     */
    private void checkOwnerOrAdmin(long id) {
        if (isAdmin()) {
            return;
        }

        AiSkill aiSkill = aiSkillFacade.getAiSkill(id);

        SecurityUtils.checkCurrentUserLogin(aiSkill.getCreatedBy());
    }

    private boolean isAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN);
    }
}
