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

package com.bytechef.ai.mcp.server.security.web;

import com.bytechef.ai.mcp.server.spi.McpApiKeyWorkspaceResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public final class TestMcpApiKeyWorkspaceResolver implements McpApiKeyWorkspaceResolver {

    private final PermissionService permissionService;
    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public TestMcpApiKeyWorkspaceResolver(
        PermissionService permissionService, WorkspaceApiKeyService workspaceApiKeyService) {

        this.permissionService = permissionService;
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @Override
    public Optional<Long> fetchApiKeyWorkspaceId(long apiKeyId) {
        return workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKeyId);
    }

    @Override
    public boolean isCurrentUserWorkspaceMember(long workspaceId) {
        return permissionService.isCurrentUserWorkspaceMember(workspaceId);
    }
}
