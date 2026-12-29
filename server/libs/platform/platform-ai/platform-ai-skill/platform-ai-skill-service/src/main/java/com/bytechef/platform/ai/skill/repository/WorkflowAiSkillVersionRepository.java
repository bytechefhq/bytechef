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

package com.bytechef.platform.ai.skill.repository;

import com.bytechef.platform.ai.skill.domain.WorkflowAiSkillVersion;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface WorkflowAiSkillVersionRepository extends ListCrudRepository<WorkflowAiSkillVersion, Long> {

    void deleteAllByWorkflowId(String workflowId);

    boolean existsByAiSkillVersionId(long aiSkillVersionId);

    List<WorkflowAiSkillVersion> findAllByAiSkillId(long aiSkillId);

    List<WorkflowAiSkillVersion> findAllByWorkflowId(String workflowId);

    List<WorkflowAiSkillVersion> findAllByWorkflowIdIn(Collection<String> workflowIds);

    Optional<WorkflowAiSkillVersion> findByWorkflowIdAndAiSkillIdAndPinnedVersion(
        String workflowId, long aiSkillId, int pinnedVersion);
}
