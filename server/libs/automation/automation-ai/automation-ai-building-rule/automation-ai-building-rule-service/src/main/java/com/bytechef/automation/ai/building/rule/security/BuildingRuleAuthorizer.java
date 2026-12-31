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

package com.bytechef.automation.ai.building.rule.security;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class BuildingRuleAuthorizer {

    private static final String PROJECT_SCOPE = "PROJECT_SETTINGS";
    private static final String WORKSPACE_ROLE = "ADMIN";

    private final BuildingRuleService buildingRuleService;
    private final PermissionService permissionService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public BuildingRuleAuthorizer(
        BuildingRuleService buildingRuleService, PermissionService permissionService, UserService userService) {

        this.buildingRuleService = buildingRuleService;
        this.permissionService = permissionService;
        this.userService = userService;
    }

    public boolean canCreate(BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId) {
        if (!isPlatformUser()) {
            return false;
        }

        return switch (scope) {
            case USER -> fetchCurrentUserId() != null;
            case PROJECT -> projectId != null
                && permissionService.hasWorkspaceScopeForProject(projectId, PROJECT_SCOPE);
            case WORKSPACE -> workspaceId != null && permissionService.hasWorkspaceRole(workspaceId, WORKSPACE_ROLE);
            case ORGANIZATION -> permissionService.isTenantAdmin();
        };
    }

    public boolean canEdit(long id) {
        return buildingRuleService.fetchBuildingRule(id)
            .map(this::canEdit)
            .orElse(false);
    }

    public boolean isPlatformUser() {
        return !NonPlatformUserAuthentication.isCurrent();
    }

    private boolean canEdit(BuildingRule buildingRule) {
        BuildingRule.Scope scope = buildingRule.getScope();

        if (scope == BuildingRule.Scope.USER && !Objects.equals(buildingRule.getUserId(), fetchCurrentUserId())) {
            return false;
        }

        return canCreate(scope, buildingRule.getWorkspaceId(), buildingRule.getProjectId());
    }

    private @Nullable Long fetchCurrentUserId() {
        return userService.fetchCurrentUser()
            .map(User::getId)
            .orElse(null);
    }
}
