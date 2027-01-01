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

package com.bytechef.automation.ai.building.rule.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.automation.ai.building.rule.agent.BuildingRuleToolCallbacksImpl;
import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleProjectDTO;
import com.bytechef.automation.ai.building.rule.facade.BuildingRuleFacade;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleSettingsService;
import com.bytechef.automation.ai.building.rule.tool.config.BuildingRuleMcpContributorConfiguration;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * @author Ivica Cardic
 */
class BuildingRuleToolsTest {

    private final BuildingRuleFacade buildingRuleFacade = mock(BuildingRuleFacade.class);
    private final BuildingRuleSettingsService buildingRuleSettingsService = mock(BuildingRuleSettingsService.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);
    private final ReadBuildingRuleTools readBuildingRuleTools = new ReadBuildingRuleTools(
        buildingRuleFacade, workspaceFacade);
    private final BuildingRuleToolCallbacksImpl buildingRuleToolCallbacks = new BuildingRuleToolCallbacksImpl(
        buildingRuleSettingsService, readBuildingRuleTools, mock(SecurityContextRehydrator.class),
        new SuggestBuildingRuleTools());

    @Test
    void testGetBuildingRulesReadsTheWorkspaceOfTheRun() {
        when(buildingRuleFacade.getBuildingRuleGroups(1, null)).thenReturn(
            List.of(
                new BuildingRuleGroupDTO(
                    BuildingRule.Scope.ORGANIZATION, false, List.of(BuildingRule.ofOrganization("rule"))),
                new BuildingRuleGroupDTO(BuildingRule.Scope.USER, true, List.of())));
        when(buildingRuleFacade.getBuildingRuleProjects(1))
            .thenReturn(List.of(new BuildingRuleProjectDTO(3, "Orders")));

        ReadBuildingRuleTools.BuildingRules buildingRules = readBuildingRuleTools.getBuildingRules(
            null, null, createToolContext());

        assertThat(buildingRules.ruleGroups())
            .containsExactly(new ReadBuildingRuleTools.RuleGroup(BuildingRule.Scope.ORGANIZATION, List.of("rule")));
        assertThat(buildingRules.projectsWithRules()).containsExactly(new BuildingRuleProjectDTO(3, "Orders"));
    }

    @Test
    void testGetBuildingRulesOfAProjectListsNoOtherProjects() {
        readBuildingRuleTools.getBuildingRules(null, 3L, createToolContext());

        verify(buildingRuleFacade).getBuildingRuleGroups(1, 3L);
        verify(buildingRuleFacade, never()).getBuildingRuleProjects(1);
    }

    @Test
    void testGetBuildingRulesNeedsAWorkspace() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> readBuildingRuleTools.getBuildingRules(null, null, new ToolContext(Map.of())))
            .withMessageContaining("workspaceId");
    }

    @Test
    void testSuggestBuildingRuleSavesNothing() {
        SuggestBuildingRuleTools suggestBuildingRuleTools = new SuggestBuildingRuleTools();

        SuggestBuildingRuleTools.BuildingRuleSuggestion buildingRuleSuggestion =
            suggestBuildingRuleTools.suggestBuildingRule(" Always add an error handler ", BuildingRule.Scope.USER, 3L);

        assertThat(buildingRuleSuggestion.kind()).isEqualTo("building-rule-suggestion");
        assertThat(buildingRuleSuggestion.suggestionId()).isNotBlank();
        assertThat(buildingRuleSuggestion.text()).isEqualTo("Always add an error handler");
        assertThat(buildingRuleSuggestion.projectId()).isEqualTo(3);
        assertThat(buildingRuleSuggestion.nextStep()).contains("Nothing is saved yet");
    }

    @Test
    void testTheAdminSwitchDecidesWhetherAChatCanSuggest() {
        assertThat(getNames(buildingRuleToolCallbacks.getChatToolCallbacks())).containsExactly("getBuildingRules");

        when(buildingRuleSettingsService.isSuggestionsEnabled()).thenReturn(true);

        assertThat(getNames(buildingRuleToolCallbacks.getChatToolCallbacks()))
            .containsExactly("getBuildingRules", "suggestBuildingRule");
        assertThat(getNames(buildingRuleToolCallbacks.getSubAgentToolCallbacks())).containsExactly("getBuildingRules");
    }

    @Test
    void testAChatCannotSuggestWhenTheSettingCannotBeRead() {
        when(buildingRuleSettingsService.isSuggestionsEnabled()).thenThrow(new IllegalStateException("no database"));

        assertThat(getNames(buildingRuleToolCallbacks.getChatToolCallbacks())).containsExactly("getBuildingRules");
    }

    @Test
    void testManagementMcpOnlyReadsTheRules() {
        try (AnnotationConfigApplicationContext applicationContext = new AnnotationConfigApplicationContext()) {
            applicationContext.registerBean(ReadBuildingRuleTools.class, () -> readBuildingRuleTools);
            applicationContext.register(BuildingRuleMcpContributorConfiguration.class);
            applicationContext.refresh();

            McpServerToolCallbackContributor mcpServerToolCallbackContributor = applicationContext.getBean(
                McpServerToolCallbackContributor.class);

            assertThat(getNames(mcpServerToolCallbackContributor.getToolCallbacks()))
                .containsExactly("getBuildingRules");
            assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("getBuildingRules"))).singleElement()
                .asString()
                .contains("Before you build or change a workflow");
            assertThat(mcpServerToolCallbackContributor.getInstructions(Set.of("listProjects"))).isEmpty();
        }
    }

    private static ToolContext createToolContext() {
        Map<String, Object> context = new HashMap<>(
            AgentToolInvocationContext.builder()
                .workspaceId(1L)
                .build()
                .toToolContext());

        context.put(ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY, 1L);

        return new ToolContext(context);
    }

    private static List<String> getNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(
                toolCallback -> toolCallback.getToolDefinition()
                    .name())
            .toList();
    }
}
