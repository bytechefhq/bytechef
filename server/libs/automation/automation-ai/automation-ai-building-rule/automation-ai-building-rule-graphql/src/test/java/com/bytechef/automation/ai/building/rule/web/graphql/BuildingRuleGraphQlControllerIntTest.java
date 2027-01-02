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

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.dto.BuildingRuleGroupDTO;
import com.bytechef.automation.ai.building.rule.facade.BuildingRuleFacade;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = BuildingRuleGraphQlController.class)
@GraphQlTest(
    controllers = BuildingRuleGraphQlController.class,
    properties = "spring.graphql.schema.locations=classpath*:/graphql/")
class BuildingRuleGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private BuildingRuleFacade buildingRuleFacade;

    @Test
    void testBuildingRuleGroups() {
        when(buildingRuleFacade.getBuildingRuleGroups(1, 3L)).thenReturn(
            List.of(
                new BuildingRuleGroupDTO(
                    BuildingRule.Scope.PROJECT, true, List.of(createBuildingRule(BuildingRule.ofProject(3, "rule"))))));

        graphQlTester.document("""
            query {
                buildingRuleGroups(workspaceId: "1", projectId: "3") {
                    scope
                    editable
                    buildingRules { id scope text }
                }
            }
            """)
            .execute()
            .path("buildingRuleGroups")
            .matchesJson("""
                [{
                    "scope": "PROJECT",
                    "editable": true,
                    "buildingRules": [{"id": "5", "scope": "PROJECT", "text": "rule"}]
                }]
                """);
    }

    @Test
    void testOrganizationBuildingRuleGroup() {
        when(buildingRuleFacade.getOrganizationBuildingRuleGroup()).thenReturn(
            new BuildingRuleGroupDTO(
                BuildingRule.Scope.ORGANIZATION, true,
                List.of(createBuildingRule(BuildingRule.ofOrganization("rule")))));

        graphQlTester.document("""
            query {
                organizationBuildingRuleGroup {
                    scope
                    editable
                    buildingRules { id scope text }
                }
            }
            """)
            .execute()
            .path("organizationBuildingRuleGroup")
            .matchesJson("""
                {
                    "scope": "ORGANIZATION",
                    "editable": true,
                    "buildingRules": [{"id": "5", "scope": "ORGANIZATION", "text": "rule"}]
                }
                """);
    }

    @Test
    void testUserBuildingRuleGroup() {
        when(buildingRuleFacade.getUserBuildingRuleGroup()).thenReturn(
            new BuildingRuleGroupDTO(
                BuildingRule.Scope.USER, true, List.of(createBuildingRule(BuildingRule.ofUser(7, "rule")))));

        graphQlTester.document("query { userBuildingRuleGroup { buildingRules { text } } }")
            .execute()
            .path("userBuildingRuleGroup.buildingRules[0].text")
            .entity(String.class)
            .isEqualTo("rule");
    }

    @Test
    void testCreateBuildingRule() {
        when(buildingRuleFacade.createBuildingRule(BuildingRule.Scope.WORKSPACE, 1L, null, "rule"))
            .thenReturn(createBuildingRule(BuildingRule.ofWorkspace(1, "rule")));

        graphQlTester.document("""
            mutation {
                createBuildingRule(input: {scope: WORKSPACE, workspaceId: "1", text: "rule"}) { id scope text }
            }
            """)
            .execute()
            .path("createBuildingRule.scope")
            .entity(String.class)
            .isEqualTo("WORKSPACE");
    }

    @Test
    void testUpdateAndDeleteBuildingRule() {
        when(buildingRuleFacade.updateBuildingRule(5, "changed"))
            .thenReturn(createBuildingRule(BuildingRule.ofUser(7, "changed")));

        graphQlTester.document("""
            mutation {
                updateBuildingRule(id: "5", text: "changed") { text }
                deleteBuildingRule(id: "5")
            }
            """)
            .execute()
            .path("updateBuildingRule.text")
            .entity(String.class)
            .isEqualTo("changed")
            .path("deleteBuildingRule")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(buildingRuleFacade).deleteBuildingRule(5);
    }

    @Test
    void testSuggestionsSwitch() {
        when(buildingRuleFacade.isSuggestionsEnabled()).thenReturn(true);
        when(buildingRuleFacade.updateSuggestionsEnabled(false)).thenReturn(false);

        graphQlTester.document("query { buildingRuleSuggestionsEnabled }")
            .execute()
            .path("buildingRuleSuggestionsEnabled")
            .entity(Boolean.class)
            .isEqualTo(true);
        graphQlTester.document("mutation { updateBuildingRuleSuggestionsEnabled(enabled: false) }")
            .execute()
            .path("updateBuildingRuleSuggestionsEnabled")
            .entity(Boolean.class)
            .isEqualTo(false);
    }

    private static BuildingRule createBuildingRule(BuildingRule buildingRule) {
        buildingRule.setId(5L);

        return buildingRule;
    }
}
