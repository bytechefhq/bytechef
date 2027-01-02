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

package com.bytechef.automation.ai.building.rule.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditOutcome;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class BuildingRuleAuditMapperTest {

    private static final String SECRET_TEXT = "Never mention the merger";

    private final BuildingRuleService buildingRuleService = mock(BuildingRuleService.class);
    private final BuildingRuleAuditMapper buildingRuleAuditMapper = new BuildingRuleAuditMapper(buildingRuleService);

    @Test
    void testCreate() {
        Map<String, @Nullable Object> arguments = new HashMap<>();

        arguments.put("scope", BuildingRule.Scope.WORKSPACE);
        arguments.put("workspaceId", 3L);
        arguments.put("text", SECRET_TEXT);

        BuildingRule buildingRule = BuildingRule.ofWorkspace(3, SECRET_TEXT);

        buildingRule.setId(5L);

        assertThat(map(arguments, buildingRule)).containsExactlyInAnyOrderEntriesOf(
            Map.of("action", "created", "ruleId", "5", "scope", "WORKSPACE", "workspaceId", "3"));
    }

    @Test
    void testUpdate() {
        BuildingRule buildingRule = BuildingRule.ofUser(7, SECRET_TEXT);

        buildingRule.setId(5L);

        assertThat(map(Map.of("id", 5L, "text", SECRET_TEXT), buildingRule)).containsExactlyInAnyOrderEntriesOf(
            Map.of("action", "updated", "ruleId", "5", "scope", "USER"));
    }

    @Test
    void testUpdateRecordsWhereAMovedRuleWas() {
        BuildingRule previousBuildingRule = BuildingRule.ofWorkspace(3, SECRET_TEXT);

        when(buildingRuleService.fetchBuildingRule(5)).thenReturn(Optional.of(previousBuildingRule));

        BuildingRule buildingRule = BuildingRule.ofWorkspace(1, SECRET_TEXT);

        buildingRule.setId(5L);

        assertThat(map(Map.of("id", 5L, "text", SECRET_TEXT), buildingRule)).containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "action", "updated", "ruleId", "5", "scope", "WORKSPACE", "workspaceId", "1", "previousScope",
                "WORKSPACE", "previousWorkspaceId", "3"));
    }

    @Test
    void testDeleteDescribesTheRuleThatWasThere() {
        BuildingRule buildingRule = BuildingRule.ofWorkspace(1, SECRET_TEXT);

        buildingRule.setId(5L);

        when(buildingRuleService.fetchBuildingRule(5)).thenReturn(Optional.of(buildingRule));

        assertThat(map(Map.of("id", 5L), null)).containsExactlyInAnyOrderEntriesOf(
            Map.of("action", "deleted", "ruleId", "5", "scope", "WORKSPACE", "workspaceId", "1"));
    }

    private Map<String, String> map(Map<String, @Nullable Object> arguments, @Nullable Object result) {
        AuditInvocation beforeAuditInvocation = new AuditInvocation(
            BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, arguments, null, null, AuditOutcome.SUCCESS, null);

        Object captured = buildingRuleAuditMapper.capture(beforeAuditInvocation);

        return buildingRuleAuditMapper.map(
            new AuditInvocation(
                BuildingRuleAuditEvents.BUILDING_RULE_CHANGED, arguments, result, captured, AuditOutcome.SUCCESS,
                null));
    }
}
