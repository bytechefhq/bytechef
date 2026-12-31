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

package com.bytechef.automation.ai.building.rule.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.rule.BuildingRuleContext;
import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleSettingsService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class BuildingRulePromptProviderTest {

    private static final String WORKFLOW_ID = "workflow";

    private final BuildingRuleService buildingRuleService = mock(BuildingRuleService.class);
    private final BuildingRuleSettingsService buildingRuleSettingsService = mock(BuildingRuleSettingsService.class);
    private final ProjectService projectService = mock(ProjectService.class);
    private final UserService userService = mock(UserService.class);
    private final BuildingRulePromptProviderImpl buildingRulePromptProvider = new BuildingRulePromptProviderImpl(
        buildingRuleService, buildingRuleSettingsService, projectService, userService);

    @BeforeEach
    void beforeEach() {
        when(buildingRuleService.getOrganizationBuildingRules())
            .thenReturn(List.of(BuildingRule.ofOrganization("organization rule")));
        when(buildingRuleService.getProjectBuildingRules(3))
            .thenReturn(List.of(BuildingRule.ofProject(3, "project rule")));
        when(buildingRuleService.getUserBuildingRules(7)).thenReturn(List.of(BuildingRule.ofUser(7, "user rule")));
        when(buildingRuleService.getWorkspaceBuildingRules(1))
            .thenReturn(List.of(BuildingRule.ofWorkspace(1, "workspace rule 100%")));
        when(projectService.fetchWorkflowProject(WORKFLOW_ID)).thenReturn(Optional.of(createProject(3, 1)));
    }

    @Test
    void testRulesAreListedFromTheOrganizationToTheUser() {
        String prompt = fetchChatPrompt(createContext(WORKFLOW_ID));

        assertThat(prompt).startsWith("## Building rules")
            .containsSubsequence(
                "### Organization", "- organization rule", "### Workspace", "- workspace rule 100%",
                "### Project \"Orders\" (projectId 3)", "- project rule", "### Personal", "- user rule")
            .contains("A direct request of the user in this chat wins over a rule")
            .contains("the one listed first wins")
            .doesNotContain("Projects with their own rules");
    }

    @Test
    void testThereIsNoPromptWithoutRules() {
        when(buildingRuleService.getOrganizationBuildingRules()).thenReturn(List.of());

        BuildingRuleContext buildingRuleContext = new BuildingRuleContext("public", 8L, 2L, null);

        assertThat(buildingRulePromptProvider.fetchChatPrompt(buildingRuleContext, true)).isEmpty();
        assertThat(buildingRulePromptProvider.fetchSubAgentPrompt(buildingRuleContext)).isEmpty();
    }

    @Test
    void testAProjectOfAnotherWorkspaceIsLeftOut() {
        when(projectService.fetchWorkflowProject(WORKFLOW_ID)).thenReturn(Optional.of(createProject(3, 2)));

        assertThat(fetchChatPrompt(createContext(WORKFLOW_ID))).doesNotContain("project rule");

        verify(buildingRuleService, never()).getProjectBuildingRules(anyLong());
    }

    @Test
    void testWithoutAProjectTheProjectsWithRulesAreListed() {
        when(buildingRuleService.getProjectIds()).thenReturn(List.of(3L, 4L));
        when(projectService.getProjects(List.of(3L, 4L)))
            .thenReturn(List.of(createProject(3, 1), createProject(4, 2)));

        assertThat(fetchChatPrompt(createContext(null))).contains("getBuildingRules", "\"Orders\" (projectId 3)")
            .doesNotContain("projectId 4", "- project rule");
        assertThat(buildingRulePromptProvider.fetchChatPrompt(createContext(null), false)).hasValueSatisfying(
            prompt -> assertThat(prompt).doesNotContain("getBuildingRules"));
    }

    @Test
    void testSuggestionsAreOnlyExplainedWhenTheyCanBeMade() {
        assertThat(fetchChatPrompt(createContext(WORKFLOW_ID))).doesNotContain("suggestBuildingRule");

        when(buildingRuleSettingsService.isSuggestionsEnabled()).thenReturn(true);

        assertThat(fetchChatPrompt(createContext(WORKFLOW_ID))).contains("suggestBuildingRule");
        assertThat(buildingRulePromptProvider.fetchChatPrompt(createContext(WORKFLOW_ID), false))
            .hasValueSatisfying(prompt -> assertThat(prompt).doesNotContain("suggestBuildingRule"));
        assertThat(buildingRulePromptProvider.fetchSubAgentPrompt(createContext(WORKFLOW_ID)))
            .hasValueSatisfying(
                prompt -> assertThat(prompt).contains("- project rule")
                    .doesNotContain("suggestBuildingRule"));
    }

    @Test
    void testTheCurrentUserCountsWhenTheContextNamesNone() {
        User user = new User();

        user.setId(7L);

        when(userService.fetchCurrentUser()).thenReturn(Optional.of(user));

        assertThat(fetchChatPrompt(new BuildingRuleContext(null, null, 1L, null))).contains("- user rule");
    }

    @Test
    void testTheRulesAreReadInTheTenantOfTheRun() {
        when(buildingRuleService.getOrganizationBuildingRules()).thenAnswer(
            invocation -> List.of(BuildingRule.ofOrganization("tenant " + TenantContext.getCurrentTenantId())));

        BuildingRuleContext buildingRuleContext = new BuildingRuleContext("bytechef_000001", 7L, 1L, null);

        assertThat(fetchChatPrompt(buildingRuleContext)).contains("- tenant bytechef_000001");
    }

    @Test
    void testTheAgentRunsWithoutRulesWhenTheyCannotBeRead() {
        when(buildingRuleService.getOrganizationBuildingRules()).thenThrow(new IllegalStateException("no database"));

        assertThat(buildingRulePromptProvider.fetchChatPrompt(createContext(WORKFLOW_ID), true)).isEmpty();
        assertThat(buildingRulePromptProvider.fetchSubAgentPrompt(createContext(WORKFLOW_ID))).isEmpty();
    }

    private String fetchChatPrompt(BuildingRuleContext buildingRuleContext) {
        return buildingRulePromptProvider.fetchChatPrompt(buildingRuleContext, true)
            .orElseThrow();
    }

    private static BuildingRuleContext createContext(String workflowId) {
        return new BuildingRuleContext("public", 7L, 1L, workflowId);
    }

    private static Project createProject(long id, long workspaceId) {
        return Project.builder()
            .id(id)
            .name("Orders")
            .workspaceId(workspaceId)
            .build();
    }
}
