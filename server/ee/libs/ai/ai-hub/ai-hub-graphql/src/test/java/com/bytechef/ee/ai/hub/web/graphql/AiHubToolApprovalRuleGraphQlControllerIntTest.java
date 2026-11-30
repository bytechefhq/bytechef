/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalRuleFacade;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AiHubGraphQlTestConfiguration.class, AiHubToolApprovalRuleGraphQlController.class
})
@GraphQlTest(
    controllers = AiHubToolApprovalRuleGraphQlController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubToolApprovalRuleGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private AiHubToolApprovalRuleFacade aiHubToolApprovalRuleFacade;

    @Test
    void testRulesResolveTheirModeByName() {
        when(aiHubToolApprovalRuleFacade.getRules(7L))
            .thenReturn(List.of(rule(1L, "deleteProject", AiHubToolApprovalRule.Mode.EXEMPT)));

        GraphQlTester.Response response = graphQlTester
            .document("{ aiHubToolApprovalRules(workspaceId: \"7\") { id toolName mode } }")
            .execute();

        response.path("aiHubToolApprovalRules[0].toolName")
            .entity(String.class)
            .isEqualTo("deleteProject");
        response.path("aiHubToolApprovalRules[0].mode")
            .entity(String.class)
            .isEqualTo("EXEMPT");
    }

    @Test
    void testDefaultToolNames() {
        when(aiHubToolApprovalRuleFacade.getDefaultToolNames()).thenReturn(List.of("deleteProject"));

        graphQlTester.document("{ aiHubToolApprovalDefaultToolNames }")
            .execute()
            .path("aiHubToolApprovalDefaultToolNames")
            .entityList(String.class)
            .containsExactly("deleteProject");
    }

    @Test
    void testCreateRulePassesTheArguments() {
        when(aiHubToolApprovalRuleFacade.createRule(7L, "deleteProject", AiHubToolApprovalRule.Mode.REQUIRE))
            .thenReturn(rule(5L, "deleteProject", AiHubToolApprovalRule.Mode.REQUIRE));

        graphQlTester
            .document(
                "mutation { createAiHubToolApprovalRule(workspaceId: \"7\", toolName: \"deleteProject\", "
                    + "mode: REQUIRE) { id mode } }")
            .execute()
            .path("createAiHubToolApprovalRule.id")
            .entity(String.class)
            .isEqualTo("5");

        verify(aiHubToolApprovalRuleFacade).createRule(7L, "deleteProject", AiHubToolApprovalRule.Mode.REQUIRE);
    }

    @Test
    void testDeleteRuleReturnsTrue() {
        graphQlTester.document("mutation { deleteAiHubToolApprovalRule(workspaceId: \"7\", ruleId: \"42\") }")
            .execute()
            .path("deleteAiHubToolApprovalRule")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiHubToolApprovalRuleFacade).deleteRule(7L, 42L);
    }

    private static AiHubToolApprovalRule rule(long id, String toolName, AiHubToolApprovalRule.Mode mode) {
        AiHubToolApprovalRule aiHubToolApprovalRule = new AiHubToolApprovalRule();

        aiHubToolApprovalRule.setId(id);
        aiHubToolApprovalRule.setMode(mode);
        aiHubToolApprovalRule.setToolName(toolName);
        aiHubToolApprovalRule.setWorkspaceId(7L);

        return aiHubToolApprovalRule;
    }
}
