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

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleDetailsDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleOwnerDTO;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleProjectDTO;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface BuildingRuleFacade {

    BuildingRule createBuildingRule(
        BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text);

    void deleteBuildingRule(long id);

    List<BuildingRuleGroupDTO> getBuildingRuleGroups(long workspaceId, @Nullable Long projectId);

    List<BuildingRuleOwnerDTO> getBuildingRuleOwners();

    List<BuildingRuleProjectDTO> getBuildingRuleProjects(long workspaceId);

    List<BuildingRuleDetailsDTO> getBuildingRules();

    boolean isSuggestionsEnabled();

    BuildingRule updateBuildingRule(
        long id, BuildingRule.Scope scope, @Nullable Long workspaceId, @Nullable Long projectId, String text);

    boolean updateSuggestionsEnabled(boolean suggestionsEnabled);
}
