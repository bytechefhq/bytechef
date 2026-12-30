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
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
public class CreateProjectDeploymentToolCallback implements ToolCallback {

    static final String TOOL_NAME = "createProjectDeployment";

    private static final String SUPPORTED_ENVIRONMENTS = Arrays.stream(Environment.values())
        .map(Environment::name)
        .collect(Collectors.joining(", "));

    private static final String DESCRIPTION = """
        Create a new project deployment that pins a published project version to a target environment.
        Supply projectId (numeric, from listWorkflows or context), projectVersion (a PUBLISHED version,
        not the current DRAFT), and environment (one of: %s). Optionally supply name (default: the name of
        the project) and description.
        Every workflow and agent of the version is added with the connections selected for that environment
        in the current draft. Returns {projectDeploymentId, projectId, projectVersion, environment, enabled,
        workflows} on success or {error: <message>} when the project is not published or the version is in
        DRAFT. workflows lists {workflow, enabled, missing}: one with a non-empty missing list is added
        switched off and does not run. Tell the user what is missing and why. Once you have it, call
        getProjectDeployment for the ids and names, and updateProjectDeploymentWorkflow to set it and switch
        the workflow on. The deployment itself is created disabled, so nothing runs yet: call
        toggleProjectDeployment to enable it.""".formatted(SUPPORTED_ENVIRONMENTS);

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "projectId": {"type": "integer", "description": "Numeric project id"},
                    "projectVersion": {"type": "integer", "description": "A PUBLISHED project version (not the current DRAFT)"},
                    "environment": {"type": "string", "description": "Target environment: DEVELOPMENT, STAGING, or PRODUCTION"},
                    "name": {"type": "string", "description": "Optional deployment name, by default the name of the project"},
                    "description": {"type": "string", "description": "Optional description"}
                },
                "required": ["projectId", "projectVersion", "environment"]
            }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateProjectDeploymentToolCallback(
        ProjectDeploymentFacade projectDeploymentFacade, ProjectFacade projectFacade) {

        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            CreateProjectDeploymentInput input = JsonUtils.read(toolInput, CreateProjectDeploymentInput.class);

            if (input.projectId() == null || input.projectId()
                .isBlank()) {
                return toolError("projectId is required");
            }

            if (input.projectVersion() == null) {
                return toolError("projectVersion is required");
            }

            if (input.environment() == null || input.environment()
                .isBlank()) {
                return toolError("environment is required (one of: " + SUPPORTED_ENVIRONMENTS + ")");
            }

            long projectId;

            try {
                projectId = Long.parseLong(input.projectId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid projectId — must be a numeric id");
            }

            Environment environment;

            try {
                environment = Environment.valueOf(input.environment()
                    .toUpperCase());
            } catch (IllegalArgumentException exception) {
                return toolError(
                    "Unknown environment '" + input.environment() + "'. Supported: " + SUPPORTED_ENVIRONMENTS);
            }

            String apiKeyBindingError = findApiKeyBindingError(projectId, environment);

            if (apiKeyBindingError != null) {
                return toolError(apiKeyBindingError);
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findProjectWorkspaceError(
                projectFacade, toolContext, projectId);

            if (workspaceError != null) {
                return toolError(workspaceError);
            }

            Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                projectId, environment, input.projectVersion());

            if (approvalLockReasonOptional.isPresent()) {
                return toolError(approvalLockReasonOptional.get());
            }

            DeployedProject deployedProject = projectDeploymentFacade.deployProject(
                projectId, input.projectVersion(), environment, input.name(), input.description());

            return writeResult(
                new DeploymentOutput(
                    deployedProject.projectDeploymentId(), projectId, input.projectVersion(), environment.name(),
                    false, null, deployedProject.workflows()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(CreateProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }

    private @Nullable String findApiKeyBindingError(long projectId, Environment environment) {
        Optional<ApiKeyBoundPrincipal> apiKeyBoundPrincipalOptional = ApiKeyBoundPrincipal.fetchCurrent();

        ApiKeyBoundPrincipal apiKeyBoundPrincipal = apiKeyBoundPrincipalOptional.orElse(null);

        if (apiKeyBoundPrincipal == null) {
            return null;
        }

        if (environment != apiKeyBoundPrincipal.environment()) {
            return "Environment " + environment + " is not the environment " + apiKeyBoundPrincipal.environment() +
                " this API key belongs to.";
        }

        ProjectDTO projectDTO;

        try {
            projectDTO = projectFacade.getProject(projectId);
        } catch (AccessDeniedException accessDeniedException) {
            return "You do not have permission to deploy project " + projectId + " with this API key.";
        }

        if (!Objects.equals(projectDTO.workspaceId(), apiKeyBoundPrincipal.workspaceId())) {
            return "Project " + projectId + " not found in the workspace this API key belongs to.";
        }

        return null;
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record CreateProjectDeploymentInput(
        String projectId, Integer projectVersion, String environment, @Nullable String name,
        @Nullable String description) {
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(CreateProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }
}
