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

package com.bytechef.automation.configuration.dto;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ProjectDTO(
    Category category, boolean codeWorkflow, String codeWorkflowLanguage, String createdBy, Instant createdDate,
    String description, Integer developmentDeploymentCount, Long id, String name, String lastModifiedBy,
    Instant lastModifiedDate, Instant lastPublishedDate, Status lastStatus, int lastProjectVersion,
    List<ProjectVersion> projectVersions, List<Long> projectWorkflowIds, List<Tag> tags, String uuid, int version,
    ResourceVisibility visibility, Long workspaceId, boolean unpublishedChanges,
    boolean publishable) {

    public ProjectDTO(Category category, Project project, List<Long> projectWorkflowIds, List<Tag> tags) {
        this(category, project, projectWorkflowIds, tags, null, false, null);
    }

    public ProjectDTO(
        Category category, Project project, List<Long> projectWorkflowIds, List<Tag> tags,
        Integer developmentDeploymentCount) {

        this(category, project, projectWorkflowIds, tags, developmentDeploymentCount, false, null);
    }

    public ProjectDTO(
        Category category, Project project, List<Long> projectWorkflowIds, List<Tag> tags, boolean codeWorkflow,
        String codeWorkflowLanguage) {

        this(category, project, projectWorkflowIds, tags, null, codeWorkflow, codeWorkflowLanguage);
    }

    public ProjectDTO(
        Category category, Project project, List<Long> projectWorkflowIds, List<Tag> tags,
        Integer developmentDeploymentCount, boolean codeWorkflow, String codeWorkflowLanguage) {

        this(
            category, codeWorkflow, codeWorkflowLanguage, project.getCreatedBy(), project.getCreatedDate(),
            project.getDescription(), developmentDeploymentCount, project.getId(), project.getName(),
            project.getLastModifiedBy(), project.getLastModifiedDate(), project.getLastPublishedDate(),
            project.getLastStatus(), project.getLastProjectVersion(), project.getProjectVersions(),
            projectWorkflowIds, tags, project.getUuid(), project.getVersion(),
            project.getVisibility(), project.getWorkspaceId(), false, !projectWorkflowIds.isEmpty());
    }

    public ProjectDTO(Project project) {
        this(
            project.getCategoryId() == null ? null : new Category(project.getCategoryId()), false, null,
            project.getCreatedBy(), project.getCreatedDate(), project.getDescription(), null, project.getId(),
            project.getName(), project.getLastModifiedBy(), project.getLastModifiedDate(),
            project.getLastPublishedDate(), project.getLastStatus(), project.getLastProjectVersion(),
            project.getProjectVersions(), List.of(), List.of(), project.getUuid(), project.getVersion(),
            project.getVisibility(), project.getWorkspaceId(), false, false);
    }

    public static Builder builder() {
        return new Builder();
    }

    public ProjectDTO withCodeWorkflow(boolean codeWorkflow) {
        return new ProjectDTO(
            category, codeWorkflow, codeWorkflowLanguage, createdBy, createdDate, description,
            developmentDeploymentCount, id, name, lastModifiedBy, lastModifiedDate, lastPublishedDate, lastStatus,
            lastProjectVersion, projectVersions, projectWorkflowIds, tags, uuid, version, visibility,
            workspaceId, unpublishedChanges, publishable);
    }

    public ProjectDTO withPublishable(boolean publishable) {
        return new ProjectDTO(
            category, codeWorkflow, codeWorkflowLanguage, createdBy, createdDate, description,
            developmentDeploymentCount, id, name, lastModifiedBy, lastModifiedDate, lastPublishedDate, lastStatus,
            lastProjectVersion, projectVersions, projectWorkflowIds, tags, uuid, version, visibility,
            workspaceId, unpublishedChanges, publishable);
    }

    public ProjectDTO withUnpublishedChanges(boolean unpublishedChanges) {
        return new ProjectDTO(
            category, codeWorkflow, codeWorkflowLanguage, createdBy, createdDate, description,
            developmentDeploymentCount, id, name, lastModifiedBy, lastModifiedDate, lastPublishedDate, lastStatus,
            lastProjectVersion, projectVersions, projectWorkflowIds, tags, uuid, version, visibility,
            workspaceId, unpublishedChanges, publishable);
    }

    public Project toProject() {
        Project project = new Project();

        project.setCategory(category);
        project.setDescription(description);
        project.setId(id);
        project.setName(name);
        project.setProjectVersions(projectVersions == null ? List.of() : projectVersions);
        project.setVersion(version);
        project.setVisibility(visibility == null ? ResourceVisibility.WORKSPACE : visibility);
        project.setTags(tags);
        project.setWorkspaceId(workspaceId);

        return project;
    }

    @SuppressFBWarnings("EI")
    public static final class Builder {
        private Category category;
        private boolean codeWorkflow;
        private String codeWorkflowLanguage;
        private String createdBy;
        private Instant createdDate;
        private String description;
        private Long id;
        private String name;
        private String lastModifiedBy;
        private Instant lastModifiedDate;
        private Instant lastPublishedDate;
        private Status lastStatus = Status.DRAFT;
        private int lastProjectVersion;
        private List<Tag> tags;
        private String uuid;
        private int version;
        private ResourceVisibility visibility = ResourceVisibility.WORKSPACE;
        private List<ProjectVersion> projectVersions;
        private List<Long> projectWorkflowIds;
        private Long workspaceId;

        private Builder() {
        }

        public Builder category(Category category) {
            this.category = category;

            return this;
        }

        public Builder codeWorkflow(boolean codeWorkflow) {
            this.codeWorkflow = codeWorkflow;

            return this;
        }

        public Builder codeWorkflowLanguage(String codeWorkflowLanguage) {
            this.codeWorkflowLanguage = codeWorkflowLanguage;

            return this;
        }

        public Builder createdBy(String createdBy) {
            this.createdBy = createdBy;

            return this;
        }

        public Builder createdDate(Instant createdDate) {
            this.createdDate = createdDate;

            return this;
        }

        public Builder description(String description) {
            this.description = description;

            return this;
        }

        public Builder id(Long id) {
            this.id = id;

            return this;
        }

        public Builder name(String name) {
            this.name = name;

            return this;
        }

        public Builder lastModifiedBy(String lastModifiedBy) {
            this.lastModifiedBy = lastModifiedBy;

            return this;
        }

        public Builder lastModifiedDate(Instant lastModifiedDate) {
            this.lastModifiedDate = lastModifiedDate;

            return this;
        }

        public Builder lastProjectVersion(int lastProjectVersion) {
            this.lastProjectVersion = lastProjectVersion;

            return this;
        }

        public Builder lastPublishedDate(Instant lastPublishedDate) {
            this.lastPublishedDate = lastPublishedDate;

            return this;
        }

        public Builder lastStatus(Status lastStatus) {
            this.lastStatus = lastStatus;

            return this;
        }

        public Builder projectVersions(List<ProjectVersion> projectVersions) {
            this.projectVersions = projectVersions;

            return this;
        }

        public Builder projectWorkflowIds(List<Long> projectWorkflowIds) {
            this.projectWorkflowIds = projectWorkflowIds;

            return this;
        }

        public Builder tags(List<Tag> tags) {
            this.tags = tags;

            return this;
        }

        public Builder uuid(String uuid) {
            this.uuid = uuid;

            return this;
        }

        public Builder version(int version) {
            this.version = version;

            return this;
        }

        public Builder visibility(ResourceVisibility visibility) {
            this.visibility = visibility;

            return this;
        }

        public Builder workspaceId(long workspaceId) {
            this.workspaceId = workspaceId;

            return this;
        }

        public ProjectDTO build() {
            return new ProjectDTO(
                category, codeWorkflow, codeWorkflowLanguage, createdBy, createdDate, description, null, id, name,
                lastModifiedBy, lastModifiedDate, lastPublishedDate, lastStatus, lastProjectVersion, projectVersions,
                projectWorkflowIds, tags, uuid, version, visibility, workspaceId,
                false, projectWorkflowIds != null && !projectWorkflowIds.isEmpty());
        }
    }
}
