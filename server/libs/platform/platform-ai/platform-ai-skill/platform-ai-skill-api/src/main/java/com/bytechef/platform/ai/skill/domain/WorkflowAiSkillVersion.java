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

package com.bytechef.platform.ai.skill.domain;

import java.util.Objects;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("workflow_ai_skill_version")
public final class WorkflowAiSkillVersion {

    @Id
    private Long id;

    private String workflowId;

    private Long aiSkillId;

    private int pinnedVersion;

    private Long aiSkillVersionId;

    public WorkflowAiSkillVersion() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getWorkflowId() {
        return workflowId;
    }

    public void setWorkflowId(String workflowId) {
        this.workflowId = workflowId;
    }

    public Long getAiSkillId() {
        return aiSkillId;
    }

    public void setAiSkillId(Long aiSkillId) {
        this.aiSkillId = aiSkillId;
    }

    public int getPinnedVersion() {
        return pinnedVersion;
    }

    public void setPinnedVersion(int pinnedVersion) {
        this.pinnedVersion = pinnedVersion;
    }

    public Long getAiSkillVersionId() {
        return aiSkillVersionId;
    }

    public void setAiSkillVersionId(Long aiSkillVersionId) {
        this.aiSkillVersionId = aiSkillVersionId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof WorkflowAiSkillVersion workflowAiSkillVersion)) {
            return false;
        }

        return Objects.equals(id, workflowAiSkillVersion.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "WorkflowAiSkillVersion{" +
            "id=" + id +
            ", workflowId='" + workflowId + '\'' +
            ", aiSkillId=" + aiSkillId +
            ", pinnedVersion=" + pinnedVersion +
            ", aiSkillVersionId=" + aiSkillVersionId +
            '}';
    }
}
