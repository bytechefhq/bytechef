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

package com.bytechef.automation.datasync.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class DataSyncMcpContributorConfiguration {

    static final List<String> DATA_SYNC_TOOL_NAMES = List.of(
        "listDataSyncs", "getDataSync", "searchDataSyncOperations", "listDataSyncFields", "createDataSync",
        "updateDataSync", "deleteDataSync", "setDataSyncElement", "updateDataSyncElement", "setDataSyncMapping",
        "setDataSyncTrigger", "runDataSyncDeployment");

    private static final String DATA_SYNC_INSTRUCTIONS = ToolInstructionsUtils.read("instructions_data_sync_mcp.txt");

    private static final String DEPLOYMENT_INSTRUCTIONS =
        " To put it live, use createProjectDeployment, then toggleProjectDeployment to enable the deployment. The Data "
            +
            "Sync gets the connections selected for that environment and is switched on when nothing is missing. " +
            "Otherwise missing in the result says what it needs: use getProjectDeployment for the ids and " +
            "updateProjectDeploymentWorkflow to set the connections and switch it on. Pass the workspaceId and the environment of the deployment to every tool that takes them. "
            +
            "To bring a later change to an existing deployment, publish the project and move the deployment to the " +
            "new version with rollbackProjectDeployment.";

    private static final String DEPLOYMENTS_PAGE_INSTRUCTIONS =
        " To put it live, ask the user to open the Deployments page, choose Change Project Version, and in the " +
            "Workflows step switch the Data Sync on, then set its connections. To bring a later change to an " +
            "existing deployment, ask the user to pick the new version there.";

    private static final Set<String> DEPLOYMENT_TOOL_NAMES = Set.of(
        "createProjectDeployment", "getProjectDeployment", "rollbackProjectDeployment", "toggleProjectDeployment",
        "updateProjectDeploymentWorkflow");

    private static final Set<String> WORKSPACE_SCOPED_TOOL_NAMES = Set.of("createDataSync", "listDataSyncs");

    @Bean
    McpServerToolCallbackContributor dataSyncMcpContributor(
        ObjectProvider<DataSyncToolCallbacksFactory> dataSyncToolCallbacksFactoryProvider,
        WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.DATA_SYNCS;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory =
                    dataSyncToolCallbacksFactoryProvider.getIfAvailable();

                if (dataSyncToolCallbacksFactory == null) {
                    return List.of();
                }

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : dataSyncToolCallbacksFactory.writeToolCallbacks()) {
                    ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                    boolean workspaceScoped = WORKSPACE_SCOPED_TOOL_NAMES.contains(toolDefinition.name());

                    toolCallbacks.add(
                        workspaceScoped
                            ? new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade) : toolCallback);
                }

                return toolCallbacks;
            }

            @Override
            public boolean isDestructive(String toolName) {
                return "setDataSyncElement".equals(toolName);
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                if (!toolNames.containsAll(DATA_SYNC_TOOL_NAMES)) {
                    return List.of();
                }

                String instructions = DATA_SYNC_INSTRUCTIONS + ".";

                if (toolNames.contains("listConnections")) {
                    instructions = DATA_SYNC_INSTRUCTIONS + "; find the connectionId of a side with listConnections.";
                }

                instructions += toolNames.containsAll(DEPLOYMENT_TOOL_NAMES)
                    ? DEPLOYMENT_INSTRUCTIONS : DEPLOYMENTS_PAGE_INSTRUCTIONS;

                return List.of(instructions);
            }
        };
    }
}
