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
import com.bytechef.platform.ai.skill.facade.AiSkillFacade.AiSkillDownload;
import com.bytechef.platform.ai.skill.facade.AiSkillImportFacade.ImportRequest;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade.RestoreResult;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * User-facing facade for the AI skill HTTP entry points (GraphQL controller and the download REST controller). It wraps
 * {@link AiSkillFacade} and enforces per-user owner-isolation on every by-id operation.
 *
 * <p>
 * AI skills are per-user resources ({@code AiSkill.createdBy} is the owner's login). The shared {@link AiSkillFacade} /
 * {@code AiSkillService} are also invoked by the runtime AI agent tools (which run without a platform-user security
 * context), so the authorization cannot live on the shared service without breaking agent execution; it lives here, on
 * the surface that always carries an authenticated user. The runtime keeps calling {@link AiSkillFacade} directly.
 *
 * @author Ivica Cardic
 */
public interface AiSkillApiFacade {

    AiSkill createAdditionalFilesInSkill(long id, Map<String, String> additionalFiles);

    AiSkill createAiSkill(String name, @Nullable String description, String filename, byte[] bytes);

    AiSkill createAiSkillFromInstructions(String name, @Nullable String description, String instructions);

    void deleteAiSkill(long id);

    void deleteAiSkillVersion(long id, int version);

    AiSkill getAiSkill(long id);

    AiSkillDownload getAiSkillWithDownload(long id);

    String getAiSkillFileContent(long id, String path);

    List<String> getAiSkillFilePaths(long id);

    AiSkillUsagesDTO getAiSkillUsages(long id, @Nullable Integer version);

    String getAiSkillVersionFileContent(long id, int version, String path);

    List<AiSkillVersionFileDTO> getAiSkillVersionFiles(long id, int version);

    List<AiSkillVersion> getAiSkillVersions(long id);

    List<AiSkill> getAiSkills();

    /** Distinct tags across the caller's own skills — feeds the tag filter sidebar. */
    List<Tag> getAiSkillTags();

    /** Resolves {@link Tag} entities for tag ids already read from an authorized skill. */
    List<Tag> getTags(List<Long> tagIds);

    AiSkill removeFileInSkill(long id, String path);

    RestoreResult restoreAiSkillVersion(long id, int version);

    AiSkill updateAiSkill(long id, String name, @Nullable String description);

    AiSkill updateAiSkillTags(long id, List<Tag> tags);

    AiSkill updateAiSkillContent(long id, @Nullable String path, String content);

    AiSkill acceptAiSkillUpdate(long id, String commitSha, int version);

    AiSkillSource checkAiSkillUpdate(long id);

    void deleteAiSkillSource(long id);

    Optional<AiSkillSource> fetchAiSkillSource(long id);

    List<AiSkillSource> getAiSkillSources();

    AiSkillUpdateDTO getAiSkillUpdate(long id);

    List<AiSkill> importAiSkills(ImportRequest importRequest);

    AiSkillImportPreviewDTO previewAiSkillImport(
        String repository, @Nullable String branch, @Nullable String path, @Nullable Long connectionId);
}
