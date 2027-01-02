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

package com.bytechef.automation.ai.building.rule.domain;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("building_rule")
public class BuildingRule {

    public static final int MAX_RULES_PER_OWNER = 20;
    public static final int MAX_TEXT_LENGTH = 300;

    @Id
    private Long id;

    @Column("scope")
    private int scope;

    @Column("user_id")
    private @Nullable Long userId;

    @Column("project_id")
    private @Nullable Long projectId;

    @Column("workspace_id")
    private @Nullable Long workspaceId;

    @Column("text")
    private String text;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @CreatedDate
    @Column("created_date")
    private Instant createdDate;

    @LastModifiedBy
    @Column("last_modified_by")
    private String lastModifiedBy;

    @LastModifiedDate
    @Column("last_modified_date")
    private Instant lastModifiedDate;

    @Version
    private int version;

    private BuildingRule() {
    }

    private BuildingRule(
        Scope scope, @Nullable Long userId, @Nullable Long projectId, @Nullable Long workspaceId, String text) {

        this.scope = scope.ordinal();
        this.userId = userId;
        this.projectId = projectId;
        this.workspaceId = workspaceId;
        this.text = text;
    }

    public static BuildingRule ofOrganization(String text) {
        return new BuildingRule(Scope.ORGANIZATION, null, null, null, text);
    }

    public static BuildingRule ofProject(long projectId, String text) {
        return new BuildingRule(Scope.PROJECT, null, projectId, null, text);
    }

    public static BuildingRule ofUser(long userId, String text) {
        return new BuildingRule(Scope.USER, userId, null, null, text);
    }

    public static BuildingRule ofWorkspace(long workspaceId, String text) {
        return new BuildingRule(Scope.WORKSPACE, null, null, workspaceId, text);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof BuildingRule buildingRule)) {
            return false;
        }

        return id != null && Objects.equals(id, buildingRule.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public Long getId() {
        return id;
    }

    public Scope getScope() {
        return Scope.values()[scope];
    }

    public @Nullable Long getUserId() {
        return userId;
    }

    public @Nullable Long getProjectId() {
        return projectId;
    }

    public @Nullable Long getWorkspaceId() {
        return workspaceId;
    }

    public String getText() {
        return text;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public int getVersion() {
        return version;
    }

    public boolean isSameOwner(BuildingRule buildingRule) {
        return scope == buildingRule.scope && Objects.equals(userId, buildingRule.userId) &&
            Objects.equals(projectId, buildingRule.projectId) && Objects.equals(workspaceId, buildingRule.workspaceId);
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setOwner(BuildingRule buildingRule) {
        this.scope = buildingRule.scope;
        this.userId = buildingRule.userId;
        this.projectId = buildingRule.projectId;
        this.workspaceId = buildingRule.workspaceId;
    }

    public void setText(String text) {
        this.text = text;
    }

    @Override
    public String toString() {
        return "BuildingRule{" +
            "id=" + id +
            ", scope=" + getScope() +
            ", userId=" + userId +
            ", projectId=" + projectId +
            ", workspaceId=" + workspaceId +
            ", version=" + version +
            '}';
    }

    public enum Scope {
        USER, PROJECT, WORKSPACE, ORGANIZATION
    }
}
