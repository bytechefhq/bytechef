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

import com.bytechef.automation.ai.a2a.facade.A2aProjectFacade;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class ListA2aEligibleWorkflowsToolCallback extends AbstractA2aServerToolCallback {

    static final String TOOL_NAME = "listA2aEligibleWorkflows";

    private static final String DESCRIPTION = """
        List the workflows of a published project version that can be exposed as A2A skills: only workflows
        started by a New Workflow Call trigger whose required inputs an A2A message can fill qualify. Supply
        projectId and projectVersion from listA2aEligibleProjects. Returns a JSON array of {workflowId, label};
        pass the workflowId values to createA2aProject or updateA2aProject.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "projectId": {"type": "integer", "description": "Numeric project id from listA2aEligibleProjects"},
                "projectVersion": {"type": "integer", "description": "A published version of the project"}
            },
            "required": ["projectId", "projectVersion"]
        }""";

    private final A2aProjectFacade a2aProjectFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListA2aEligibleWorkflowsToolCallback(
        A2aProjectFacade a2aProjectFacade, A2aServerToolSupport a2aServerToolSupport) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, a2aServerToolSupport);

        this.a2aProjectFacade = a2aProjectFacade;
    }

    @Override
    protected List<EligibleWorkflow> execute(String toolInput, long workspaceId) {
        ListA2aEligibleWorkflowsInput input = JsonUtils.read(toolInput, ListA2aEligibleWorkflowsInput.class);

        long projectId = requireId(input.projectId(), "projectId");
        Integer projectVersion = input.projectVersion();

        if (projectVersion == null) {
            throw new IllegalArgumentException("projectVersion is required");
        }

        a2aServerToolSupport.getWorkspaceProject(workspaceId, projectId);

        List<ProjectWorkflow> projectWorkflows = a2aProjectFacade.getA2aEligibleProjectVersionWorkflows(
            projectId, projectVersion);

        List<EligibleWorkflow> eligibleWorkflows = new ArrayList<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflows) {
            String workflowId = projectWorkflow.getWorkflowId();

            eligibleWorkflows.add(new EligibleWorkflow(workflowId, a2aServerToolSupport.getWorkflowLabel(workflowId)));
        }

        return eligibleWorkflows;
    }

    public record ListA2aEligibleWorkflowsInput(@Nullable Long projectId, @Nullable Integer projectVersion) {
    }

    public record EligibleWorkflow(String workflowId, @Nullable String label) {
    }
}
