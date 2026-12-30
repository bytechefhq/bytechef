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

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.automation.configuration.tool.RollbackProjectDeploymentToolCallback.AddedWorkflowOutput;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
final class AddedWorkflowOutputs {

    private static final Logger log = LoggerFactory.getLogger(AddedWorkflowOutputs.class);

    private AddedWorkflowOutputs() {
    }

    static AddedWorkflowOutput enable(
        WorkflowEnabler workflowEnabler, long projectDeploymentId, int projectVersion, AddedWorkflow addedWorkflow) {

        String workflowId = addedWorkflow.workflowId();
        List<String> missing = addedWorkflow.missing();

        if (!missing.isEmpty()) {
            return new AddedWorkflowOutput(workflowId, addedWorkflow.workflow(), false, missing, null);
        }

        try {
            workflowEnabler.enable(projectDeploymentId, workflowId, projectVersion);

            return new AddedWorkflowOutput(workflowId, addedWorkflow.workflow(), true, missing, null);
        } catch (RuntimeException exception) {
            log.warn(
                "Unable to enable workflow id={} in project deployment id={}", workflowId, projectDeploymentId,
                exception);

            return new AddedWorkflowOutput(
                workflowId, addedWorkflow.workflow(), false, missing, EnableFailures.getReason(exception));
        }
    }

    @FunctionalInterface
    interface WorkflowEnabler {

        void enable(long projectDeploymentId, String workflowId, int projectVersion);
    }
}
