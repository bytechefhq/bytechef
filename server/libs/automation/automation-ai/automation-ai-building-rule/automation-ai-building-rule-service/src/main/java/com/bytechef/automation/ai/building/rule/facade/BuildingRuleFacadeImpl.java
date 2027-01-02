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

package com.bytechef.automation.ai.building.rule.facade;

import com.bytechef.automation.ai.building.rule.audit.BuildingRuleAuditEvents;
import com.bytechef.automation.ai.building.rule.audit.BuildingRuleAuditMapper;
import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleProjectDTO;
import com.bytechef.automation.ai.building.rule.security.BuildingRuleAuthorizer;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleSettingsService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class BuildingRuleFacadeImpl implements BuildingRuleFacade {

    private final BuildingRuleAuthorizer buildingRuleAuthorizer;
    private final BuildingRuleService buildingRuleService;
    private final BuildingRuleSettingsService buildingRuleSettingsService;
    private final ProjectService projectService;
    private final UserService userService;

    @SuppressFBWarnings("EI")
    public BuildingRuleFacadeImpl(
        BuildingRuleAuthorizer buildingRuleAuthorizer, BuildingRuleService buildingRuleService,
        BuildingRuleSettingsService buildingRuleSettingsService, ProjectService projectService,
        UserService userService) {

        this.buildingRuleAuthorizer = buildingRuleAuthorizer;
        this.buildingRuleService = buildingRuleService;
        this.buildingRuleSettingsService = buildingRuleSettingsService;
        this.projectService = projectService;
        this.userService = userService;
    }

    @Override
    @Audited(event = BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, mapper = BuildingRuleAuditMapper.class)
    @PreAuthorize("@buildingRuleAuthorizer.canCreate(#scope, #workspaceId, #projectId)")
    public BuildingRule createBuildingRule(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text) {

        BuildingRule buildingRule = switch (scope) {
            case USER -> BuildingRule.ofUser(getCurrentUserId(), text);
            case PROJECT -> BuildingRule.ofProject(Objects.requireNonNull(projectId, "projectId"), text);
            case WORKSPACE -> BuildingRule.ofWorkspace(Objects.requireNonNull(workspaceId, "workspaceId"), text);
            case ORGANIZATION -> BuildingRule.ofOrganization(text);
        };

        return buildingRuleService.create(buildingRule);
    }

    @Override
    @Audited(event = BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, mapper = BuildingRuleAuditMapper.class)
    @PreAuthorize("@buildingRuleAuthorizer.canEdit(#id)")
    public void deleteBuildingRule(long id) {
        buildingRuleService.delete(id);
    }

    @Override
    @PreAuthorize("@buildingRuleAuthorizer.isPlatformUser() and hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    public List<BuildingRuleGroupDTO> getBuildingRuleGroups(long workspaceId, @Nullable Long projectId) {
        List<BuildingRuleGroupDTO> buildingRuleGroupDTOs = new ArrayList<>();

        buildingRuleGroupDTOs.add(
            toBuildingRuleGroupDTO(
                BuildingRule.Scope.ORGANIZATION, workspaceId, projectId,
                buildingRuleService.getOrganizationBuildingRules()));
        buildingRuleGroupDTOs.add(
            toBuildingRuleGroupDTO(
                BuildingRule.Scope.WORKSPACE, workspaceId, projectId,
                buildingRuleService.getWorkspaceBuildingRules(workspaceId)));

        if (projectId != null) {
            verifyProjectWorkspace(projectId, workspaceId);

            buildingRuleGroupDTOs.add(
                toBuildingRuleGroupDTO(
                    BuildingRule.Scope.PROJECT, workspaceId, projectId,
                    buildingRuleService.getProjectBuildingRules(projectId)));
        }

        buildingRuleGroupDTOs.add(
            toBuildingRuleGroupDTO(
                BuildingRule.Scope.USER, workspaceId, projectId, getCurrentUserBuildingRules()));

        return buildingRuleGroupDTOs;
    }

    @Override
    @PreAuthorize("@buildingRuleAuthorizer.isPlatformUser() and hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')")
    public List<BuildingRuleProjectDTO> getBuildingRuleProjects(long workspaceId) {
        List<Long> projectIds = buildingRuleService.getProjectIds();

        if (projectIds.isEmpty()) {
            return List.of();
        }

        return projectService.getProjects(projectIds)
            .stream()
            .filter(project -> Objects.equals(project.getWorkspaceId(), workspaceId))
            .map(project -> new BuildingRuleProjectDTO(project.getId(), project.getName()))
            .toList();
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public BuildingRuleGroupDTO getOrganizationBuildingRuleGroup() {
        return toBuildingRuleGroupDTO(
            BuildingRule.Scope.ORGANIZATION, null, null, buildingRuleService.getOrganizationBuildingRules());
    }

    @Override
    @PreAuthorize("@buildingRuleAuthorizer.isPlatformUser()")
    public BuildingRuleGroupDTO getUserBuildingRuleGroup() {
        return toBuildingRuleGroupDTO(BuildingRule.Scope.USER, null, null, getCurrentUserBuildingRules());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public boolean isSuggestionsEnabled() {
        return buildingRuleSettingsService.isSuggestionsEnabled();
    }

    @Override
    @Audited(event = BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, mapper = BuildingRuleAuditMapper.class)
    @PreAuthorize("@buildingRuleAuthorizer.canEdit(#id)")
    public BuildingRule updateBuildingRule(long id, String text) {
        return buildingRuleService.update(id, text);
    }

    @Override
    @Audited(
        event = BuildingRuleAuditEvents.BUILDING_RULE_SETTINGS_UPDATED,
        data = @AuditData(key = "suggestionsEnabled", value = "#suggestionsEnabled"))
    @PreAuthorize("isTenantAdmin()")
    public boolean updateSuggestionsEnabled(boolean suggestionsEnabled) {
        buildingRuleSettingsService.updateSuggestionsEnabled(suggestionsEnabled);

        return suggestionsEnabled;
    }

    private List<BuildingRule> getCurrentUserBuildingRules() {
        return userService.fetchCurrentUser()
            .map(User::getId)
            .map(buildingRuleService::getUserBuildingRules)
            .orElse(List.of());
    }

    private long getCurrentUserId() {
        User user = userService.getCurrentUser();

        return user.getId();
    }

    private BuildingRuleGroupDTO toBuildingRuleGroupDTO(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId,
        List<BuildingRule> buildingRules) {

        return new BuildingRuleGroupDTO(
            scope, buildingRuleAuthorizer.canCreate(scope, workspaceId, projectId), buildingRules);
    }

    private void verifyProjectWorkspace(long projectId, long workspaceId) {
        boolean workspaceProject = projectService.fetchProject(projectId)
            .map(Project::getWorkspaceId)
            .filter(projectWorkspaceId -> projectWorkspaceId == workspaceId)
            .isPresent();

        if (!workspaceProject) {
            throw new AccessDeniedException("The project is not in workspace " + workspaceId);
        }
    }
}
