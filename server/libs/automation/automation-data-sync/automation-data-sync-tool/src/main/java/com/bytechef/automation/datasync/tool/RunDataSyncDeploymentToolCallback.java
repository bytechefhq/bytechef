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

package com.bytechef.automation.datasync.tool;

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireInput;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class RunDataSyncDeploymentToolCallback
    extends AbstractDataSyncToolCallback<RunDataSyncDeploymentToolCallback.RunDataSyncDeploymentInput> {

    static final String TOOL_NAME = "runDataSyncDeployment";

    private static final String DESCRIPTION = """
        Run a deployed Data Sync now. It moves real records into the destination of that deployment's environment,
        so confirm the Data Sync and the environment with the user first. Find the projectDeploymentId with
        listProjectDeployments and the Data Sync's projectId. The deployment and the Data Sync inside it must both
        be enabled. createProjectDeployment leaves the Data Sync without connections and switched off: ask the user
        to open the Deployments page, choose Change Project Version in the deployment's menu, keep the version, and
        in the Workflows step switch the Data Sync on, then set its connections. The run continues in the
        background: read its result later with getWorkflowExecution, passing the returned jobId as the execution
        id.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                "projectDeploymentId": {"type": "integer", "description": "Deployment id from listProjectDeployments"}
            },
            "required": ["dataSyncId", "projectDeploymentId"]
        }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    RunDataSyncDeploymentToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, RunDataSyncDeploymentInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(RunDataSyncDeploymentInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireInput(input.dataSyncId(), "dataSyncId");
        long projectDeploymentId = requireInput(input.projectDeploymentId(), "projectDeploymentId");

        long jobId = dataSyncFacade.runDataSyncDeployment(dataSyncId, projectDeploymentId);

        return Map.of(
            "started", true, "dataSyncId", dataSyncId, "projectDeploymentId", projectDeploymentId, "jobId", jobId);
    }

    record RunDataSyncDeploymentInput(@Nullable Long dataSyncId, @Nullable Long projectDeploymentId) {
    }
}
