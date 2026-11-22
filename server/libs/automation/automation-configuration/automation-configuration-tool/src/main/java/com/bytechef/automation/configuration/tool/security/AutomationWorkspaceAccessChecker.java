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

import com.bytechef.ai.agent.security.WorkspaceAccessChecker;
import com.bytechef.automation.configuration.service.PermissionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AutomationWorkspaceAccessChecker implements WorkspaceAccessChecker {

    private final ObjectProvider<PermissionService> permissionServiceProvider;

    @SuppressFBWarnings("EI")
    public AutomationWorkspaceAccessChecker(ObjectProvider<PermissionService> permissionServiceProvider) {
        this.permissionServiceProvider = permissionServiceProvider;
    }

    @Override
    public boolean hasWorkspaceRole(long workspaceId, String minimumRole) {
        PermissionService permissionService = permissionServiceProvider.getIfAvailable();

        return permissionService != null && permissionService.hasWorkspaceRole(workspaceId, minimumRole);
    }

    @Override
    public boolean hasWorkspaceScope(long workspaceId, String scope) {
        PermissionService permissionService = permissionServiceProvider.getIfAvailable();

        return permissionService != null && permissionService.hasWorkspaceScope(workspaceId, scope);
    }
}
