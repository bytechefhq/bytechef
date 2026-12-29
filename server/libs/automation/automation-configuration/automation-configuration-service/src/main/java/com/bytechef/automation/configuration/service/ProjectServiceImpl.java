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
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.automation.configuration.listener.ProjectGitSyncEventListener;
import com.bytechef.automation.configuration.listener.ProjectPublishPreListener;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ProjectServiceImpl implements ProjectService {

    private final ApplicationContext applicationContext;
    private final ProjectRepository projectRepository;
    private final ProjectWorkflowRepository projectWorkflowRepository;

    @SuppressFBWarnings("EI")
    public ProjectServiceImpl(
        ApplicationContext applicationContext, ProjectRepository projectRepository,
        ProjectWorkflowRepository projectWorkflowRepository) {

        this.applicationContext = applicationContext;
        this.projectRepository = projectRepository;
        this.projectWorkflowRepository = projectWorkflowRepository;
    }

    @Override
    public long countProjects() {
        return projectRepository.count();
    }

    @Override
    public Project create(Project project) {
        Assert.notNull(project, "'project' must not be null");
        Assert.isTrue(project.getId() == null, "'id' must be null");
        Assert.notNull(project.getName(), "'name' must not be null");

        return projectRepository.save(project);
    }

    @Override
    public void delete(long id) {
        projectRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Project> fetchProject(long id) {
        return projectRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Project> fetchProject(String name, long workspaceId) {
        List<Long> projectIds = projectRepository.findProjectIdsByNameIgnoreCaseExcludingOwned(name, workspaceId);

        if (projectIds.size() > 1) {
            throw new IncorrectResultSizeDataAccessException(
                "Expected one project named '" + name + "' in workspace " + workspaceId + " but found " +
                    projectIds.size(),
                1, projectIds.size());
        }

        if (projectIds.isEmpty()) {
            return Optional.empty();
        }

        return projectRepository.findById(projectIds.getFirst());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Project> fetchWorkflowProject(String workflowId) {
        return projectRepository.findByWorkflowId(workflowId);
    }

    @Override
    @Transactional(readOnly = true)
    public Project getProjectDeploymentProject(long projectDeploymentId) {
        return OptionalUtils.get(projectRepository.findByProjectDeploymentId(projectDeploymentId));
    }

    @Override
    @Transactional(readOnly = true)
    public Project getProject(long id) {
        return OptionalUtils.get(projectRepository.findById(id), "Project " + id + " not found");
    }

    @Override
    @Transactional(readOnly = true)
    public Project getProject(UUID uuid) {
        return projectRepository.findByUuid(uuid)
            .orElseThrow(() -> new IllegalArgumentException("Project not found"));
    }

    @Override
    public List<ProjectVersion> getProjectVersions(Long id) {
        Project project = getProject(id);

        return project.getProjectVersions()
            .stream()
            .sorted((o1, o2) -> Integer.compare(o2.getVersion(), o1.getVersion()))
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectVersion getPublishedProjectVersion(long id, int projectVersion) {
        Project project = getProject(id);

        ProjectVersion publishedProjectVersion = project.fetchProjectVersion(projectVersion)
            .orElseThrow(() -> new ConfigurationException(
                "Project version v=%s not found".formatted(projectVersion),
                ProjectErrorType.PROJECT_VERSION_NOT_FOUND));

        if (publishedProjectVersion.getStatus() != Status.PUBLISHED) {
            throw new ConfigurationException(
                "Project version v=%s is not published".formatted(projectVersion),
                ProjectErrorType.PROJECT_VERSION_NOT_PUBLISHED);
        }

        return publishedProjectVersion;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Project> getProjects() {
        return CollectionUtils.toList(projectRepository.findAll(Sort.by("name")));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Project> getProjects(List<Long> ids) {
        return CollectionUtils.toList(projectRepository.findAllById(ids));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Project> getProjects(
        Boolean apiCollections, Long categoryId, Boolean projectDeployments, Long tagId,
        Status status, Long workspaceId) {

        return projectRepository
            .findAllProjects(
                apiCollections, categoryId, projectDeployments, tagId, status == null ? null : status.ordinal(),
                workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public Project getWorkflowProject(String workflowId) {
        return OptionalUtils.get(projectRepository.findByWorkflowId(workflowId));
    }

    @Override
    public List<Long> getWorkspaceProjectIds(long workspaceId) {
        return getWorkspaceProjectIds(workspaceId, EnumSet.allOf(ProjectOwner.class));
    }

    @Override
    public List<Long> getWorkspaceProjectIds(long workspaceId, Set<ProjectOwner> excludedProjectOwners) {
        return projectRepository.findProjectIdsByWorkspaceIdExcludingOwned(workspaceId, excludedProjectOwners);
    }

    @Override
    public int publishProject(
        long id, String description, boolean syncWithGit, boolean failOnMissingReference) {

        Map<String, ProjectPublishPreListener> projectPublishPreListeners = applicationContext.getBeansOfType(
            ProjectPublishPreListener.class);

        for (ProjectPublishPreListener projectPublishPreListener : projectPublishPreListeners.values()) {
            projectPublishPreListener.onBeforePublishProject(id);
        }

        Project project = getProject(id);

        checkWorkflowsBeforePublish(project, failOnMissingReference);

        int newVersion = project.publish(description);

        if (syncWithGit) {
            Map<String, ProjectGitSyncEventListener> beansOfType = applicationContext.getBeansOfType(
                ProjectGitSyncEventListener.class);

            if (!beansOfType.isEmpty()) {
                ProjectGitSyncEventListener projectGitSyncEventListener = beansOfType.values()
                    .stream()
                    .findFirst()
                    .get();

                projectGitSyncEventListener.onBeforePublishProject(project);
            }
        }

        projectRepository.save(project);

        ProjectVersion publishedProjectVersion = project.fetchProjectVersion(newVersion - 1)
            .orElseThrow();

        Instant publishedDate = publishedProjectVersion.getPublishedDate();

        projectRepository.updateDates(id, publishedDate, publishedDate);

        return newVersion;
    }

    @Override
    public void removeProjectVersion(long id, int projectVersion) {
        Project project = getProject(id);

        project.removeProjectVersion(projectVersion);

        projectRepository.save(project);
    }

    @Override
    public void restoreProjectVersionDates(long id, int projectVersion) {
        Project project = getProject(id);

        Instant lastModifiedDate = getPublishedProjectVersion(id, projectVersion).getPublishedDate();

        Instant createdDate = project.fetchProjectVersion(projectVersion - 1)
            .map(ProjectVersion::getPublishedDate)
            .orElse(lastModifiedDate);

        projectRepository.updateDates(id, createdDate, lastModifiedDate);
    }

    @Override
    public Project update(long id, List<Long> tagIds) {
        Project project = getProject(id);

        project.setTagIds(tagIds);

        return projectRepository.save(project);
    }

    @Override
    public Project update(Project project) {
        Assert.notNull(project, "'project' must not be null");
        Assert.notNull(project.getId(), "id");
        Assert.notNull(project.getName(), "name");

        Project curProject = getProject(project.getId());

        curProject.setCategoryId(project.getCategoryId());
        curProject.setDescription(project.getDescription());
        curProject.setName(project.getName());
        curProject.setTagIds(project.getTagIds());
        curProject.setVersion(project.getVersion());

        return projectRepository.save(curProject);
    }

    @Override
    public void updateLastModified(long id, String lastModifiedBy, Instant lastModifiedDate) {
        projectRepository.updateLastModified(id, lastModifiedBy, lastModifiedDate);
    }

    @Override
    public void updateLastModified(long id) {
        String currentUserLogin = SecurityUtils.fetchCurrentUserLogin()
            .orElse("system");

        projectRepository.updateLastModified(id, currentUserLogin, Instant.now());
    }

    private void checkWorkflowsBeforePublish(Project project, boolean failOnMissingReference) {
        Map<String, WorkflowPublishListener> workflowPublishListeners = applicationContext.getBeansOfType(
            WorkflowPublishListener.class);

        if (workflowPublishListeners.isEmpty()) {
            return;
        }

        List<String> workflowIds = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(project.getId(), project.getLastProjectVersion())
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        for (WorkflowPublishListener workflowPublishListener : workflowPublishListeners.values()) {
            workflowPublishListener.onBeforeWorkflowsPublish(workflowIds, failOnMissingReference);
        }
    }
}
