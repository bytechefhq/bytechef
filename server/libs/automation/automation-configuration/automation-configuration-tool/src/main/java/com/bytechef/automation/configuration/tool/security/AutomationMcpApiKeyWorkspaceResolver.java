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

package com.bytechef.automation.configuration.tool.security;

import com.bytechef.ai.mcp.server.spi.McpApiKeyWorkspaceResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AutomationMcpApiKeyWorkspaceResolver implements McpApiKeyWorkspaceResolver {

    private final ObjectProvider<PermissionService> permissionServiceProvider;
    private final ObjectProvider<WorkspaceApiKeyService> workspaceApiKeyServiceProvider;

    @SuppressFBWarnings("EI")
    public AutomationMcpApiKeyWorkspaceResolver(
        ObjectProvider<PermissionService> permissionServiceProvider,
        ObjectProvider<WorkspaceApiKeyService> workspaceApiKeyServiceProvider) {

        this.permissionServiceProvider = permissionServiceProvider;
        this.workspaceApiKeyServiceProvider = workspaceApiKeyServiceProvider;
    }

    @Override
    public Optional<Long> fetchApiKeyWorkspaceId(long apiKeyId) {
        WorkspaceApiKeyService workspaceApiKeyService = workspaceApiKeyServiceProvider.getIfAvailable();

        if (workspaceApiKeyService == null) {
            return Optional.empty();
        }

        return workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKeyId);
    }

    @Override
    public boolean isCurrentUserWorkspaceMember(long workspaceId) {
        PermissionService permissionService = permissionServiceProvider.getIfAvailable();

        return permissionService != null && permissionService.isCurrentUserWorkspaceMember(workspaceId);
    }
}
