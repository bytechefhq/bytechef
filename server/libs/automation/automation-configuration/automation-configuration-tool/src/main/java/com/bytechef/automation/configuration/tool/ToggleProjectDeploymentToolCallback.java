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
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class ToggleProjectDeploymentToolCallback implements ToolCallback {

    static final String TOOL_NAME = "toggleProjectDeployment";

    private static final String DESCRIPTION = """
        Enable or disable an existing project deployment. Enabling cascades to enabling each contained
        workflow's static-webhook triggers; disabling tears those triggers down. Supply projectDeploymentId
        and enabled (boolean). Returns {projectDeploymentId, enabled, enabledWorkflows, disabledWorkflows} on
        success; only the enabled workflows run. Fails when enabling a deployment without an enabled
        workflow, because nothing would run.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectDeploymentId": {"type": "integer", "description": "Numeric project deployment id"},
                "enabled": {"type": "boolean", "description": "Target enabled state"}
            },
            "required": ["projectDeploymentId", "enabled"]
        }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ToggleProjectDeploymentToolCallback(ProjectDeploymentFacade projectDeploymentFacade) {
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
            ToggleProjectDeploymentInput input = JsonUtils.read(toolInput, ToggleProjectDeploymentInput.class);

            if (input.projectDeploymentId() == null || input.projectDeploymentId()
                .isBlank()) {
                return toolError("projectDeploymentId is required");
            }

            if (input.enabled() == null) {
                return toolError("enabled is required");
            }

            long projectDeploymentId;

            try {
                projectDeploymentId = Long.parseLong(input.projectDeploymentId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid projectDeploymentId — must be a numeric id");
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findWorkspaceError(
                projectDeploymentFacade, toolContext, projectDeploymentId);

            if (workspaceError != null) {
                return toolError(workspaceError);
            }

            int enabledWorkflows = 0;
            int disabledWorkflows = 0;

            try {
                ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
                    projectDeploymentId);

                for (ProjectDeploymentWorkflowDTO projectDeploymentWorkflow : projectDeployment
                    .projectDeploymentWorkflows()) {

                    if (projectDeploymentWorkflow.enabled()) {
                        enabledWorkflows++;
                    } else {
                        disabledWorkflows++;
                    }
                }

                if (input.enabled() && enabledWorkflows == 0) {
                    return toolError(
                        "Project deployment " + projectDeploymentId + " has no enabled workflow, so nothing would " +
                            "run. The user must set the missing connections or inputs and switch on a workflow in " +
                            "the deployment on the Deployments page first.");
                }

                projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, input.enabled());
            } catch (NoSuchElementException exception) {
                return toolError("Project deployment " + projectDeploymentId + " not found");
            }

            return writeResult(
                new ToggleProjectDeploymentOutput(
                    projectDeploymentId, input.enabled(), enabledWorkflows, disabledWorkflows));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(ToggleProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record ToggleProjectDeploymentInput(String projectDeploymentId, Boolean enabled) {
    }

    public record ToggleProjectDeploymentOutput(
        long projectDeploymentId, boolean enabled, int enabledWorkflows, int disabledWorkflows) {
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(ToggleProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }
}
