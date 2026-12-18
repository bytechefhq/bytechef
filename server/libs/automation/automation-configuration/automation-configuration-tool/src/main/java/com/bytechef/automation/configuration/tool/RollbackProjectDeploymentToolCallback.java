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
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.commons.util.JsonUtils;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.NoSuchElementException;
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
public class RollbackProjectDeploymentToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(RollbackProjectDeploymentToolCallback.class);

    static final String TOOL_NAME = "rollbackProjectDeployment";

    private static final String DESCRIPTION = """
        Re-point an existing project deployment at a different (typically older) PUBLISHED project version.
        Supply projectDeploymentId (numeric, from listWorkflows or the project deployments view) and the
        target projectVersion. Returns {projectDeploymentId, projectVersion, previousProjectVersion,
        addedWorkflows} on success. Use this to roll a deployment back to a known-good version after a
        regression, or to roll forward to a newer published version. The deployment's enabled state,
        environment, and per-workflow connections are preserved across the version change. addedWorkflows
        lists the workflows that are in the target version but not in the previous one, as {workflowId,
        workflow, enabled, missing, enableError}. Each gets the connections selected in the project draft for
        the deployment's environment and is switched on when nothing is missing. One with enabled false stays
        switched off: missing says what it still needs, enableError why it could not be switched on. Set it up
        and enable it with updateProjectDeploymentWorkflow.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectDeploymentId": {"type": "integer", "description": "Numeric project deployment id"},
                "projectVersion": {"type": "integer", "description": "Target PUBLISHED project version"}
            },
            "required": ["projectDeploymentId", "projectVersion"]
        }""";

    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public RollbackProjectDeploymentToolCallback(ProjectDeploymentFacade projectDeploymentFacade) {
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
            RollbackProjectDeploymentInput input = JsonUtils.read(
                toolInput, RollbackProjectDeploymentInput.class);

            if (input.projectDeploymentId() == null || input.projectDeploymentId()
                .isBlank()) {
                return toolError("projectDeploymentId is required");
            }

            if (input.projectVersion() == null) {
                return toolError("projectVersion is required");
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

            ProjectDeploymentDTO existing;

            try {
                existing = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);
            } catch (NoSuchElementException exception) {
                return toolError("Project deployment " + projectDeploymentId + " not found");
            }

            int previousProjectVersion = existing.projectVersion();

            if (previousProjectVersion == input.projectVersion()) {
                return toolError(
                    "Deployment is already on projectVersion=" + previousProjectVersion + " — nothing to roll back");
            }

            List<AddedWorkflow> addedWorkflows;

            try {
                addedWorkflows = projectDeploymentFacade.changeProjectDeploymentVersion(
                    projectDeploymentId, input.projectVersion());
            } catch (NoSuchElementException exception) {
                return toolError(
                    "Project deployment " + projectDeploymentId
                        + " could not be rolled back — one of its workflows no longer exists");
            }

            List<AddedWorkflowOutput> addedWorkflowOutputs = addedWorkflows.stream()
                .map(addedWorkflow -> enableAddedWorkflow(projectDeploymentId, addedWorkflow))
                .toList();

            return writeResult(
                new RollbackProjectDeploymentOutput(
                    projectDeploymentId, input.projectVersion(), previousProjectVersion, addedWorkflowOutputs));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(RollbackProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }

    private AddedWorkflowOutput enableAddedWorkflow(long projectDeploymentId, AddedWorkflow addedWorkflow) {
        String workflowId = addedWorkflow.workflowId();
        List<String> missing = addedWorkflow.missing();

        if (!missing.isEmpty()) {
            return new AddedWorkflowOutput(workflowId, addedWorkflow.workflow(), false, missing, null);
        }

        try {
            projectDeploymentFacade.enableProjectDeploymentWorkflow(projectDeploymentId, workflowId, true);

            return new AddedWorkflowOutput(workflowId, addedWorkflow.workflow(), true, missing, null);
        } catch (RuntimeException exception) {
            log.warn(
                "Unable to enable workflow id={} in project deployment id={}", workflowId, projectDeploymentId,
                exception);

            return new AddedWorkflowOutput(
                workflowId, addedWorkflow.workflow(), false, missing, EnableFailures.getReason(exception));
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record RollbackProjectDeploymentInput(String projectDeploymentId, Integer projectVersion) {
    }

    public record RollbackProjectDeploymentOutput(
        long projectDeploymentId, int projectVersion, int previousProjectVersion,
        List<AddedWorkflowOutput> addedWorkflows) {

        public RollbackProjectDeploymentOutput {
            addedWorkflows = List.copyOf(addedWorkflows);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AddedWorkflowOutput(
        String workflowId, String workflow, boolean enabled, List<String> missing, @Nullable String enableError) {

        public AddedWorkflowOutput {
            missing = List.copyOf(missing);
        }
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(RollbackProjectDeploymentToolCallback.class, TOOL_NAME, exception);
        }
    }
}
