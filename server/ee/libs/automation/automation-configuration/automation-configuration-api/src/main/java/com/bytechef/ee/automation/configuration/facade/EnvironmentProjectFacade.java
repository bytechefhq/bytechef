/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface EnvironmentProjectFacade {

    void deleteProject(long workspaceId, Environment environment, long projectId);

    void deleteWorkflow(long workspaceId, String workflowId);

    ProjectDTO getProject(long workspaceId, long projectId);

    List<ProjectWorkflowDTO> getProjectWorkflows(long workspaceId, long projectId);

    List<ProjectDTO> getProjects(long workspaceId);
}
