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
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleDetailsDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleOwnerDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleProjectDTO;
import com.bytechef.automation.ai.building.rule.security.BuildingRuleAuthorizer;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleSettingsService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.WorkspaceService;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    private final PermissionService permissionService;
    private final ProjectService projectService;
    private final UserService userService;
    private final WorkspaceService workspaceService;

    @SuppressFBWarnings("EI")
    public BuildingRuleFacadeImpl(
        BuildingRuleAuthorizer buildingRuleAuthorizer, BuildingRuleService buildingRuleService,
        BuildingRuleSettingsService buildingRuleSettingsService, PermissionService permissionService,
        ProjectService projectService, UserService userService, WorkspaceService workspaceService) {

        this.buildingRuleAuthorizer = buildingRuleAuthorizer;
        this.buildingRuleService = buildingRuleService;
        this.buildingRuleSettingsService = buildingRuleSettingsService;
        this.permissionService = permissionService;
        this.projectService = projectService;
        this.userService = userService;
        this.workspaceService = workspaceService;
    }

    @Override
    @Audited(event = BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, mapper = BuildingRuleAuditMapper.class)
    @PreAuthorize("@buildingRuleAuthorizer.canCreate(#scope, #workspaceId, #projectId)")
    public BuildingRule createBuildingRule(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text) {

        return buildingRuleService.create(toBuildingRule(scope, workspaceId, projectId, text));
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
    @PreAuthorize("@buildingRuleAuthorizer.isPlatformUser()")
    public List<BuildingRuleOwnerDTO> getBuildingRuleOwners() {
        List<BuildingRuleOwnerDTO> buildingRuleOwnerDTOs = new ArrayList<>();

        if (buildingRuleAuthorizer.canCreate(BuildingRule.Scope.USER, null, null)) {
            buildingRuleOwnerDTOs.add(new BuildingRuleOwnerDTO(BuildingRule.Scope.USER, null, null, null, null));
        }

        for (Workspace workspace : getVisibleWorkspaces()) {
            buildingRuleOwnerDTOs.addAll(getWorkspaceOwners(workspace));
        }

        if (buildingRuleAuthorizer.canCreate(BuildingRule.Scope.ORGANIZATION, null, null)) {
            buildingRuleOwnerDTOs.add(
                new BuildingRuleOwnerDTO(BuildingRule.Scope.ORGANIZATION, null, null, null, null));
        }

        return buildingRuleOwnerDTOs;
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
    @PreAuthorize("@buildingRuleAuthorizer.isPlatformUser()")
    public List<BuildingRuleDetailsDTO> getBuildingRules() {
        List<BuildingRule> sharedBuildingRules = buildingRuleService.getSharedBuildingRules();

        Map<Long, Project> projects = getRuleProjects(sharedBuildingRules);
        Map<Long, Workspace> workspaces = getVisibleWorkspaces()
            .stream()
            .collect(Collectors.toMap(Workspace::getId, Function.identity()));

        Comparator<BuildingRuleDetailsDTO> scopeComparator = Comparator.comparing(BuildingRuleDetailsDTO::scope);

        return Stream.concat(sharedBuildingRules.stream(), getCurrentUserBuildingRules().stream())
            .flatMap(buildingRule -> toBuildingRuleDetailsDTO(buildingRule, projects, workspaces).stream())
            .sorted(scopeComparator.reversed())
            .toList();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public boolean isSuggestionsEnabled() {
        return buildingRuleSettingsService.isSuggestionsEnabled();
    }

    @Override
    @Audited(event = BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, mapper = BuildingRuleAuditMapper.class)
    @PreAuthorize("@buildingRuleAuthorizer.canEdit(#id) and @buildingRuleAuthorizer.canCreate(#scope, #workspaceId, #projectId)")
    public BuildingRule updateBuildingRule(
        long id, BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text) {

        return buildingRuleService.update(id, toBuildingRule(scope, workspaceId, projectId, text));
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

    private Map<Long, Project> getRuleProjects(List<BuildingRule> buildingRules) {
        List<Long> projectIds = buildingRules.stream()
            .map(BuildingRule::getProjectId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        if (projectIds.isEmpty()) {
            return Map.of();
        }

        return projectService.getProjects(projectIds)
            .stream()
            .collect(Collectors.toMap(Project::getId, Function.identity()));
    }

    private List<Workspace> getVisibleWorkspaces() {
        return workspaceService.getWorkspaces()
            .stream()
            .filter(workspace -> permissionService.hasWorkspaceScope(workspace.getId(), "WORKFLOW_VIEW"))
            .toList();
    }

    private List<BuildingRuleOwnerDTO> getWorkspaceOwners(Workspace workspace) {
        List<BuildingRuleOwnerDTO> buildingRuleOwnerDTOs = new ArrayList<>();

        long workspaceId = workspace.getId();

        if (buildingRuleAuthorizer.canCreate(BuildingRule.Scope.WORKSPACE, workspaceId, null)) {
            buildingRuleOwnerDTOs.add(
                new BuildingRuleOwnerDTO(
                    BuildingRule.Scope.WORKSPACE, workspaceId, workspace.getName(), null, null));
        }

        List<Long> projectIds = projectService.getWorkspaceProjectIds(workspaceId)
            .stream()
            .filter(projectId -> buildingRuleAuthorizer.canCreate(BuildingRule.Scope.PROJECT, null, projectId))
            .toList();

        if (!projectIds.isEmpty()) {
            for (Project project : projectService.getProjects(projectIds)) {
                buildingRuleOwnerDTOs.add(
                    new BuildingRuleOwnerDTO(
                        BuildingRule.Scope.PROJECT, workspaceId, workspace.getName(), project.getId(),
                        project.getName()));
            }
        }

        return buildingRuleOwnerDTOs;
    }

    private BuildingRule toBuildingRule(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text) {

        return switch (scope) {
            case USER -> BuildingRule.ofUser(getCurrentUserId(), text);
            case PROJECT -> BuildingRule.ofProject(Objects.requireNonNull(projectId, "projectId"), text);
            case WORKSPACE -> BuildingRule.ofWorkspace(Objects.requireNonNull(workspaceId, "workspaceId"), text);
            case ORGANIZATION -> BuildingRule.ofOrganization(text);
        };
    }

    private Optional<BuildingRuleDetailsDTO> toBuildingRuleDetailsDTO(
        BuildingRule buildingRule, Map<Long, Project> projects, Map<Long, Workspace> workspaces) {

        BuildingRule.Scope scope = buildingRule.getScope();
        Long projectId = buildingRule.getProjectId();
        Long workspaceId = buildingRule.getWorkspaceId();

        Project project = projectId == null ? null : projects.get(projectId);

        if (project != null) {
            workspaceId = project.getWorkspaceId();
        }

        Workspace workspace = workspaceId == null ? null : workspaces.get(workspaceId);

        boolean workspaceRule = scope == BuildingRule.Scope.PROJECT || scope == BuildingRule.Scope.WORKSPACE;

        if (workspaceRule && workspace == null) {
            return Optional.empty();
        }

        return Optional.of(
            new BuildingRuleDetailsDTO(
                buildingRule.getId(), buildingRule.getText(),
                buildingRuleAuthorizer.canCreate(scope, workspaceId, projectId), scope, workspaceId,
                workspace == null ? null : workspace.getName(), projectId,
                project == null ? null : project.getName()));
    }

    private BuildingRuleGroupDTO toBuildingRuleGroupDTO(
        BuildingRule.Scope scope, long workspaceId, @Nullable Long projectId, List<BuildingRule> buildingRules) {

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
