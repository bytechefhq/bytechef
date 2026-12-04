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

package com.bytechef.automation.configuration.tool.security;

import com.bytechef.ai.copilot.security.CopilotWorkflowAccessAuthorizer;

import com.bytechef.ai.copilot.util.Source.WorkflowOwner;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnProperty(prefix = "bytechef.ai.copilot", name = "enabled", havingValue = "true")
public class ProjectCopilotWorkflowAccessAuthorizer implements CopilotWorkflowAccessAuthorizer {

    private final @Nullable PermissionService permissionService;
    private final @Nullable ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ProjectCopilotWorkflowAccessAuthorizer(
        Optional<PermissionService> permissionService, Optional<ProjectWorkflowService> projectWorkflowService) {

        this.permissionService = permissionService.orElse(null);
        this.projectWorkflowService = projectWorkflowService.orElse(null);
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return WorkflowOwner.DEFAULT;
    }

    @Override
    public WorkflowAccessScope authorize(String workflowId, boolean build) {
        if (permissionService == null || projectWorkflowService == null) {
            throw new AccessDeniedException("Workflow authorization is not available");
        }

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        if (!permissionService.hasWorkspaceScopeForProject(
            projectWorkflow.getProjectId(), build ? "WORKFLOW_EDIT" : "WORKFLOW_VIEW")) {

            throw new AccessDeniedException("Access denied to workflow " + workflowId);
        }

        return WorkflowAccessScope.NONE;
    }
}
