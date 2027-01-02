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

package com.bytechef.automation.ai.building.rule.web.graphql;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.facade.BuildingRuleFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @author Ivica Cardic
 */
@Controller
@SuppressFBWarnings("EI")
public class BuildingRuleGraphQlController {

    private final BuildingRuleFacade buildingRuleFacade;

    public BuildingRuleGraphQlController(BuildingRuleFacade buildingRuleFacade) {
        this.buildingRuleFacade = buildingRuleFacade;
    }

    @QueryMapping
    public List<BuildingRuleGroupDTO> buildingRuleGroups(
        @Argument long workspaceId, @Argument @Nullable Long projectId) {

        return buildingRuleFacade.getBuildingRuleGroups(workspaceId, projectId);
    }

    @QueryMapping
    public boolean buildingRuleSuggestionsEnabled() {
        return buildingRuleFacade.isSuggestionsEnabled();
    }

    @MutationMapping
    public BuildingRule createBuildingRule(@Argument CreateBuildingRuleInput input) {
        return buildingRuleFacade.createBuildingRule(
            input.scope(), input.workspaceId(), input.projectId(), input.text());
    }

    @MutationMapping
    public boolean deleteBuildingRule(@Argument long id) {
        buildingRuleFacade.deleteBuildingRule(id);

        return true;
    }

    @QueryMapping
    public BuildingRuleGroupDTO organizationBuildingRuleGroup() {
        return buildingRuleFacade.getOrganizationBuildingRuleGroup();
    }

    @MutationMapping
    public BuildingRule updateBuildingRule(@Argument long id, @Argument String text) {
        return buildingRuleFacade.updateBuildingRule(id, text);
    }

    @MutationMapping
    public boolean updateBuildingRuleSuggestionsEnabled(@Argument boolean enabled) {
        return buildingRuleFacade.updateSuggestionsEnabled(enabled);
    }

    @QueryMapping
    public BuildingRuleGroupDTO userBuildingRuleGroup() {
        return buildingRuleFacade.getUserBuildingRuleGroup();
    }

    public record CreateBuildingRuleInput(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text) {
    }
}
