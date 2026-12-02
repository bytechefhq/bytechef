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

package com.bytechef.automation.configuration.tool;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.WorkspaceNotAccessibleException;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.facade.ProjectCategoryFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectTagFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.model.ProjectDeploymentStatusInfo;
import com.bytechef.automation.configuration.tool.model.ProjectDetailInfo;
import com.bytechef.automation.configuration.tool.model.ProjectInfo;
import com.bytechef.automation.configuration.tool.model.ProjectPublishInfo;
import com.bytechef.automation.configuration.tool.model.ProjectStatusInfo;
import com.bytechef.automation.configuration.tool.model.ProjectVersionInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.ToolUtils;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ProjectTools {

    private static final Logger log = LoggerFactory.getLogger(ProjectTools.class);

    private final ProjectCategoryFacade projectCategoryFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;
    private final ProjectTagFacade projectTagFacade;
    private final ScopedProjectGuard scopedProjectGuard;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public ProjectTools(
        ProjectCategoryFacade projectCategoryFacade, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectFacade projectFacade, ProjectTagFacade projectTagFacade, ScopedProjectGuard scopedProjectGuard,
        WorkspaceFacade workspaceFacade) {

        this.projectCategoryFacade = projectCategoryFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
        this.projectTagFacade = projectTagFacade;
        this.scopedProjectGuard = scopedProjectGuard;
        this.workspaceFacade = workspaceFacade;
    }

    @Tool(
        description = "List the projects of a workspace. Returns a list of projects with their basic information including id, name, description, and status. Pass a query to return only the projects whose name or description contains it. In an embedded chat confined to one project, returns only that project and ignores workspaceId.")
    public List<ProjectInfo> listProjects(
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        @ToolParam(
            required = false,
            description = "Optional text to match against project names and descriptions, case-insensitively. Omit it to list every project.") @Nullable String query,
        ToolContext toolContext) {

        Long scopedProjectId = scopedProjectGuard.fetchScopedProjectId(toolContext);
        Long resolvedWorkspaceId = scopedProjectId == null
            ? requireWorkspaceId(workspaceId, toolContext, ProjectErrorType.LIST_PROJECTS) : null;

        try {
            List<ProjectInfo> projectInfos = getMatchingProjects(scopedProjectId, resolvedWorkspaceId, query);

            if (log.isDebugEnabled()) {
                log.debug("listProjects({}): Found {} projects", query, projectInfos.size());
            }

            return projectInfos;
        } catch (Exception e) {
            log.error("listProjects({}): Failed to list projects", query, e);

            throw ToolUtils.toToolExecutionException("list projects", e, ProjectErrorType.LIST_PROJECTS);
        }
    }

    @Tool(
        description = "Get comprehensive information about a specific project. Returns detailed project information including id, name, description, status, whether it is published, the last version number, the last published date, versions, its deployments with their environments and enabled state, and metadata.")
    public ProjectDetailInfo getProject(
        @ToolParam(description = "The ID of the project to retrieve") long projectId, ToolContext toolContext) {

        scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext,
            ProjectErrorType.GET_PROJECT);

        try {
            ProjectDTO projectDTO = projectFacade.getProject(projectId);

            List<ProjectVersionInfo> projectVersionInfos = projectDTO.projectVersions()
                .stream()
                .map(projectVersion -> {
                    ProjectVersion.Status status = projectVersion.getStatus();

                    return new ProjectVersionInfo(
                        projectVersion.getVersion(), status.name(), projectVersion.getDescription(),
                        projectVersion.getPublishedDate());
                })
                .toList();

            if (log.isDebugEnabled()) {
                log.debug(
                    "getProject({}): Retrieved project {} with {} versions", projectId, projectId,
                    projectVersionInfos.size());
            }

            Category category = projectDTO.category();

            return new ProjectDetailInfo(
                projectDTO.id(), projectDTO.name(), projectDTO.description(), getLastStatusName(projectDTO),
                projectDTO.lastPublishedDate() != null, projectDTO.lastProjectVersion(),
                category == null ? null : category.getId(), projectDTO.workspaceId(), getTagIds(projectDTO.tags()),
                projectVersionInfos, getProjectDeploymentStatusInfos(projectDTO), projectDTO.createdDate(),
                projectDTO.lastModifiedDate(), projectDTO.lastPublishedDate());
        } catch (Exception e) {
            log.error("getProject({}): Failed to get project {}", projectId, projectId, e);

            throw ToolUtils.toToolExecutionException("get project", e, ProjectErrorType.GET_PROJECT);
        }
    }

    @Tool(
        description = "Full-text search across the projects of a workspace. Returns a list of projects matching the search query in name or description. In an embedded chat confined to one project, returns only that project and ignores workspaceId.")
    public List<ProjectInfo> searchProjects(
        @ToolParam(description = "The search query to match against project names and descriptions") String query,
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        ToolContext toolContext) {

        Long scopedProjectId = scopedProjectGuard.fetchScopedProjectId(toolContext);
        Long resolvedWorkspaceId = scopedProjectId == null
            ? requireWorkspaceId(workspaceId, toolContext, ProjectErrorType.SEARCH_PROJECTS) : null;

        try {
            List<ProjectInfo> matchingProjects = getMatchingProjects(scopedProjectId, resolvedWorkspaceId, query);

            if (log.isDebugEnabled()) {
                log.debug(
                    "searchProjects({}): Found {} projects matching query '{}'", query, matchingProjects.size(), query);
            }

            return matchingProjects;
        } catch (Exception e) {
            log.error("searchProjects({}): Failed to search projects with query '{}'", query, query, e);

            throw ToolUtils.toToolExecutionException("search projects", e, ProjectErrorType.SEARCH_PROJECTS);
        }
    }

    @Tool(
        description = "Get project deployment and execution status. Returns detailed status information including deployment environments and their states.")
    public ProjectStatusInfo getProjectStatus(
        @ToolParam(description = "The ID of the project to get status for") long projectId, ToolContext toolContext) {

        scopedProjectGuard.checkProject(projectId, ScopedProjectGuard.WORKFLOW_VIEW, toolContext,
            ProjectErrorType.GET_PROJECT_STATUS);

        try {
            ProjectDTO projectDTO = projectFacade.getProject(projectId);

            List<ProjectDeploymentStatusInfo> deploymentStatuses = getProjectDeploymentStatusInfos(projectDTO);

            if (log.isDebugEnabled()) {
                log.debug(
                    "getProjectStatus({}): Retrieved status for project {} with {} deployments", projectId, projectId,
                    deploymentStatuses.size());
            }

            return new ProjectStatusInfo(
                projectDTO.id(), projectDTO.name(), getLastStatusName(projectDTO),
                projectDTO.lastPublishedDate() != null,
                projectDTO.lastProjectVersion(), projectDTO.lastPublishedDate(), deploymentStatuses);
        } catch (Exception e) {
            log.error("getProjectStatus({}): Failed to get status for project {}", projectId, projectId, e);

            throw ToolUtils.toToolExecutionException("get project status", e, ProjectErrorType.GET_PROJECT_STATUS);
        }
    }

    @Tool(
        description = "Create a new project. Returns the created project information including id, name, description, and status. Not available in an embedded chat confined to one project.")
    public ProjectInfo createProject(
        @ToolParam(description = "The name of the new project") String name,
        @ToolParam(required = false, description = "The description of the new project") String description,
        @ToolParam(
            required = false,
            description = "The ID of an existing project category. Leave it out unless the user names a category.") Long categoryId,
        @ToolParam(
            required = false, description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) Long workspaceId,
        @ToolParam(required = false, description = "The tag IDs to associate with the project") List<Long> tagIds,
        ToolContext toolContext) {

        scopedProjectGuard.checkProjectChangeAllowed(toolContext, ProjectErrorType.CREATE_PROJECT);

        long resolvedWorkspaceId = requireWorkspaceId(workspaceId, toolContext, ProjectErrorType.CREATE_PROJECT);

        try {
            String trimmedDescription = description == null ? null : description.trim();

            long projectId = projectFacade.createProject(
                ProjectDTO.builder()
                    .category(getCategory(categoryId, resolvedWorkspaceId))
                    .description(
                        trimmedDescription == null || trimmedDescription.isEmpty() ? null : trimmedDescription)
                    .name(name)
                    .tags(getTags(tagIds, resolvedWorkspaceId))
                    .workspaceId(resolvedWorkspaceId)
                    .build());

            ProjectDTO projectDTO = projectFacade.getProject(projectId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "createProject({}, {}, {}, {}, {}): Created project {} with name '{}'", name, description,
                    categoryId, resolvedWorkspaceId, tagIds, projectDTO.id(), projectDTO.name());
            }

            return getProjectInfo(projectDTO);
        } catch (Exception e) {
            log.error(
                "createProject({}, {}, {}, {}, {}): Failed to create project with name '{}'", name, description,
                categoryId, resolvedWorkspaceId, tagIds, name, e);

            throw ToolUtils.toToolExecutionException("create project", e, ProjectErrorType.CREATE_PROJECT);
        }
    }

    @Tool(
        description = "Update project settings and metadata. Returns the updated project information including id, name, description, and status. Not available in an embedded chat confined to one project.")
    public ProjectInfo updateProject(
        @ToolParam(description = "The ID of the project to update") long projectId,
        @ToolParam(required = false, description = "The new name of the project") String name,
        @ToolParam(required = false, description = "The new description of the project") String description,
        @ToolParam(
            required = false,
            description = "The ID of an existing project category to move the project to. Leave it out unless the user names a category.") Long categoryId,
        @ToolParam(required = false, description = "The new tag IDs to associate with the project") List<Long> tagIds,
        ToolContext toolContext) {

        scopedProjectGuard.checkProjectChangeAllowed(toolContext, ProjectErrorType.UPDATE_PROJECT);
        scopedProjectGuard.checkProjectNotHidden(projectId, toolContext, ProjectErrorType.UPDATE_PROJECT);

        try {
            ProjectDTO existingProjectDTO = projectFacade.getProject(projectId);

            String trimmedName = name == null ? null : name.trim();
            long workspaceId = Objects.requireNonNull(existingProjectDTO.workspaceId());

            projectFacade.updateProject(
                ProjectDTO.builder()
                    .category(
                        categoryId == null ? existingProjectDTO.category() : getCategory(categoryId, workspaceId))
                    .description(description == null ? existingProjectDTO.description() : description)
                    .id(existingProjectDTO.id())
                    .name(trimmedName == null || trimmedName.isEmpty() ? existingProjectDTO.name() : trimmedName)
                    .projectVersions(existingProjectDTO.projectVersions())
                    .tags(tagIds == null ? existingProjectDTO.tags() : getTags(tagIds, workspaceId))
                    .version(existingProjectDTO.version())
                    .workspaceId(workspaceId)
                    .build());

            ProjectDTO updatedProjectDTO = projectFacade.getProject(projectId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "updateProject({}, {}, {}, {}, {}): Updated project {} with name '{}'", projectId, name,
                    description, categoryId, tagIds, updatedProjectDTO.id(), updatedProjectDTO.name());
            }

            return getProjectInfo(updatedProjectDTO);
        } catch (Exception e) {
            log.error(
                "updateProject({}, {}, {}, {}, {}): Failed to update project {}", projectId, name, description,
                categoryId, tagIds, projectId, e);

            throw ToolUtils.toToolExecutionException("update project", e, ProjectErrorType.UPDATE_PROJECT);
        }
    }

    @Tool(
        description = "Delete a project and all its workflows. Returns a confirmation message. Not available in an embedded chat confined to one project.")
    public String deleteProject(
        @ToolParam(description = "The ID of the project to delete") long projectId, ToolContext toolContext) {

        scopedProjectGuard.checkProjectChangeAllowed(toolContext, ProjectErrorType.DELETE_PROJECT);
        scopedProjectGuard.checkProjectNotHidden(projectId, toolContext, ProjectErrorType.DELETE_PROJECT);

        try {
            ProjectDTO projectDTO = projectFacade.getProject(projectId);

            String projectName = projectDTO.name();

            projectFacade.deleteProject(projectId);

            if (log.isDebugEnabled()) {
                log.debug("deleteProject({}): Deleted project {} with name '{}'", projectId, projectId, projectName);
            }

            return "Project '" + projectName + "' (ID: " + projectId +
                ") has been successfully deleted along with all its workflows.";
        } catch (Exception e) {
            log.error("deleteProject({}): Failed to delete project {}", projectId, projectId, e);

            throw ToolUtils.toToolExecutionException("delete project", e, ProjectErrorType.DELETE_PROJECT);
        }
    }

    @Tool(
        description = "Publish a project version for deployment. Returns the published project version information. Not available in an embedded chat confined to one project.")
    public ProjectPublishInfo publishProject(
        @ToolParam(description = "The ID of the project to publish") long projectId,
        @ToolParam(required = false, description = "The description for this published version") String description,
        ToolContext toolContext) {

        scopedProjectGuard.checkProjectChangeAllowed(toolContext, ProjectErrorType.PUBLISH_PROJECT);
        scopedProjectGuard.checkProjectNotHidden(projectId, toolContext, ProjectErrorType.PUBLISH_PROJECT);

        try {
            int draftProjectVersion = projectFacade.publishProject(projectId, description, false);

            int publishedVersion = draftProjectVersion - 1;

            ProjectDTO updatedProjectDTO = projectFacade.getProject(projectId);

            if (log.isDebugEnabled()) {
                log.debug(
                    "publishProject({}, {}): Published project {} version {} with description '{}'", projectId,
                    description, projectId, publishedVersion, description);
            }

            return new ProjectPublishInfo(
                updatedProjectDTO.id(), updatedProjectDTO.name(), publishedVersion, description,
                updatedProjectDTO.lastPublishedDate());
        } catch (Exception e) {
            log.error("publishProject({}, {}): Failed to publish project {}", projectId, description, projectId, e);

            throw ToolUtils.toToolExecutionException("publish project", e, ProjectErrorType.PUBLISH_PROJECT);
        }
    }

    private long requireWorkspaceId(
        @Nullable Long workspaceId, @Nullable ToolContext toolContext, ProjectErrorType projectErrorType) {

        Long resolvedWorkspaceId;

        try {
            resolvedWorkspaceId = AutomationToolInvocationContext.resolveWorkspaceId(
                workspaceId, toolContext, workspaceFacade);
        } catch (WorkspaceNotAccessibleException exception) {
            throw new ExecutionException(exception.getMessage(), exception, projectErrorType);
        }

        if (resolvedWorkspaceId == null) {
            throw new ExecutionException(
                "workspaceId is required - call listWorkspaces to find the workspace id.", projectErrorType);
        }

        return resolvedWorkspaceId;
    }

    private @Nullable Category getCategory(@Nullable Long categoryId, long workspaceId) {
        if (categoryId == null) {
            return null;
        }

        List<Category> categories = projectCategoryFacade.getProjectCategories(workspaceId);

        Optional<Category> categoryOptional = categories.stream()
            .filter(category -> Objects.equals(category.getId(), categoryId))
            .findFirst();

        return categoryOptional.orElseThrow(() -> new IllegalArgumentException(
            "Category " + categoryId + " not found. " + (categories.isEmpty()
                ? "The workspace has no categories, so leave categoryId out."
                : "Leave categoryId out, or use one of: " + categories.stream()
                    .map(category -> category.getId() + " (" + category.getName() + ")")
                    .collect(Collectors.joining(", ")))));
    }

    private List<Tag> getTags(@Nullable List<Long> tagIds, long workspaceId) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }

        List<Tag> tags = projectTagFacade.getProjectTags(workspaceId)
            .stream()
            .filter(tag -> tagIds.contains(tag.getId()))
            .toList();

        if (tags.size() != tagIds.size()) {
            throw new IllegalArgumentException("One or more tags not found: " + tagIds);
        }

        return tags;
    }

    private List<ProjectDeploymentStatusInfo> getProjectDeploymentStatusInfos(ProjectDTO projectDTO) {
        List<ProjectDeploymentDTO> projectDeploymentDTOs = projectDeploymentFacade.getWorkspaceProjectDeployments(
            Objects.requireNonNull(projectDTO.workspaceId()), null, projectDTO.id(), null, false);

        return projectDeploymentDTOs.stream()
            .map(ProjectTools::getProjectDeploymentStatusInfo)
            .toList();
    }

    private List<ProjectInfo> getMatchingProjects(
        @Nullable Long scopedProjectId, @Nullable Long workspaceId, @Nullable String query) {

        String lowerQuery = query == null ? "" : query.toLowerCase()
            .trim();

        return getAccessibleProjects(scopedProjectId, workspaceId).stream()
            .filter(projectDTO -> lowerQuery.isEmpty() || contains(projectDTO.name(), lowerQuery) ||
                contains(projectDTO.description(), lowerQuery))
            .map(ProjectTools::getProjectInfo)
            .toList();
    }

    private List<ProjectDTO> getAccessibleProjects(@Nullable Long scopedProjectId, @Nullable Long workspaceId) {
        if (scopedProjectId != null) {
            return List.of(projectFacade.getProject(scopedProjectId));
        }

        return projectFacade.getWorkspaceProjects(
            null, null, false, null, null, null, Objects.requireNonNull(workspaceId));
    }

    private static boolean contains(@Nullable String value, String lowerQuery) {
        return value != null && value.toLowerCase()
            .contains(lowerQuery);
    }

    private static ProjectDeploymentStatusInfo getProjectDeploymentStatusInfo(
        ProjectDeploymentDTO projectDeploymentDTO) {

        Environment environment = projectDeploymentDTO.environment();

        return new ProjectDeploymentStatusInfo(
            projectDeploymentDTO.id(), environment.name(), projectDeploymentDTO.enabled(),
            projectDeploymentDTO.enabled(), projectDeploymentDTO.createdDate(),
            projectDeploymentDTO.lastModifiedDate());
    }

    private static ProjectInfo getProjectInfo(ProjectDTO projectDTO) {
        return new ProjectInfo(
            projectDTO.id(), projectDTO.name(), projectDTO.description(), getStatusName(projectDTO),
            projectDTO.createdDate(), projectDTO.lastModifiedDate());
    }

    private static String getLastStatusName(ProjectDTO projectDTO) {
        ProjectVersion.Status lastStatus = projectDTO.lastStatus();

        return lastStatus.name();
    }

    private static String getStatusName(ProjectDTO projectDTO) {
        ProjectVersion.Status status = projectDTO.lastPublishedDate() == null
            ? ProjectVersion.Status.DRAFT : ProjectVersion.Status.PUBLISHED;

        return status.name();
    }

    private static List<Long> getTagIds(@Nullable List<Tag> tags) {
        if (tags == null) {
            return List.of();
        }

        return tags.stream()
            .map(Tag::getId)
            .toList();
    }
}
