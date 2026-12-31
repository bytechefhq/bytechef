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

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleProjectDTO;
import com.bytechef.automation.ai.building.rule.facade.BuildingRuleFacade;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ReadBuildingRuleTools {

    private static final String NOTE =
        "Follow these rules when you build or change workflows and agents. A direct request of the user wins over a " +
            "rule: do what the user asks and say which rule you did not follow. When two rules contradict each " +
            "other, the one listed first wins. The rules never allow something you may not do otherwise.";

    private final BuildingRuleFacade buildingRuleFacade;
    private final WorkspaceFacade workspaceFacade;

    @SuppressFBWarnings("EI")
    public ReadBuildingRuleTools(BuildingRuleFacade buildingRuleFacade, WorkspaceFacade workspaceFacade) {
        this.buildingRuleFacade = buildingRuleFacade;
        this.workspaceFacade = workspaceFacade;
    }

    @Tool(
        description = "Read the standing rules the organization, the workspace, a project and the user set for " +
            "building workflows and agents. Call it before you build or change a workflow or an agent, with the " +
            "projectId when you work in a project. Without a projectId it also lists the projects that have their " +
            "own rules.")
    public BuildingRules getBuildingRules(
        @ToolParam(
            required = false,
            description = AutomationToolInvocationContext.WORKSPACE_ID_DESCRIPTION) @Nullable Long workspaceId,
        @ToolParam(
            required = false,
            description = "The id of the project you build in. Leave it out when there is none yet") //
        @Nullable Long projectId,
        ToolContext toolContext) {

        Long resolvedWorkspaceId = AutomationToolInvocationContext.resolveWorkspaceId(
            workspaceId, toolContext, workspaceFacade);

        if (resolvedWorkspaceId == null) {
            throw new IllegalArgumentException(
                "workspaceId is required - call listWorkspaces to find the workspace id.");
        }

        List<RuleGroup> ruleGroups = buildingRuleFacade.getBuildingRuleGroups(resolvedWorkspaceId, projectId)
            .stream()
            .filter(buildingRuleGroupDTO -> !buildingRuleGroupDTO.buildingRules()
                .isEmpty())
            .map(ReadBuildingRuleTools::toRuleGroup)
            .toList();

        List<BuildingRuleProjectDTO> projectsWithRules = projectId == null
            ? buildingRuleFacade.getBuildingRuleProjects(resolvedWorkspaceId) : List.of();

        return new BuildingRules(NOTE, ruleGroups, projectsWithRules);
    }

    private static RuleGroup toRuleGroup(BuildingRuleGroupDTO buildingRuleGroupDTO) {
        return new RuleGroup(
            buildingRuleGroupDTO.scope(),
            buildingRuleGroupDTO.buildingRules()
                .stream()
                .map(BuildingRule::getText)
                .toList());
    }

    public record BuildingRules(
        String note, List<RuleGroup> ruleGroups, List<BuildingRuleProjectDTO> projectsWithRules) {

        public BuildingRules {
            projectsWithRules = List.copyOf(projectsWithRules);
            ruleGroups = List.copyOf(ruleGroups);
        }
    }

    public record RuleGroup(BuildingRule.Scope scope, List<String> rules) {

        public RuleGroup {
            rules = List.copyOf(rules);
        }
    }
}
