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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.bytechef.automation.configuration.security.AutomationMethodSecurityExpressionHandler;
import com.bytechef.automation.configuration.security.AutomationPermissionEvaluator;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.WorkspaceService;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @author Ivica Cardic
 */
@SpringJUnitConfig(BuildingRuleFacadeTest.MethodSecurityConfiguration.class)
class BuildingRuleFacadeTest {

    private static final long CURRENT_USER_ID = 7L;
    private static final long PROJECT_ID = 3L;
    private static final long RULE_ID = 11L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private BuildingRuleFacade buildingRuleFacade;

    @Autowired
    private BuildingRuleService buildingRuleService;

    @Autowired
    private BuildingRuleSettingsService buildingRuleSettingsService;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceService workspaceService;

    @BeforeEach
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken("user", "n/a", "ROLE_USER"));

        User user = new User();

        user.setId(CURRENT_USER_ID);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));
        when(userService.getCurrentUser()).thenReturn(user);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        reset(
            buildingRuleService, buildingRuleSettingsService, permissionService, projectService, userService,
            workspaceService);
    }

    @Test
    void testEverybodyManagesTheirOwnRules() {
        when(buildingRuleService.fetchBuildingRule(RULE_ID))
            .thenReturn(Optional.of(BuildingRule.ofUser(CURRENT_USER_ID, "mine")));

        assertThatNoException().isThrownBy(() -> {
            buildingRuleFacade.createBuildingRule(BuildingRule.Scope.USER, null, null, "rule");
            buildingRuleFacade.updateBuildingRule(RULE_ID, BuildingRule.Scope.USER, null, null, "changed");
            buildingRuleFacade.deleteBuildingRule(RULE_ID);
        });

        verify(buildingRuleService).delete(RULE_ID);
    }

    @Test
    void testNobodyChangesTheRulesOfSomebodyElse() {
        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(buildingRuleService.fetchBuildingRule(RULE_ID))
            .thenReturn(Optional.of(BuildingRule.ofUser(CURRENT_USER_ID + 1, "theirs")));

        assertDenied(
            () -> buildingRuleFacade.updateBuildingRule(RULE_ID, BuildingRule.Scope.USER, null, null, "changed"));
        assertDenied(() -> buildingRuleFacade.deleteBuildingRule(RULE_ID));
    }

    @Test
    void testARuleThatIsGoneIsDenied() {
        when(buildingRuleService.fetchBuildingRule(RULE_ID)).thenReturn(Optional.empty());

        assertDenied(
            () -> buildingRuleFacade.updateBuildingRule(RULE_ID, BuildingRule.Scope.USER, null, null, "changed"));
        assertDenied(() -> buildingRuleFacade.deleteBuildingRule(RULE_ID));
    }

    @Test
    void testProjectRulesNeedTheRightToChangeTheProjectSettings() {
        when(buildingRuleService.fetchBuildingRule(RULE_ID))
            .thenReturn(Optional.of(BuildingRule.ofProject(PROJECT_ID, "project")));

        assertDenied(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.PROJECT, null, PROJECT_ID, "rule"));
        assertDenied(() -> buildingRuleFacade.updateBuildingRule(RULE_ID, BuildingRule.Scope.PROJECT, null, PROJECT_ID,
            "changed"));

        when(permissionService.hasWorkspaceScopeForProject(PROJECT_ID, "PROJECT_SETTINGS")).thenReturn(true);

        assertThatNoException().isThrownBy(() -> {
            buildingRuleFacade.createBuildingRule(BuildingRule.Scope.PROJECT, null, PROJECT_ID, "rule");
            buildingRuleFacade.updateBuildingRule(RULE_ID, BuildingRule.Scope.PROJECT, null, PROJECT_ID, "changed");
        });
        assertDenied(() -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.PROJECT, null, null, "rule"));
    }

    @Test
    void testWorkspaceRulesNeedAWorkspaceAdmin() {
        assertDenied(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));

        when(permissionService.hasWorkspaceRole(WORKSPACE_ID, "ADMIN")).thenReturn(true);

        assertThatNoException().isThrownBy(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));
        assertDenied(() -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.WORKSPACE, null, null, "rule"));
    }

    @Test
    void testOrganizationRulesAndTheSwitchNeedATenantAdmin() {
        assertDenied(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.ORGANIZATION, WORKSPACE_ID, null, "rule"));
        assertDenied(() -> buildingRuleFacade.updateSuggestionsEnabled(false));

        when(permissionService.isTenantAdmin()).thenReturn(true);

        assertThatNoException().isThrownBy(() -> {
            buildingRuleFacade.createBuildingRule(BuildingRule.Scope.ORGANIZATION, WORKSPACE_ID, null, "rule");
            buildingRuleFacade.updateSuggestionsEnabled(false);
        });

        verify(buildingRuleSettingsService).updateSuggestionsEnabled(false);
    }

    @Test
    void testMovingARuleNeedsTheRightsOfBothOwners() {
        when(buildingRuleService.fetchBuildingRule(RULE_ID))
            .thenReturn(Optional.of(BuildingRule.ofProject(PROJECT_ID, "project")));
        when(permissionService.hasWorkspaceScopeForProject(PROJECT_ID, "PROJECT_SETTINGS")).thenReturn(true);

        assertDenied(
            () -> buildingRuleFacade.updateBuildingRule(
                RULE_ID, BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));

        when(permissionService.hasWorkspaceRole(WORKSPACE_ID, "ADMIN")).thenReturn(true);

        assertThatNoException().isThrownBy(
            () -> buildingRuleFacade.updateBuildingRule(
                RULE_ID, BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));

        when(permissionService.hasWorkspaceScopeForProject(PROJECT_ID, "PROJECT_SETTINGS")).thenReturn(false);

        assertDenied(
            () -> buildingRuleFacade.updateBuildingRule(
                RULE_ID, BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));
    }

    @Test
    void testAMemberSeesTheRulesOfTheirWorkspacesOnly() {
        mockRulesOfTwoWorkspaces();
        allowWorkspace();

        List<BuildingRuleDetailsDTO> buildingRuleDetailsDTOs = buildingRuleFacade.getBuildingRules();

        assertThat(buildingRuleDetailsDTOs).extracting(BuildingRuleDetailsDTO::text)
            .containsExactly("organization", "workspace", "project", "mine");
        assertThat(buildingRuleDetailsDTOs).extracting(BuildingRuleDetailsDTO::editable)
            .containsExactly(false, false, false, true);
        assertThat(buildingRuleDetailsDTOs.get(2)).isEqualTo(
            new BuildingRuleDetailsDTO(
                3, "project", false, BuildingRule.Scope.PROJECT, WORKSPACE_ID, "Workspace 1", PROJECT_ID,
                "Project 3"));
        assertThat(buildingRuleFacade.getBuildingRuleOwners()).extracting(BuildingRuleOwnerDTO::scope)
            .containsExactly(BuildingRule.Scope.USER);
    }

    @Test
    void testAnAdminSeesAndChoosesEveryLevelButNoPersonalRulesOfOthers() {
        mockRulesOfTwoWorkspaces();

        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(permissionService.hasWorkspaceRole(anyLong(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScopeForProject(anyLong(), anyString())).thenReturn(true);

        assertThat(buildingRuleFacade.getBuildingRules()).extracting(BuildingRuleDetailsDTO::text)
            .containsExactly("organization", "workspace", "other workspace", "project", "other project", "mine");
        assertThat(buildingRuleFacade.getBuildingRules()).allMatch(BuildingRuleDetailsDTO::editable);
        assertThat(buildingRuleFacade.getBuildingRuleOwners()).containsExactly(
            new BuildingRuleOwnerDTO(BuildingRule.Scope.USER, null, null, null, null),
            new BuildingRuleOwnerDTO(BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, "Workspace 1", null, null),
            new BuildingRuleOwnerDTO(
                BuildingRule.Scope.PROJECT, WORKSPACE_ID, "Workspace 1", PROJECT_ID, "Project 3"),
            new BuildingRuleOwnerDTO(BuildingRule.Scope.WORKSPACE, WORKSPACE_ID + 1, "Workspace 2", null, null),
            new BuildingRuleOwnerDTO(BuildingRule.Scope.ORGANIZATION, null, null, null, null));
    }

    @Test
    void testReadingNeedsTheWorkspace() {
        assertDenied(() -> buildingRuleFacade.getBuildingRuleGroups(WORKSPACE_ID, null));
        assertDenied(() -> buildingRuleFacade.getBuildingRuleProjects(WORKSPACE_ID));
    }

    @Test
    void testReadingReturnsTheGroupsWithTheRightsOfTheUser() {
        allowWorkspace();

        when(permissionService.hasWorkspaceRole(WORKSPACE_ID, "ADMIN")).thenReturn(true);
        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(createProject(PROJECT_ID, WORKSPACE_ID)));
        when(buildingRuleService.getUserBuildingRules(CURRENT_USER_ID))
            .thenReturn(List.of(BuildingRule.ofUser(CURRENT_USER_ID, "mine")));

        List<BuildingRuleGroupDTO> buildingRuleGroupDTOs =
            buildingRuleFacade.getBuildingRuleGroups(WORKSPACE_ID, PROJECT_ID);

        assertThat(buildingRuleGroupDTOs).extracting(BuildingRuleGroupDTO::scope)
            .containsExactly(
                BuildingRule.Scope.ORGANIZATION, BuildingRule.Scope.WORKSPACE, BuildingRule.Scope.PROJECT,
                BuildingRule.Scope.USER);
        assertThat(buildingRuleGroupDTOs).extracting(BuildingRuleGroupDTO::editable)
            .containsExactly(false, true, false, true);
        assertThat(buildingRuleGroupDTOs.getLast()
            .buildingRules()).extracting(BuildingRule::getText)
                .containsExactly("mine");
        assertThat(buildingRuleFacade.getBuildingRuleGroups(WORKSPACE_ID, null)).hasSize(3);
    }

    @Test
    void testReadingRefusesAProjectOfAnotherWorkspace() {
        allowWorkspace();

        when(projectService.fetchProject(PROJECT_ID))
            .thenReturn(Optional.of(createProject(PROJECT_ID, WORKSPACE_ID + 1)));

        assertDenied(() -> buildingRuleFacade.getBuildingRuleGroups(WORKSPACE_ID, PROJECT_ID));

        verify(buildingRuleService, never()).getProjectBuildingRules(anyLong());
    }

    @Test
    void testProjectsWithRulesAreThoseOfTheWorkspace() {
        allowWorkspace();

        when(buildingRuleService.getProjectIds()).thenReturn(List.of(PROJECT_ID, PROJECT_ID + 1));
        when(projectService.getProjects(List.of(PROJECT_ID, PROJECT_ID + 1)))
            .thenReturn(
                List.of(createProject(PROJECT_ID, WORKSPACE_ID), createProject(PROJECT_ID + 1, WORKSPACE_ID + 1)));

        assertThat(buildingRuleFacade.getBuildingRuleProjects(WORKSPACE_ID))
            .containsExactly(new BuildingRuleProjectDTO(PROJECT_ID, "Project 3"));
    }

    @Test
    void testCallersThatAreNoPlatformUserAreDenied() {
        allowWorkspace();

        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(permissionService.hasWorkspaceRole(anyLong(), anyString())).thenReturn(true);
        SecurityContextHolder.getContext()
            .setAuthentication(new ConnectedUserAuthenticationToken());

        assertDenied(() -> buildingRuleFacade.getBuildingRuleGroups(WORKSPACE_ID, null));
        assertDenied(() -> buildingRuleFacade.getBuildingRuleProjects(WORKSPACE_ID));
        assertDenied(() -> buildingRuleFacade.getBuildingRuleOwners());
        assertDenied(() -> buildingRuleFacade.getBuildingRules());
        assertDenied(() -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.USER, null, null, "rule"));
        assertDenied(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.ORGANIZATION, null, null, "rule"));
        assertDenied(
            () -> buildingRuleFacade.createBuildingRule(BuildingRule.Scope.WORKSPACE, WORKSPACE_ID, null, "rule"));

        verify(buildingRuleService, never()).create(any());
    }

    private void allowWorkspace() {
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, "WORKFLOW_VIEW")).thenReturn(true);
        when(permissionService.hasResourceScope(WORKSPACE_ID, "Workspace", "WORKFLOW_VIEW")).thenReturn(true);
    }

    private void mockRulesOfTwoWorkspaces() {
        Project project = createProject(PROJECT_ID, WORKSPACE_ID);

        when(workspaceService.getWorkspaces())
            .thenReturn(List.of(createWorkspace(WORKSPACE_ID), createWorkspace(WORKSPACE_ID + 1)));
        when(projectService.getProjects(List.of(PROJECT_ID, PROJECT_ID + 1)))
            .thenReturn(List.of(project, createProject(PROJECT_ID + 1, WORKSPACE_ID + 1)));
        when(projectService.getProjects(List.of(PROJECT_ID))).thenReturn(List.of(project));
        when(projectService.getWorkspaceProjectIds(WORKSPACE_ID)).thenReturn(List.of(PROJECT_ID));
        when(buildingRuleService.getSharedBuildingRules()).thenReturn(
            List.of(
                createBuildingRule(1, BuildingRule.ofOrganization("organization")),
                createBuildingRule(2, BuildingRule.ofWorkspace(WORKSPACE_ID, "workspace")),
                createBuildingRule(3, BuildingRule.ofProject(PROJECT_ID, "project")),
                createBuildingRule(4, BuildingRule.ofWorkspace(WORKSPACE_ID + 1, "other workspace")),
                createBuildingRule(5, BuildingRule.ofProject(PROJECT_ID + 1, "other project"))));
        when(buildingRuleService.getUserBuildingRules(CURRENT_USER_ID))
            .thenReturn(List.of(createBuildingRule(6, BuildingRule.ofUser(CURRENT_USER_ID, "mine"))));
    }

    private static void assertDenied(ThrowingCallable throwingCallable) {
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(throwingCallable);
    }

    private static BuildingRule createBuildingRule(long id, BuildingRule buildingRule) {
        buildingRule.setId(id);

        return buildingRule;
    }

    private static Workspace createWorkspace(long id) {
        Workspace workspace = new Workspace();

        workspace.setId(id);
        workspace.setName("Workspace " + id);

        return workspace;
    }

    private static Project createProject(long id, long workspaceId) {
        return Project.builder()
            .id(id)
            .name("Project " + id)
            .workspaceId(workspaceId)
            .build();
    }

    private static final class ConnectedUserAuthenticationToken extends TestingAuthenticationToken
        implements NonPlatformUserAuthentication {

        private static final long serialVersionUID = 1L;

        private ConnectedUserAuthenticationToken() {
            super("connected-user", "n/a", "ROLE_USER");
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfiguration {

        @Bean
        BuildingRuleAuthorizer buildingRuleAuthorizer(
            BuildingRuleService buildingRuleService, PermissionService permissionService, UserService userService) {

            return new BuildingRuleAuthorizer(buildingRuleService, permissionService, userService);
        }

        @Bean
        BuildingRuleFacade buildingRuleFacade(
            BuildingRuleAuthorizer buildingRuleAuthorizer, BuildingRuleService buildingRuleService,
            BuildingRuleSettingsService buildingRuleSettingsService, PermissionService permissionService,
            ProjectService projectService, UserService userService, WorkspaceService workspaceService) {

            return new BuildingRuleFacadeImpl(
                buildingRuleAuthorizer, buildingRuleService, buildingRuleSettingsService, permissionService,
                projectService, userService, workspaceService);
        }

        @Bean
        BuildingRuleService buildingRuleService() {
            return mock(BuildingRuleService.class);
        }

        @Bean
        BuildingRuleSettingsService buildingRuleSettingsService() {
            return mock(BuildingRuleSettingsService.class);
        }

        @Bean
        @SuppressWarnings("unchecked")
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler(PermissionService permissionService) {
            AutomationMethodSecurityExpressionHandler automationMethodSecurityExpressionHandler =
                new AutomationMethodSecurityExpressionHandler(permissionService, mock(ObjectProvider.class));

            automationMethodSecurityExpressionHandler.setPermissionEvaluator(
                new AutomationPermissionEvaluator(permissionService));

            return automationMethodSecurityExpressionHandler;
        }

        @Bean
        static PermissionService permissionService() {
            return mock(PermissionService.class);
        }

        @Bean
        ProjectService projectService() {
            return mock(ProjectService.class);
        }

        @Bean
        UserService userService() {
            return mock(UserService.class);
        }

        @Bean
        WorkspaceService workspaceService() {
            return mock(WorkspaceService.class);
        }
    }
}
