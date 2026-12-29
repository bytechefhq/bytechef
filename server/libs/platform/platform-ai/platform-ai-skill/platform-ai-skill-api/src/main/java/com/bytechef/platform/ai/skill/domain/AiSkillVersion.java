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

import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("ai_skill_version")
public final class AiSkillVersion {

    @Id
    private Long id;

    private Long aiSkillId;

    private int version;

    private String name;

    @Nullable
    private String description;

    @Column("skill_file")
    private FileEntry skillFile;

    @Nullable
    private String contentHash;

    @Nullable
    private Integer restoredFromVersion;

    private boolean deleted;

    @CreatedBy
    private String createdBy;

    @CreatedDate
    private Instant createdDate;

    public AiSkillVersion() {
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

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    public void setDescription(@Nullable String description) {
        this.description = description;
    }

    public FileEntry getSkillFile() {
        return skillFile;
    }

    public void setSkillFile(FileEntry skillFile) {
        this.skillFile = skillFile;
    }

    @Nullable
    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(@Nullable String contentHash) {
        this.contentHash = contentHash;
    }

    @Nullable
    public Integer getRestoredFromVersion() {
        return restoredFromVersion;
    }

    public void setRestoredFromVersion(@Nullable Integer restoredFromVersion) {
        this.restoredFromVersion = restoredFromVersion;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AiSkillVersion aiSkillVersion)) {
            return false;
        }

        return Objects.equals(id, aiSkillVersion.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AiSkillVersion{" +
            "id=" + id +
            ", aiSkillId=" + aiSkillId +
            ", version=" + version +
            ", name='" + name + '\'' +
            ", description='" + description + '\'' +
            ", skillFile=" + skillFile +
            ", contentHash='" + contentHash + '\'' +
            ", restoredFromVersion=" + restoredFromVersion +
            ", deleted=" + deleted +
            ", createdBy='" + createdBy + '\'' +
            ", createdDate=" + createdDate +
            '}';
    }
}
