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

package com.bytechef.automation.ai.mcp.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.domain.WorkspaceMcpServer;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpServerSearchAssetProviderTest {

    private final McpServerService mcpServerService = mock(McpServerService.class);
    private final WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);
    private final McpServerSearchAssetProvider mcpServerSearchAssetProvider = new McpServerSearchAssetProvider(
        mcpServerService, workspaceMcpServerService);

    @BeforeEach
    void beforeEach() {
        List<WorkspaceMcpServer> firstWorkspaceMcpServers = List.of(
            createWorkspaceMcpServer(1L), createWorkspaceMcpServer(2L), createWorkspaceMcpServer(3L));
        List<WorkspaceMcpServer> secondWorkspaceMcpServers = List.of(createWorkspaceMcpServer(1L));

        when(workspaceMcpServerService.getWorkspaceMcpServers(10L)).thenReturn(firstWorkspaceMcpServers);
        when(workspaceMcpServerService.getWorkspaceMcpServers(11L)).thenReturn(secondWorkspaceMcpServers);

        McpServer developmentMcpServer = createMcpServer(1L, "Tools development", 0L);
        McpServer productionMcpServer = createMcpServer(2L, "Tools production", 2L);
        McpServer unnamedMcpServer = createMcpServer(3L, null, 2L);

        when(mcpServerService.getMcpServer(1L)).thenReturn(developmentMcpServer);
        when(mcpServerService.getMcpServer(2L)).thenReturn(productionMcpServer);
        when(mcpServerService.getMcpServer(3L)).thenReturn(unnamedMcpServer);
    }

    @Test
    void testReturnsEachMatchingServerOnceWithoutEnvironment() {
        List<McpServerSearchResult> results = mcpServerSearchAssetProvider.search("tools", 10, Set.of(10L, 11L));

        assertThat(results).extracting(McpServerSearchResult::id)
            .containsExactlyInAnyOrder(1L, 2L);
        assertThat(results).extracting(McpServerSearchResult::description)
            .containsOnlyNulls();
    }

    @Test
    void testReturnsOnlyServersOfTheEnvironment() {
        List<McpServerSearchResult> results = mcpServerSearchAssetProvider.search("tools", 10, Set.of(10L), 2L);

        assertThat(results).extracting(McpServerSearchResult::id)
            .containsExactly(2L);
        assertThat(results).extracting(McpServerSearchResult::type)
            .containsOnly(SearchAssetType.MCP_SERVER);
    }

    @Test
    void testDeclaresTheMcpServerType() {
        assertThat(mcpServerSearchAssetProvider.getAssetType()).isEqualTo(SearchAssetType.MCP_SERVER);
    }

    private static McpServer createMcpServer(long id, String name, long environmentId) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getEnvironmentId()).thenReturn(environmentId);
        when(mcpServer.getId()).thenReturn(id);
        when(mcpServer.getName()).thenReturn(name);

        return mcpServer;
    }

    private static WorkspaceMcpServer createWorkspaceMcpServer(long mcpServerId) {
        WorkspaceMcpServer workspaceMcpServer = mock(WorkspaceMcpServer.class);

        when(workspaceMcpServer.getMcpServerId()).thenReturn(mcpServerId);

        return workspaceMcpServer;
    }
}
