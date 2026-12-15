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

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public class DeploymentToolCallbacksFactory {

    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DeploymentToolCallbacksFactory(
        ProjectDeploymentFacade projectDeploymentFacade, ProjectFacade projectFacade,
        ProjectWorkflowService projectWorkflowService) {

        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
        this.projectWorkflowService = projectWorkflowService;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListProjectDeploymentsToolCallback(projectDeploymentFacade));
        toolCallbacks.add(new GetProjectDeploymentToolCallback(projectDeploymentFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(new CreateProjectDeploymentToolCallback(projectDeploymentFacade, projectFacade));
        toolCallbacks.add(new UpdateProjectDeploymentToolCallback(projectDeploymentFacade));
        toolCallbacks.add(new DeleteProjectDeploymentToolCallback(projectDeploymentFacade));
        toolCallbacks.add(new RollbackProjectDeploymentToolCallback(projectDeploymentFacade, projectWorkflowService));
        toolCallbacks.add(new ToggleProjectDeploymentToolCallback(projectDeploymentFacade));
        toolCallbacks.add(new UpdateProjectDeploymentWorkflowToolCallback(projectDeploymentFacade));
        toolCallbacks.add(new PromoteWorkflowToolCallback(projectDeploymentFacade));

        return toolCallbacks;
    }
}
