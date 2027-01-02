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
import com.bytechef.platform.ai.skill.dto.AiSkillImportPreviewDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface AiSkillImportFacade {

    AiSkill acceptAiSkillUpdate(long id, String commitSha, int version);

    AiSkillSource checkAiSkillUpdate(long id);

    void deleteAiSkillSource(long id);

    Optional<AiSkillSource> fetchAiSkillSource(long id);

    List<AiSkillSource> getAiSkillSources();

    AiSkillUpdateDTO getAiSkillUpdate(long id);

    List<AiSkill> importAiSkills(ImportRequest importRequest);

    AiSkillImportPreviewDTO previewAiSkillImport(
        String repository, @Nullable String branch, @Nullable String path, @Nullable Long connectionId);

    @SuppressFBWarnings("EI")
    record ImportRequest(
        String repositoryOwner, String repositoryName, String branch, String commitSha, List<String> paths,
        @Nullable Long connectionId, boolean linked) {
    }
}
