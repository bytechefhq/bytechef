/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ListComponentRulesToolCallbackIntTest extends AbstractComponentRuleToolIntTest {

    private ListComponentRulesToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new ListComponentRulesToolCallback(componentRuleFacade);
    }

    @Test
    void testCallReturnsTheSessionWorkspaceRulesPlusTenantWideAndExcludesOtherWorkspaces() throws Exception {
        ComponentRule ownWorkspaceComponentRule = saveComponentRule(WORKSPACE_ID);
        ComponentRule tenantWideComponentRule = saveComponentRule(null);

        saveComponentRule(OTHER_WORKSPACE_ID);

        String result = toolCallback.call("{}", toolContext(WORKSPACE_ID));

        assertThat(ids(componentRules(jsonMapper.readTree(result))))
            .containsExactlyInAnyOrder(ownWorkspaceComponentRule.getId(), tenantWideComponentRule.getId());
    }

    @Test
    void testCallNarrowsToTenantWideOnlyWhenWorkspaceIsUnresolvable() throws Exception {
        saveComponentRule(WORKSPACE_ID);

        ComponentRule tenantWideComponentRule = saveComponentRule(null);

        String result = toolCallback.call("{}");

        assertThat(ids(componentRules(jsonMapper.readTree(result)))).containsExactly(tenantWideComponentRule.getId());
    }

    @Test
    void testCallListsOnlyTheRulesForEveryWorkspaceFromTheOrganizationPage() throws Exception {
        saveComponentRule(WORKSPACE_ID);

        ComponentRule tenantWideComponentRule = saveComponentRule(null);

        String result = toolCallback.call("{}", organizationToolContext(WORKSPACE_ID));

        assertThat(ids(componentRules(jsonMapper.readTree(result)))).containsExactly(tenantWideComponentRule.getId());
    }

    @Test
    void testCallSummaryCarriesWorkspaceIdSoTheModelCanTellRulesApart() throws Exception {
        saveComponentRule(WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call("{}", toolContext(WORKSPACE_ID)));

        JsonNode summaryNode = componentRules(node).get(0);

        assertThat(summaryNode.get("workspaceId")
            .asLong()).isEqualTo(WORKSPACE_ID);
    }

    @Test
    void testCallSummaryWorkspaceIdIsNullForATenantWideRule() throws Exception {
        saveComponentRule(null);

        JsonNode node = jsonMapper.readTree(toolCallback.call("{}", toolContext(WORKSPACE_ID)));

        JsonNode summaryNode = componentRules(node).get(0);

        assertThat(summaryNode.get("workspaceId")
            .isNull()).isTrue();
    }

    @Test
    void testCallTellsTheChannelsOfOneComponentApart() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        componentRule.setRuleAction(RuleAction.REQUIRE_APPROVAL);
        componentRule.setApprovalChannels(
            List.of(
                new ComponentRuleApprovalChannel("twilio", 1, "smsApprovalChannel", Map.of(), 1L),
                new ComponentRuleApprovalChannel("twilio", 1, "whatsAppApprovalChannel", Map.of(), 1L)));

        componentRuleFacade.saveComponentRule(componentRule);

        JsonNode node = jsonMapper.readTree(toolCallback.call("{}", toolContext(WORKSPACE_ID)));

        JsonNode summaryNode = componentRules(node).get(0);

        assertThat(summaryNode.get("approvalChannels")
            .toString()).isEqualTo("[\"twilio/smsApprovalChannel\",\"twilio/whatsAppApprovalChannel\"]");
    }

    @Test
    void testCallReturnsTheObserveModeOfTheWorkspace() throws Exception {
        assertThat(observeMode(toolCallback.call("{}", toolContext(WORKSPACE_ID)))).isFalse();

        enableObserveMode(WORKSPACE_ID);

        assertThat(observeMode(toolCallback.call("{}", toolContext(WORKSPACE_ID)))).isTrue();
        assertThat(observeMode(toolCallback.call("{}", toolContext(OTHER_WORKSPACE_ID)))).isFalse();
        assertThat(observeMode(toolCallback.call("{}", organizationToolContext(WORKSPACE_ID)))).isFalse();
    }

    private static JsonNode componentRules(JsonNode node) {
        return node.get("componentRules");
    }

    private static List<Long> ids(JsonNode arrayNode) {
        List<Long> ids = new ArrayList<>();

        for (JsonNode itemNode : arrayNode) {
            JsonNode idNode = itemNode.get("id");

            ids.add(idNode.asLong());
        }

        return ids;
    }
}
