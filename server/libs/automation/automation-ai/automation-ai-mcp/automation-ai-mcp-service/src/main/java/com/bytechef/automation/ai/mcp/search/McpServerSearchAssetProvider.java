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

import com.bytechef.automation.ai.mcp.domain.WorkspaceMcpServer;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.platform.mcp.service.McpServerService;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class McpServerSearchAssetProvider implements SearchAssetProvider {

    private final McpServerService mcpServerService;
    private final WorkspaceMcpServerService workspaceMcpServerService;

    McpServerSearchAssetProvider(
        McpServerService mcpServerService, WorkspaceMcpServerService workspaceMcpServerService) {

        this.mcpServerService = mcpServerService;
        this.workspaceMcpServerService = workspaceMcpServerService;
    }

    @Override
    public List<McpServerSearchResult> search(String query, int limit, Set<Long> workspaceIds) {
        return search(query, limit, workspaceIds, null);
    }

    @Override
    public List<McpServerSearchResult> search(
        String query, int limit, Set<Long> workspaceIds, @Nullable Long environmentId) {

        String queryLower = query.toLowerCase(Locale.ROOT);

        return workspaceIds.stream()
            .flatMap(workspaceId -> workspaceMcpServerService.getWorkspaceMcpServers(workspaceId)
                .stream())
            .map(WorkspaceMcpServer::getMcpServerId)
            .distinct()
            .map(mcpServerService::getMcpServer)
            .filter(mcpServer -> environmentId == null || mcpServer.getEnvironmentId() == environmentId)
            .filter(mcpServer -> containsIgnoreCase(mcpServer.getName(), queryLower))
            .limit(limit)
            .map(mcpServer -> new McpServerSearchResult(mcpServer.getId(), mcpServer.getName()))
            .toList();
    }

    @Override
    public SearchAssetType getAssetType() {
        return SearchAssetType.MCP_SERVER;
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }
}
