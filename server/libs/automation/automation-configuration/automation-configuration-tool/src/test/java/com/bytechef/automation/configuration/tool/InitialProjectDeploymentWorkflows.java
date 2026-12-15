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
import java.util.Map;

/**
 * @author Ivica Cardic
 */
final class InitialProjectDeploymentWorkflows {

    private InitialProjectDeploymentWorkflows() {
    }

    static InitialProjectDeploymentWorkflow ready(String workflowLabel) {
        return new InitialProjectDeploymentWorkflow(
            projectDeploymentWorkflow(workflowLabel, true), workflowLabel, List.of());
    }

    static InitialProjectDeploymentWorkflow incomplete(String workflowLabel, String missingSetting) {
        return new InitialProjectDeploymentWorkflow(
            projectDeploymentWorkflow(workflowLabel, false), workflowLabel, List.of(missingSetting));
    }

    static ProjectDeploymentWorkflowDTO projectDeploymentWorkflow(String workflowId, boolean enabled) {
        return new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), enabled, null, null, null, null, null, null, null, null, 0, workflowId,
            workflowId);
    }
}
