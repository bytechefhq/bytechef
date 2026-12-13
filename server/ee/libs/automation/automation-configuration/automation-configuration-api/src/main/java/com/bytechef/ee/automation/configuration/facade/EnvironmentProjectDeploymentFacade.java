/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.ee.automation.configuration.dto.WorkflowConfigurationDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EnvironmentProjectDeploymentFacade {

    long createProjectDeployment(
        long workspaceId, Environment environment, long projectId, @Nullable Integer projectVersion,
        @Nullable String name, @Nullable String description, boolean enabled,
        List<WorkflowConfigurationDTO> workflowConfigurations);

    long createWorkflowExecution(
        long workspaceId, Environment environment, long projectDeploymentId, String workflowId);

    void deleteProjectDeployment(long workspaceId, Environment environment, long projectDeploymentId);

    void enableProjectDeployment(
        long workspaceId, Environment environment, long projectDeploymentId, boolean enable);

    ProjectDeploymentDTO getProjectDeployment(long workspaceId, Environment environment, long projectDeploymentId);

    List<ProjectDeploymentDTO> getProjectDeployments(
        long workspaceId, Environment environment, @Nullable Long projectId);

    void updateProjectDeploymentVersion(
        long workspaceId, Environment environment, long projectDeploymentId, int projectVersion,
        List<WorkflowConfigurationDTO> workflowConfigurations);
}
