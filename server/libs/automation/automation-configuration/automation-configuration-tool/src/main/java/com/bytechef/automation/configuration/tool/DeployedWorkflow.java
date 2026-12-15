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

import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.InitialProjectDeploymentWorkflow;
import java.util.List;

/**
 * A workflow of a new deployment as the deployment tools report it to the model.
 *
 * @author Ivica Cardic
 */
public record DeployedWorkflow(String workflow, boolean enabled, List<String> missing) {

    public DeployedWorkflow {
        missing = List.copyOf(missing);
    }

    static List<DeployedWorkflow> of(List<InitialProjectDeploymentWorkflow> initialProjectDeploymentWorkflows) {
        return initialProjectDeploymentWorkflows.stream()
            .map(DeployedWorkflow::of)
            .toList();
    }

    private static DeployedWorkflow of(InitialProjectDeploymentWorkflow initialProjectDeploymentWorkflow) {
        ProjectDeploymentWorkflowDTO projectDeploymentWorkflow =
            initialProjectDeploymentWorkflow.projectDeploymentWorkflow();

        return new DeployedWorkflow(
            initialProjectDeploymentWorkflow.workflowLabel(), projectDeploymentWorkflow.enabled(),
            initialProjectDeploymentWorkflow.missingSettings());
    }
}
