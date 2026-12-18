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
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
public class PromoteWorkflowToolCallback implements ToolCallback {

    static final String TOOL_NAME = "promoteWorkflow";

    private static final Logger log = LoggerFactory.getLogger(PromoteWorkflowToolCallback.class);

    private static final String SUPPORTED_ENVIRONMENTS = Arrays.stream(Environment.values())
        .map(Environment::name)
        .collect(Collectors.joining(", "));

    private static final String DESCRIPTION = """
        Promote a workflow to another environment. Internally creates a new project deployment in the target
        environment using the supplied published project version, and optionally enables it. Use this when the
        user says "promote my customer-support workflow to production" or "deploy v3 of my workflow to staging."
        Pass projectId (numeric, from listWorkflows), projectVersion (a PUBLISHED version, not the current
        DRAFT), targetEnvironment (one of: %s), and optionally enable (default false) to toggle the deployment
        on in one step. Every workflow and agent of the version is added with the connections selected for the
        target environment in the current draft. Returns {projectDeploymentId, projectId, projectVersion,
        environment, enabled, workflows}. workflows lists {workflow, enabled, missing}: one with a non-empty
        missing list is added switched off and does not run. Tell the user what is missing and why. Once you
        have it, call getProjectDeployment for the ids and names, and updateProjectDeploymentWorkflow to set it
        and switch the workflow on. When no workflow is ready, the deployment stays disabled even with
        enable=true. When enabling fails, the result has enableError: the deployment exists but is disabled, so
        do not promote again, solve the reason and call toggleProjectDeployment.""".formatted(
        SUPPORTED_ENVIRONMENTS);

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "projectId": {"type": "integer", "description": "Numeric project id"},
                    "projectVersion": {"type": "integer", "description": "A PUBLISHED project version (not the current DRAFT)"},
                    "targetEnvironment": {"type": "string", "description": "Target environment: DEVELOPMENT, STAGING, or PRODUCTION"},
                    "enable": {"type": "boolean", "description": "Optional. When true, the deployment is toggled on after creation. Default: false."},
                    "name": {"type": "string", "description": "Optional deployment name, by default the name of the project"},
                    "description": {"type": "string", "description": "Optional description"}
                },
                "required": ["projectId", "projectVersion", "targetEnvironment"]
            }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public PromoteWorkflowToolCallback(ProjectDeploymentFacade projectDeploymentFacade, ProjectFacade projectFacade) {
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
            PromoteWorkflowInput input = JsonUtils.read(toolInput, PromoteWorkflowInput.class);

            if (input.projectId() == null || input.projectId()
                .isBlank()) {
                return toolError("projectId is required");
            }

            if (input.projectVersion() == null) {
                return toolError("projectVersion is required");
            }

            if (input.targetEnvironment() == null || input.targetEnvironment()
                .isBlank()) {
                return toolError("targetEnvironment is required (one of: " + SUPPORTED_ENVIRONMENTS + ")");
            }

            long projectId;

            try {
                projectId = Long.parseLong(input.projectId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid projectId — must be a numeric id");
            }

            Environment targetEnvironment;

            try {
                targetEnvironment = Environment.valueOf(input.targetEnvironment()
                    .toUpperCase());
            } catch (IllegalArgumentException exception) {
                return toolError(
                    "Unknown targetEnvironment '" + input.targetEnvironment() + "'. Supported: "
                        + SUPPORTED_ENVIRONMENTS);
            }

            Environment apiKeyEnvironment = ApiKeyBoundPrincipal.fetchCurrentEnvironment()
                .orElse(null);

            if (apiKeyEnvironment != null && targetEnvironment != apiKeyEnvironment) {
                return toolError(
                    "Environment " + targetEnvironment + " is not the environment " + apiKeyEnvironment +
                        " this API key belongs to.");
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findProjectWorkspaceError(
                projectFacade, toolContext, projectId);

            if (workspaceError != null) {
                return toolError(workspaceError);
            }

            DeployedProject deployedProject = projectDeploymentFacade.deployProject(
                projectId, input.projectVersion(), targetEnvironment, input.name(), input.description());

            long projectDeploymentId = deployedProject.projectDeploymentId();
            List<DeployedWorkflow> deployedWorkflows = deployedProject.workflows();

            boolean enable = Boolean.TRUE.equals(input.enable()) && deployedWorkflows.stream()
                .anyMatch(DeployedWorkflow::enabled);
            String enableError = enable ? enableProjectDeployment(projectDeploymentId) : null;

            return writeResult(
                new DeploymentOutput(
                    projectDeploymentId, projectId, input.projectVersion(), targetEnvironment.name(),
                    enable && enableError == null, enableError, deployedWorkflows));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }

    private @Nullable String enableProjectDeployment(long projectDeploymentId) {
        try {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

            return null;
        } catch (RuntimeException exception) {
            log.warn("Unable to enable project deployment id={}", projectDeploymentId, exception);

            return EnableFailures.getReason(exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record PromoteWorkflowInput(
        String projectId, Integer projectVersion, String targetEnvironment, @Nullable Boolean enable,
        @Nullable String name, @Nullable String description) {
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }
}
