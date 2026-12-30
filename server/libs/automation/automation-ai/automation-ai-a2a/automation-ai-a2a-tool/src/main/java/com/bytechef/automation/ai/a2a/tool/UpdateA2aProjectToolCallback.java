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
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolSupport.A2aProjectSummary;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class UpdateA2aProjectToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "updateA2aProject";

    private static final String DESCRIPTION = """
        Replace the set of workflows an attached project exposes as skills on an A2A server. Supply a2aServerId,
        a2aProjectId (from getA2aServer) and the COMPLETE list of workflowIds that should remain or become
        skills: workflows you add become new skills, workflows you leave out are removed as skills together with
        their skill name and description. Read the current skills with getA2aServer first and keep the ones the
        user did not ask to remove. To detach the whole project use deleteA2aProject. Returns the project with its
        skills after the update.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"},
                "a2aProjectId": {"type": "integer", "description": "Numeric A2A project id from getA2aServer"},
                "workflowIds": {
                    "type": "array", "items": {"type": "string"},
                    "description": "Every workflow id that should be a skill after the update"
                }
            },
            "required": ["a2aServerId", "a2aProjectId", "workflowIds"]
        }""";

    private final A2aProjectFacade a2aProjectFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateA2aProjectToolCallback(
        A2aProjectFacade a2aProjectFacade, A2aServerToolSupport a2aServerToolSupport,
        ProjectDeploymentFacade projectDeploymentFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aProjectFacade = a2aProjectFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    protected A2aProjectSummary execute(String toolInput, long workspaceId) {
        UpdateA2aProjectInput input = JsonUtils.read(toolInput, UpdateA2aProjectInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");
        long a2aProjectId = requireId(input.a2aProjectId(), "a2aProjectId");
        List<String> workflowIds = input.workflowIds();

        if (workflowIds == null || workflowIds.isEmpty()) {
            throw new IllegalArgumentException(
                "workflowIds must list at least one workflow; use deleteA2aProject to detach the project");
        }

        A2aServer a2aServer = a2aServerToolSupport.getWorkspaceA2aServer(workspaceId, a2aServerId);
        A2aProject a2aProject = a2aServerToolSupport.getWorkspaceA2aProject(workspaceId, a2aServerId, a2aProjectId);

        Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
            a2aProject.getProjectDeploymentId(), a2aServer.getEnvironment());

        if (approvalLockReasonOptional.isPresent()) {
            throw new IllegalArgumentException(approvalLockReasonOptional.get());
        }

        a2aProject = a2aProjectFacade.updateA2aProject(a2aProjectId, workflowIds);

        return a2aServerToolSupport.toA2aProjectSummary(a2aProject);
    }

    @SuppressFBWarnings("EI")
    public record UpdateA2aProjectInput(
        @Nullable Long a2aServerId, @Nullable Long a2aProjectId, @Nullable List<String> workflowIds) {
    }
}
