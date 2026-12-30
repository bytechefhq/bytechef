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
public class CreateA2aProjectToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "createA2aProject";

    private static final String DESCRIPTION = """
        Attach a published project version to an A2A server and expose the selected workflows as skills. Supply
        a2aServerId, projectId and projectVersion (from listA2aEligibleProjects) and workflowIds (from
        listA2aEligibleWorkflows). A project can be attached to a server only once; to change the exposed
        workflows of an attached project use updateA2aProject. Workflows that need connections are deployed with
        the connections configured on the project; if that fails, tell the user to finish the setup from the A2A
        server panel. Returns the attached project with its skills.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "a2aServerId": {"type": "integer", "description": "Numeric A2A server id"},
                "projectId": {"type": "integer", "description": "Numeric project id from listA2aEligibleProjects"},
                "projectVersion": {"type": "integer", "description": "A published version of the project"},
                "workflowIds": {
                    "type": "array", "items": {"type": "string"},
                    "description": "Workflow ids from listA2aEligibleWorkflows to expose as skills"
                }
            },
            "required": ["a2aServerId", "projectId", "projectVersion", "workflowIds"]
        }""";

    private final A2aProjectFacade a2aProjectFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateA2aProjectToolCallback(
        A2aProjectFacade a2aProjectFacade, A2aServerToolSupport a2aServerToolSupport,
        ProjectDeploymentFacade projectDeploymentFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aProjectFacade = a2aProjectFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
    }

    @Override
    protected A2aProjectSummary execute(String toolInput, long workspaceId) {
        CreateA2aProjectInput input = JsonUtils.read(toolInput, CreateA2aProjectInput.class);

        long a2aServerId = requireId(input.a2aServerId(), "a2aServerId");
        long projectId = requireId(input.projectId(), "projectId");
        Integer projectVersion = input.projectVersion();

        if (projectVersion == null) {
            throw new IllegalArgumentException("projectVersion is required");
        }

        List<String> workflowIds = input.workflowIds();

        if (workflowIds == null || workflowIds.isEmpty()) {
            throw new IllegalArgumentException("workflowIds must list at least one workflow");
        }

        A2aServer a2aServer = a2aServerToolSupport.getWorkspaceA2aServer(workspaceId, a2aServerId);

        a2aServerToolSupport.getWorkspaceProject(workspaceId, projectId);

        Optional<String> approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
            projectId, a2aServer.getEnvironment(), projectVersion);

        if (approvalLockReasonOptional.isPresent()) {
            throw new IllegalArgumentException(approvalLockReasonOptional.get());
        }

        A2aProject a2aProject = a2aProjectFacade.createA2aProject(
            a2aServerId, projectId, projectVersion, workflowIds);

        return a2aServerToolSupport.toA2aProjectSummary(a2aProject);
    }

    @SuppressFBWarnings("EI")
    public record CreateA2aProjectInput(
        @Nullable Long a2aServerId, @Nullable Long projectId, @Nullable Integer projectVersion,
        @Nullable List<String> workflowIds) {
    }
}
