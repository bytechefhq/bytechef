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

package com.bytechef.platform.workflow.validator;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Supplies the connections a deployment binds to a workflow node, so that validating a deployed workflow does not
 * report a connection the deployment provides as missing.
 *
 * @author Ivica Cardic
 */
public interface WorkflowDeploymentConnectionResolver {

    List<WorkflowNodeConnection> getWorkflowNodeConnections(
        String workflowId, String workflowNodeName, long environmentId);

    /**
     * @param connectionId the bound connection, or null when each end user supplies their own, in which case no single
     *                     credential decides whether the workflow is valid
     */
    record WorkflowNodeConnection(@Nullable Long connectionId, String workflowConnectionKey) {
    }
}
