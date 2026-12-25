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
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.security.access.AccessDeniedException;

/**
 * @author Ivica Cardic
 */
final class ProjectDeploymentWorkspaceGuard {

    private ProjectDeploymentWorkspaceGuard() {
    }

    static @Nullable String findProjectWorkspaceError(
        ProjectFacade projectFacade, @Nullable ToolContext toolContext, long projectId) {

        Long workspaceId = getWorkspaceId(toolContext);

        if (workspaceId == null || isProjectInWorkspace(projectFacade, projectId, workspaceId)) {
            return null;
        }

        return "Project " + projectId + " not found in the current workspace";
    }

    static @Nullable String findWorkspaceError(
        ProjectDeploymentFacade projectDeploymentFacade, @Nullable ToolContext toolContext, long projectDeploymentId) {

        Long workspaceId = getWorkspaceId(toolContext);

        if (workspaceId == null) {
            return "Workspace context unavailable - open this chat from the AI Hub of a workspace.";
        }

        List<ProjectDeploymentDTO> workspaceProjectDeployments = getReadableProjectDeployments(
            projectDeploymentFacade, workspaceId, null);

        boolean inWorkspace = workspaceProjectDeployments.stream()
            .anyMatch(projectDeployment -> Objects.equals(projectDeployment.id(), projectDeploymentId));

        if (!inWorkspace) {
            return "Project deployment " + projectDeploymentId + " not found in the current workspace";
        }

        return null;
    }

    static List<ProjectDeploymentDTO> getReadableProjectDeployments(
        ProjectDeploymentFacade projectDeploymentFacade, long workspaceId, @Nullable Long projectId) {

        try {
            return projectDeploymentFacade.getWorkspaceProjectDeployments(workspaceId, null, projectId, null, false);
        } catch (AccessDeniedException exception) {
            Environment apiKeyEnvironment = ApiKeyBoundPrincipal.fetchCurrentEnvironment()
                .orElseThrow(() -> exception);

            return projectDeploymentFacade.getWorkspaceProjectDeployments(
                workspaceId, (long) apiKeyEnvironment.ordinal(), projectId, null, false);
        }
    }

    private static @Nullable Long getWorkspaceId(@Nullable ToolContext toolContext) {
        AutomationToolInvocationContext invocationContext =
            AutomationToolInvocationContext.fromToolContext(toolContext);

        return invocationContext == null ? null : invocationContext.workspaceId();
    }

    private static boolean isProjectInWorkspace(ProjectFacade projectFacade, long projectId, long workspaceId) {
        try {
            ProjectDTO projectDTO = projectFacade.getProject(projectId);

            return Objects.equals(projectDTO.workspaceId(), workspaceId);
        } catch (AccessDeniedException exception) {
            return false;
        }
    }
}
