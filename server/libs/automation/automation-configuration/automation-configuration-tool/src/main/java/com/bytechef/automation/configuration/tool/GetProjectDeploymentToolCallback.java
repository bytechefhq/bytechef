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
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowSettingsDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class GetProjectDeploymentToolCallback implements ToolCallback {

    static final String TOOL_NAME = "getProjectDeployment";

    private static final String DESCRIPTION = """
        Get one project deployment with every workflow of its project version, including a workflow that was never
        set up in this deployment. For each workflow it returns workflowId, label, enabled, the connections it uses
        (workflowNodeName, workflowConnectionKey, componentName, required, and the connectionId when one is set) and
        its inputs (name, type, required, and valueSet, never the value). Call it before
        updateProjectDeploymentWorkflow to see what is still missing.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectDeploymentId": {"type": "integer", "description": "Deployment id from listProjectDeployments"}
            },
            "required": ["projectDeploymentId"]
        }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetProjectDeploymentToolCallback(ProjectDeploymentFacade projectDeploymentFacade) {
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
            GetProjectDeploymentInput input = JsonUtils.read(toolInput, GetProjectDeploymentInput.class);

            Long projectDeploymentId = input.projectDeploymentId();

            if (projectDeploymentId == null) {
                return ToolErrors.toolError("projectDeploymentId is required");
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findWorkspaceError(
                projectDeploymentFacade, toolContext, projectDeploymentId);

            if (workspaceError != null) {
                return ToolErrors.toolError(workspaceError);
            }

            List<ProjectDeploymentWorkflowSettingsDTO> workflows =
                projectDeploymentFacade.getProjectDeploymentWorkflowSettings(projectDeploymentId);
            ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(
                projectDeploymentId);

            return JsonUtils.write(
                new GetProjectDeploymentOutput(
                    projectDeploymentId, projectDeploymentDTO.name(), projectDeploymentDTO.projectId(),
                    projectDeploymentDTO.projectVersion(), projectDeploymentDTO.environment(),
                    projectDeploymentDTO.enabled(), workflows));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(GetProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }

    public record GetProjectDeploymentInput(@Nullable Long projectDeploymentId) {
    }

    @SuppressFBWarnings("EI")
    public record GetProjectDeploymentOutput(
        long projectDeploymentId, @Nullable String name, long projectId, int projectVersion,
        @Nullable Environment environment, boolean enabled, List<ProjectDeploymentWorkflowSettingsDTO> workflows) {
    }
}
