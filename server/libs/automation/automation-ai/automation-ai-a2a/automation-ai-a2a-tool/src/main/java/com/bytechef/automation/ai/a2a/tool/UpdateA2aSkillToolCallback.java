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

package com.bytechef.automation.ai.a2a.tool;

import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aProjectWorkflow;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectWorkflowFacade;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aSkillSummary;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class UpdateA2aSkillToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "updateA2aSkill";

    private static final String DESCRIPTION = """
        Update one skill of an A2A server: enable or disable it, or set the name and description calling agents
        see in the server's agent card. Supply a2aServerId, a2aProjectWorkflowId (from getA2aServer) and at least
        one of enabled, skillName or skillDescription; fields you omit stay unchanged. An empty skillName or
        skillDescription clears it so the skill falls back to the workflow's own label or description. Returns the
        skill after the update.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"},
                "a2aProjectWorkflowId": {
                    "type": "integer", "description": "Numeric skill id (a2aProjectWorkflowId) from getA2aServer"
                },
                "enabled": {"type": "boolean", "description": "Whether calling agents can use the skill (optional)"},
                "skillName": {"type": "string", "description": "Skill name shown to calling agents (optional)"},
                "skillDescription": {
                    "type": "string", "description": "Skill description shown to calling agents (optional)"
                }
            },
            "required": ["a2aServerId", "a2aProjectWorkflowId"]
        }""";

    private final A2aProjectWorkflowFacade a2aProjectWorkflowFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateA2aSkillToolCallback(
        A2aProjectWorkflowFacade a2aProjectWorkflowFacade, A2aServerToolSupport a2aServerToolSupport,
        ProjectDeploymentFacade projectDeploymentFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aProjectWorkflowFacade = a2aProjectWorkflowFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    protected A2aSkillSummary execute(String toolInput, long workspaceId) {
        UpdateA2aSkillInput input = JsonUtils.read(toolInput, UpdateA2aSkillInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");
        long a2aProjectWorkflowId = requireId(input.a2aProjectWorkflowId(), "a2aProjectWorkflowId");
        Boolean enabled = input.enabled();
        String skillName = input.skillName();
        String skillDescription = input.skillDescription();

        if (enabled == null && skillName == null && skillDescription == null) {
            throw new IllegalArgumentException(
                "Supply at least one of enabled, skillName or skillDescription to update");
        }

        A2aProjectWorkflow a2aProjectWorkflow = a2aServerToolSupport.getWorkspaceA2aProjectWorkflow(
            workspaceId, a2aServerId, a2aProjectWorkflowId);

        Integer projectVersion = null;

        if (Boolean.TRUE.equals(enabled)) {
            A2aServer a2aServer = a2aServerToolSupport.getWorkspaceA2aServer(workspaceId, a2aServerId);
            A2aProject a2aProject = a2aServerToolSupport.getWorkspaceA2aProject(
                workspaceId, a2aServerId, a2aProjectWorkflow.getA2aProjectId());

            ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
                a2aProject.getProjectDeploymentId());

            projectVersion = projectDeployment.projectVersion();

            Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                projectDeployment.projectId(), a2aServer.getEnvironment(), projectVersion);

            if (approvalLockReasonOptional.isPresent()) {
                throw new IllegalArgumentException(approvalLockReasonOptional.get());
            }
        }

        if (projectVersion != null) {
            a2aProjectWorkflow = a2aProjectWorkflowFacade.updateA2aProjectWorkflowEnabled(
                a2aProjectWorkflowId, true, projectVersion);
        } else if (enabled != null) {
            a2aProjectWorkflow = a2aProjectWorkflowFacade.updateA2aProjectWorkflowEnabled(
                a2aProjectWorkflowId, enabled);
        }

        if (skillName != null || skillDescription != null) {
            a2aProjectWorkflow = a2aProjectWorkflowFacade.updateA2aProjectWorkflowSkill(
                a2aProjectWorkflowId, skillName, skillDescription);
        }

        return a2aServerToolSupport.toA2aSkillSummary(a2aProjectWorkflow);
    }

    public record UpdateA2aSkillInput(
        @Nullable Long a2aServerId, @Nullable Long a2aProjectWorkflowId, @Nullable Boolean enabled,
        @Nullable String skillName, @Nullable String skillDescription) {
    }
}
