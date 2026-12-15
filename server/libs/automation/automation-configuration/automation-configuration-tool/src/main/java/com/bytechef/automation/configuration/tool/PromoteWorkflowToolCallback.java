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
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.InitialProjectDeploymentWorkflow;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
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

    private static final String SUPPORTED_ENVIRONMENTS = Arrays.stream(Environment.values())
        .map(Environment::name)
        .collect(Collectors.joining(", "));

    private static final String DESCRIPTION = """
        Promote a workflow to another environment. Internally creates a new project deployment in the target
        environment using the supplied published project version, and optionally enables it. Use this when the
        user says "promote my customer-support workflow to production" or "deploy v3 of my workflow to staging."
        Pass projectId (numeric, from listWorkflows), projectVersion (a PUBLISHED version — not the current
        DRAFT), targetEnvironment (one of: %s), and optionally enable (default false) to toggle the deployment
        on in one step. Every workflow and agent of the version is added with the connections selected while
        building it, when they belong to the target environment. Returns {projectDeploymentId, projectId,
        projectVersion, environment, enabled, workflows}. workflows lists {workflow, enabled, missing}: one
        with a non-empty missing list is added switched off and does not run until its connections
        and inputs are set and it is switched on with updateProjectDeploymentWorkflow. When no workflow is ready, the
        deployment stays disabled even with enable=true.""".formatted(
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
                    "name": {"type": "string", "description": "Optional human-readable deployment name"},
                    "description": {"type": "string", "description": "Optional description"}
                },
                "required": ["projectId", "projectVersion", "targetEnvironment"]
            }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public PromoteWorkflowToolCallback(ProjectDeploymentFacade projectDeploymentFacade) {
        this.projectDeploymentFacade = projectDeploymentFacade;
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

            List<InitialProjectDeploymentWorkflow> initialProjectDeploymentWorkflows =
                projectDeploymentFacade.getInitialProjectDeploymentWorkflows(
                    projectId, input.projectVersion(), targetEnvironment);

            if (initialProjectDeploymentWorkflows.isEmpty()) {
                return toolError(
                    "Project " + projectId + " has no workflows in version " + input.projectVersion());
            }

            ProjectDeploymentDTO dto = ProjectDeploymentDTO.builder()
                .projectId(projectId)
                .projectVersion(input.projectVersion())
                .environment(targetEnvironment)
                .name(input.name())
                .description(input.description())
                .enabled(false)
                .projectDeploymentWorkflows(
                    initialProjectDeploymentWorkflows.stream()
                        .map(InitialProjectDeploymentWorkflow::projectDeploymentWorkflow)
                        .toList())
                .build();

            long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(dto);

            List<DeployedWorkflow> deployedWorkflows = DeployedWorkflow.of(initialProjectDeploymentWorkflows);

            boolean enabled = Boolean.TRUE.equals(input.enable()) && deployedWorkflows.stream()
                .anyMatch(DeployedWorkflow::enabled);

            if (enabled) {
                projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
            }

            return writeResult(
                new PromoteWorkflowOutput(
                    projectDeploymentId, projectId, input.projectVersion(), targetEnvironment.name(), enabled,
                    deployedWorkflows));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record PromoteWorkflowInput(
        String projectId, Integer projectVersion, String targetEnvironment, @Nullable Boolean enable,
        @Nullable String name, @Nullable String description) {
    }

    public record PromoteWorkflowOutput(
        long projectDeploymentId, long projectId, int projectVersion, String environment, boolean enabled,
        List<DeployedWorkflow> workflows) {

        public PromoteWorkflowOutput {
            workflows = List.copyOf(workflows);
        }
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }
}
