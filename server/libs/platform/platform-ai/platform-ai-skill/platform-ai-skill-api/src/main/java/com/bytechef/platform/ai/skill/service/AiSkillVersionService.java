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
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface AiSkillVersionService {

    AiSkillVersion createVersion(
        AiSkill aiSkill, FileEntry skillFile, String contentHash, @Nullable Integer restoredFromVersion);

    Optional<AiSkillVersion> fetchLatestVersion(long aiSkillId);

    Optional<AiSkillVersion> fetchSelectableVersion(long aiSkillId, @Nullable Integer pinnedVersion);

    AiSkillVersion getAiSkillVersion(long aiSkillId, @Nullable String workflowId, @Nullable Integer pinnedVersion);

    List<AiSkillVersion> getVersions(long aiSkillId);

    List<WorkflowAiSkillVersion> getWorkflowVersions(long aiSkillId);

    AiSkill lockAiSkill(long id);

    Set<Long> lockExistingAiSkills(Collection<Long> ids);

    void markVersionDeleted(long id);

    void recordVersion(String workflowId, long aiSkillId, @Nullable Integer pinnedVersion);
}
