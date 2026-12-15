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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DataSyncMcpContributorConfigurationTest {

    private static final Set<String> WORKSPACE_SCOPED_TOOL_NAMES = Set.of("createDataSync", "listDataSyncs");

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @Test
    void testServesEveryToolAndScopesOnlyListAndCreateToAWorkspace() {
        Map<String, ToolCallback> toolCallbacks = toolCallbacks();

        assertThat(toolCallbacks).containsOnlyKeys(
            DataSyncMcpContributorConfiguration.DATA_SYNC_TOOL_NAMES.toArray(String[]::new));

        for (ToolCallback toolCallback : toolCallbacks.values()) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            boolean workspaceScoped = toolDefinition.inputSchema()
                .contains("\"workspaceId\"");

            assertThat(workspaceScoped).as(toolDefinition.name())
                .isEqualTo(WORKSPACE_SCOPED_TOOL_NAMES.contains(toolDefinition.name()));
        }
    }

    @Test
    void testListsTheDataSyncsOfTheGivenWorkspace() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(7L, "Workspace")));

        String result = toolCallbacks().get("listDataSyncs")
            .call("{\"workspaceId\": 7, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("[]");

        verify(dataSyncFacade).getDataSyncs(7L);
    }

    @Test
    void testInstructionsNeedEveryToolAndNameTheConnectionToolOnlyWhenServed() {
        Set<String> toolNames = new HashSet<>(DataSyncMcpContributorConfiguration.DATA_SYNC_TOOL_NAMES);

        McpServerToolCallbackContributor contributor = contributor();

        assertThat(contributor.getInstructions(toolNames)).singleElement()
            .asString()
            .contains("deletes the mapping", "listDataSyncFields")
            .doesNotContain("listConnections");

        toolNames.add("listConnections");

        assertThat(contributor.getInstructions(toolNames)).singleElement()
            .asString()
            .contains("listConnections");

        assertThat(contributor.getInstructions(toolNames)).singleElement()
            .asString()
            .contains("Change Project Version")
            .doesNotContain("updateProjectDeploymentWorkflow");

        toolNames.addAll(
            Set.of(
                "createProjectDeployment", "getProjectDeployment", "rollbackProjectDeployment",
                "toggleProjectDeployment", "updateProjectDeploymentWorkflow"));

        assertThat(contributor.getInstructions(toolNames)).singleElement()
            .asString()
            .contains(
                "listConnections", "updateProjectDeploymentWorkflow", "rollbackProjectDeployment", "workspaceId",
                "switched on when nothing is missing")
            .doesNotContain("Change Project Version", "without connections");

        toolNames.remove("setDataSyncMapping");

        assertThat(contributor.getInstructions(toolNames)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testServesNothingWithoutTheDataSyncModules() {
        McpServerToolCallbackContributor contributor = new DataSyncMcpContributorConfiguration()
            .dataSyncMcpContributor(mock(ObjectProvider.class), workspaceFacade);

        assertThat(contributor.getToolCallbacks()).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private McpServerToolCallbackContributor contributor() {
        ObjectProvider<DataSyncToolCallbacksFactory> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(
            new DataSyncToolCallbacksFactory(
                mock(ClusterElementDefinitionService.class), mock(ComponentDefinitionService.class), dataSyncFacade,
                mock(TriggerScheduler.class)));

        return new DataSyncMcpContributorConfiguration().dataSyncMcpContributor(provider, workspaceFacade);
    }

    private Map<String, ToolCallback> toolCallbacks() {
        McpServerToolCallbackContributor contributor = contributor();

        return contributor.getToolCallbacks()
            .stream()
            .collect(Collectors.toMap(
                toolCallback -> toolCallback.getToolDefinition()
                    .name(),
                Function.identity()));
    }
}
