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

package com.bytechef.automation.configuration.service;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ProjectService {

    long countProjects();

    Project create(Project project);

    void delete(long id);

    /**
     * The fail-soft counterpart of {@link #getProject(long)}, for callers to whom an absent project is an ordinary
     * answer rather than an error — the ownership resolvers above all, which must fail closed and would otherwise have
     * to catch a throw that crosses this service's {@code @Transactional} proxy and marks their own participating
     * transaction rollback-only.
     */
    Optional<Project> fetchProject(long id);

    Optional<Project> fetchProject(String name, long workspaceId);

    /**
     * The fail-soft counterpart of {@link #getWorkflowProject(String)}. "This workflow belongs to no project" is an
     * ordinary answer for a platform or embedded workflow; see {@link #fetchProject(long)} for why the resolvers cannot
     * simply catch the throwing variant.
     */
    Optional<Project> fetchWorkflowProject(String workflowId);

    Project getProjectDeploymentProject(long projectDeploymentId);

    Project getProject(long id);

    Project getProject(UUID uuid);

    List<Project> getProjects();

    List<ProjectVersion> getProjectVersions(Long id);

    ProjectVersion getPublishedProjectVersion(long id, int projectVersion);

    List<Project> getProjects(List<Long> ids);

    List<Project> getProjects(
        @Nullable Boolean apiCollections, @Nullable Long categoryId, Boolean projectDeployments,
        @Nullable Long tagId, @Nullable Status status, @Nullable Long workspaceId);

    Project getWorkflowProject(String workflowId);

    List<Long> getWorkspaceProjectIds(long workspaceId);

    List<Long> getWorkspaceProjectIds(long workspaceId, Set<ProjectOwner> excludedProjectOwners);

    int publishProject(long id, @Nullable String description, boolean syncWithGit);

    int publishProject(
        long id, @Nullable String description, boolean syncWithGit, ProjectPublishOptions options);

    void removeProjectVersion(long id, int projectVersion);

    /**
     * Sets the project's created and last modified dates to the ones the draft had when the given published version was
     * the draft: created at the publish of the previous version (or at its own publish for version 1), last modified at
     * its own publish.
     */
    void restoreProjectVersionDates(long id, int projectVersion);

    Project update(long id, List<Long> tagIds);

    Project update(Project project);

    /**
     * Sets the project's last modified fields to the given values, as a directory's modification time follows a change
     * to its list of files.
     */
    void updateLastModified(long id, String lastModifiedBy, Instant lastModifiedDate);

    /**
     * Sets the project's last modified fields to the current user and time.
     */
    void updateLastModified(long id);

    Project updateVisibility(long id, ResourceVisibility visibility);
}
