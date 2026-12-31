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

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("ai_skill_source")
public final class AiSkillSource {

    @Id
    private Long id;

    private Long aiSkillId;

    @Nullable
    private Long connectionId;

    private String repositoryOwner;

    private String repositoryName;

    private String branch;

    private String path;

    private String commitSha;

    private String treeSha;

    private int aiSkillVersion;

    @Nullable
    private String availableTreeSha;

    private Instant checkedDate;

    @Version
    private int version;

    public AiSkillSource() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAiSkillId() {
        return aiSkillId;
    }

    public void setAiSkillId(Long aiSkillId) {
        this.aiSkillId = aiSkillId;
    }

    @Nullable
    public Long getConnectionId() {
        return connectionId;
    }

    public void setConnectionId(@Nullable Long connectionId) {
        this.connectionId = connectionId;
    }

    public String getRepositoryOwner() {
        return repositoryOwner;
    }

    public void setRepositoryOwner(String repositoryOwner) {
        this.repositoryOwner = repositoryOwner;
    }

    public String getRepositoryName() {
        return repositoryName;
    }

    public void setRepositoryName(String repositoryName) {
        this.repositoryName = repositoryName;
    }

    public String getBranch() {
        return branch;
    }

    public void setBranch(String branch) {
        this.branch = branch;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getCommitSha() {
        return commitSha;
    }

    public void setCommitSha(String commitSha) {
        this.commitSha = commitSha;
    }

    public String getTreeSha() {
        return treeSha;
    }

    public void setTreeSha(String treeSha) {
        this.treeSha = treeSha;
    }

    public int getAiSkillVersion() {
        return aiSkillVersion;
    }

    public void setAiSkillVersion(int aiSkillVersion) {
        this.aiSkillVersion = aiSkillVersion;
    }

    @Nullable
    public String getAvailableTreeSha() {
        return availableTreeSha;
    }

    public void setAvailableTreeSha(@Nullable String availableTreeSha) {
        this.availableTreeSha = availableTreeSha;
    }

    public Instant getCheckedDate() {
        return checkedDate;
    }

    public void setCheckedDate(Instant checkedDate) {
        this.checkedDate = checkedDate;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isUpdateAvailable() {
        return availableTreeSha != null && !availableTreeSha.equals(treeSha);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AiSkillSource aiSkillSource)) {
            return false;
        }

        return Objects.equals(id, aiSkillSource.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AiSkillSource{" +
            "id=" + id +
            ", aiSkillId=" + aiSkillId +
            ", connectionId=" + connectionId +
            ", repositoryOwner=" + repositoryOwner +
            ", repositoryName=" + repositoryName +
            ", branch=" + branch +
            ", path=" + path +
            ", commitSha=" + commitSha +
            ", treeSha=" + treeSha +
            ", aiSkillVersion=" + aiSkillVersion +
            ", availableTreeSha=" + availableTreeSha +
            ", checkedDate=" + checkedDate +
            ", version=" + version +
            '}';
    }
}
