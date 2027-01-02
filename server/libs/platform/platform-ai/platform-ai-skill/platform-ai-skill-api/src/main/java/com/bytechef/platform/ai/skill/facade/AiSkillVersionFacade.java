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
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillUsagesDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillVersionFileDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface AiSkillVersionFacade {

    void deleteAiSkillVersion(long id, int version);

    AiSkillUsagesDTO getAiSkillUsages(long id, @Nullable Integer version);

    String getAiSkillVersionFileContent(long id, int version, String path);

    List<AiSkillVersionFileDTO> getAiSkillVersionFiles(long id, int version);

    List<AiSkillVersion> getAiSkillVersions(long id);

    RestoreResult restoreAiSkillVersion(long id, int version);

    @SuppressFBWarnings("EI")
    record RestoreResult(AiSkill aiSkill, int version, boolean nameKept) {
    }
}
