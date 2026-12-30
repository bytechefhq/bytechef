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

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ProjectDeploymentServiceImpl implements ProjectDeploymentService {

    private final ProjectDeploymentRepository projectDeploymentRepository;

    public ProjectDeploymentServiceImpl(ProjectDeploymentRepository projectDeploymentRepository) {
        this.projectDeploymentRepository = projectDeploymentRepository;
    }

    @Override
    public ProjectDeployment create(ProjectDeployment projectDeployment) {
        Assert.notNull(projectDeployment, "'projectDeployment' must not be null");
        Assert.isTrue(projectDeployment.getId() == null, "'id' must be null");
        Assert.notNull(projectDeployment.getProjectId(), "'projectId' must not be null");
        Assert.notNull(projectDeployment.getName(), "'name' must not be null");

        projectDeployment.setEnabled(false);

        if (projectDeployment.getUuid() == null) {
            projectDeployment.setUuid(UUID.randomUUID());
        }

        return projectDeploymentRepository.save(projectDeployment);
    }

    @Override
    public void delete(long id) {
        projectDeploymentRepository.deleteById(id);
    }

    @Override
    public Optional<ProjectDeployment> fetchProjectDeployment(long projectId, Environment environment) {
        return projectDeploymentRepository.findByProjectIdAndEnvironment(projectId, environment.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProjectDeployment> fetchProjectDeployment(UUID uuid, Environment environment) {
        return projectDeploymentRepository.findByUuidAndEnvironment(uuid, environment.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProjectDeployment> fetchProjectDeployment(long id) {
        return projectDeploymentRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getAllProjectDeployments(long projectId) {
        return projectDeploymentRepository.findAllByProjectId(projectId);
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectDeployment getProjectDeployment(long id) {
        return OptionalUtils.get(projectDeploymentRepository.findById(id));
    }

    @Override
    public ProjectDeployment getProjectDeployment(long projectId, Environment environment) {
        return OptionalUtils.get(
            projectDeploymentRepository.findByProjectIdAndEnvironment(projectId, environment.ordinal()));
    }

    @Override
    public long getProjectDeploymentId(long projectId, Environment environment) {
        return getProjectDeployment(projectId, environment)
            .getId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getProjectDeployments() {
        return getProjectDeployments(null, null, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getProjectDeployments(List<Long> ids) {
        return projectDeploymentRepository.findAllByIdIn(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getProjectDeployments(long projectId) {
        return getProjectDeployments(null, null, projectId, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectDeployment> getProjectDeployments(
        Boolean embedded, Environment environment, Long projectId, Long tagId, Long workspaceId) {

        return projectDeploymentRepository.findAllProjectDeployments(
            embedded, environment == null ? null : environment.ordinal(), projectId, tagId,
            workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> getOwnedProjectDeploymentIds(
        ProjectDeploymentOwner projectDeploymentOwner, @Nullable Environment environment, long workspaceId) {

        return projectDeploymentRepository.findAllOwnedProjectDeploymentIds(
            projectDeploymentOwner, environment == null ? null : environment.ordinal(), workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isProjectDeploymentEnabled(long projectDeploymentId) {
        return projectDeploymentRepository.findById(projectDeploymentId)
            .map(ProjectDeployment::isEnabled)
            .orElse(false);
    }

    @Override
    public ProjectDeployment update(long id, List<Long> tagIds) {
        ProjectDeployment projectDeployment = getProjectDeployment(id);

        projectDeployment.setTagIds(tagIds);

        return projectDeploymentRepository.save(projectDeployment);
    }

    @Override
    public ProjectDeployment update(ProjectDeployment projectDeployment) {
        Assert.notNull(projectDeployment, "'projectDeployment' must not be null");
        Assert.notNull(projectDeployment.getProjectId(), "'projectId' must not be null");
        Assert.notNull(projectDeployment.getName(), "'name' must not be null");

        ProjectDeployment curProjectDeployment =
            getProjectDeployment(Validate.notNull(projectDeployment.getId(), "id"));

        curProjectDeployment.setDescription(projectDeployment.getDescription());
        curProjectDeployment.setEnabled(projectDeployment.isEnabled());
        curProjectDeployment.setName(projectDeployment.getName());
        curProjectDeployment.setProjectVersion(projectDeployment.getProjectVersion());
        curProjectDeployment.setTagIds(projectDeployment.getTagIds());
        curProjectDeployment.setVersion(projectDeployment.getVersion());

        return projectDeploymentRepository.save(curProjectDeployment);
    }

    @Override
    public void confirmProjectVersion(long id, int projectVersion) {
        ProjectDeployment projectDeployment = getProjectDeployment(id);

        if (projectDeployment.getProjectVersion() != projectVersion) {
            throw new ConfigurationException(
                getDeploymentChangedMessage(id), ProjectDeploymentErrorType.DEPLOYMENT_CHANGED);
        }

        try {
            projectDeploymentRepository.save(projectDeployment);
        } catch (OptimisticLockingFailureException exception) {
            throw new ConfigurationException(
                getDeploymentChangedMessage(id), exception, ProjectDeploymentErrorType.DEPLOYMENT_CHANGED);
        }
    }

    @Override
    public void disableAllProjectDeployments() {
        for (ProjectDeployment deployment : projectDeploymentRepository.findAll()) {
            if (deployment.isEnabled()) {
                updateEnabled(deployment.getId(), false);
            }
        }
    }

    @Override
    public void updateEnabled(long id, boolean enabled) {
        ProjectDeployment projectDeployment = getProjectDeployment(id);

        projectDeployment.setEnabled(enabled);

        projectDeploymentRepository.save(projectDeployment);
    }

    @Override
    public void updateUuid(long id, UUID uuid) {
        ProjectDeployment projectDeployment = getProjectDeployment(id);

        projectDeployment.setUuid(uuid);

        projectDeploymentRepository.save(projectDeployment);
    }

    private static String getDeploymentChangedMessage(long id) {
        return "Project deployment %d was changed in the meantime. Try again.".formatted(id);
    }
}
