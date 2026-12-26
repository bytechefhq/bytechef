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

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class DeploymentEnvironmentToolCallback implements ToolCallback {

    static final String PROJECT_DEPLOYMENT_ID = "projectDeploymentId";

    private final ToolCallback delegate;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    DeploymentEnvironmentToolCallback(ToolCallback delegate, ProjectDeploymentFacade projectDeploymentFacade) {
        this.delegate = delegate;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        AutomationToolInvocationContext invocationContext = AutomationToolInvocationContext.fromToolContext(
            toolContext);

        Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

        if (workspaceId != null) {
            Environment environment = fetchEnvironment(toolInput, workspaceId);
            int requestedEnvironmentId = AutomationToolInvocationContext.resolveEnvironmentOrDefault(
                invocationContext);

            if (environment != null && environment.ordinal() != requestedEnvironmentId) {
                return ToolErrors.toolError(
                    "This project deployment belongs to the " + environment + " environment, not to " +
                        Environment.values()[requestedEnvironmentId] + ".");
            }
        }

        return delegate.call(toolInput, toolContext);
    }

    private @Nullable Environment fetchEnvironment(String toolInput, long workspaceId) {
        JsonNode inputNode = JsonUtils.readTree(toolInput);

        JsonNode projectDeploymentIdNode = inputNode.path(PROJECT_DEPLOYMENT_ID);

        String projectDeploymentIdText = projectDeploymentIdNode.asString("");

        long projectDeploymentId;

        try {
            projectDeploymentId = Long.parseLong(projectDeploymentIdText.trim());
        } catch (NumberFormatException exception) {
            return null;
        }

        Optional<ApiKeyBoundPrincipal> apiKeyBoundPrincipalOptional = ApiKeyBoundPrincipal.fetchCurrent();

        if (apiKeyBoundPrincipalOptional.isPresent()) {
            return projectDeploymentFacade.fetchProjectDeploymentEnvironment(workspaceId, projectDeploymentId)
                .orElse(null);
        }

        List<ProjectDeploymentDTO> projectDeploymentDTOs =
            ProjectDeploymentWorkspaceGuard.getReadableProjectDeployments(projectDeploymentFacade, workspaceId, null);

        return projectDeploymentDTOs.stream()
            .filter(projectDeploymentDTO -> Objects.equals(projectDeploymentDTO.id(), projectDeploymentId))
            .map(ProjectDeploymentDTO::environment)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }
}
