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

package com.bytechef.automation.configuration.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.annotation.ConditionalOnCEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCEVersion
public class PermissionFacadeImpl implements PermissionFacade {

    private final PermissionService permissionService;

    @SuppressFBWarnings("EI")
    public PermissionFacadeImpl(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Override
    public Set<String> getMyEmbeddedScopes(@Nullable Environment environment) {
        return permissionService.getMyEmbeddedScopes(environment);
    }

    @Override
    public String getMyWorkspaceRole(long workspaceId) {
        return permissionService.getMyWorkspaceRole(workspaceId);
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId) {
        return permissionService.getMyWorkspaceScopes(workspaceId);
    }

    @Override
    public Set<String> getMyWorkspaceScopes(long workspaceId, Environment environment) {
        return permissionService.getMyWorkspaceScopes(workspaceId, environment);
    }
}
