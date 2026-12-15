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
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class UpdateComponentRuleToolCallbackIntTest extends AbstractComponentRuleToolIntTest {

    private UpdateComponentRuleToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new UpdateComponentRuleToolCallback(componentRuleFacade);
    }

    @Test
    void testCallChangesOnlyTheGivenFields() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        JsonNode node = update(
            componentRule, "\"ruleAction\": \"BLOCK\", \"condition\": \"1 == 1\"", toolContext(WORKSPACE_ID));

        JsonNode appliesToNode = node.get("appliesTo");

        assertThat(appliesToNode.asText()).isEqualTo("THIS_WORKSPACE");

        ComponentRule updatedComponentRule = getComponentRule(componentRule);

        assertThat(updatedComponentRule.getRuleAction()).isEqualTo(RuleAction.BLOCK);
        assertThat(updatedComponentRule.getCondition()).isEqualTo("1 == 1");
        assertThat(updatedComponentRule.getPhase()).isEqualTo(RulePhase.BEFORE);
        assertThat(updatedComponentRule.getToolName()).isEqualTo("sendMessage");
        assertThat(updatedComponentRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
        assertThat(updatedComponentRule.isEnabled()).isTrue();
    }

    @Test
    void testCallReportsThatObserveModeIsOn() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        enableObserveMode(WORKSPACE_ID);

        JsonNode node = update(componentRule, "\"ruleAction\": \"BLOCK\"", toolContext(WORKSPACE_ID));

        JsonNode observeModeNode = node.get("observeMode");

        assertThat(observeModeNode.asBoolean()).isTrue();
    }

    @Test
    void testCallDisablesARuleAndWidensItToAllTools() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        update(componentRule, "\"enabled\": false, \"allTools\": true", toolContext(WORKSPACE_ID));

        ComponentRule updatedComponentRule = getComponentRule(componentRule);

        assertThat(updatedComponentRule.isEnabled()).isFalse();
        assertThat(updatedComponentRule.getToolName()).isNull();
    }

    @Test
    void testCallKeepsApprovalChannelsUntilTheRuleStopsRequiringApproval() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        componentRule.setRuleAction(RuleAction.REQUIRE_APPROVAL);
        componentRule.setApprovalChannels(
            List.of(new ComponentRuleApprovalChannel("slack", 1, "approvalChannel", Map.of(), null)));

        componentRule = componentRuleRepository.save(componentRule);

        update(componentRule, "\"strict\": true", toolContext(WORKSPACE_ID));

        assertThat(getComponentRule(componentRule).getApprovalChannels()).hasSize(1);

        update(componentRule, "\"ruleAction\": \"TAG\"", toolContext(WORKSPACE_ID));

        assertThat(getComponentRule(componentRule).getApprovalChannels()).isEmpty();
    }

    @Test
    void testCallChangesARuleForEveryWorkspaceFromTheOrganizationPage() throws Exception {
        ComponentRule componentRule = saveComponentRule(null);

        JsonNode node = update(componentRule, "\"enabled\": false", organizationToolContext(WORKSPACE_ID));

        JsonNode appliesToNode = node.get("appliesTo");
        ComponentRule updatedComponentRule = getComponentRule(componentRule);

        assertThat(appliesToNode.asText()).isEqualTo("EVERY_WORKSPACE");
        assertThat(updatedComponentRule.isEnabled()).isFalse();
        assertThat(updatedComponentRule.getWorkspaceId()).isNull();
    }

    @Test
    void testCallRefusesARuleForEveryWorkspaceFromAWorkspace() throws Exception {
        assertRefused(saveComponentRule(null), toolContext(WORKSPACE_ID), "applies to every workspace");
    }

    @Test
    void testCallRefusesAWorkspaceRuleFromTheOrganizationPage() throws Exception {
        assertRefused(
            saveComponentRule(WORKSPACE_ID), organizationToolContext(WORKSPACE_ID), "belongs to one workspace");
    }

    @Test
    void testCallRefusesARuleOfAnotherWorkspace() throws Exception {
        assertRefused(saveComponentRule(OTHER_WORKSPACE_ID), toolContext(WORKSPACE_ID), "was found here");
    }

    @Test
    void testCallRefusesWithoutAWorkspace() throws Exception {
        assertRefused(saveComponentRule(null), new ToolContext(Map.of()), "Workspace context unavailable");
    }

    @Test
    void testCallRejectsABlockRuleInTheAfterPhase() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        JsonNode node = update(
            componentRule, "\"phase\": \"AFTER\", \"ruleAction\": \"BLOCK\"", toolContext(WORKSPACE_ID));

        JsonNode errorNode = node.get("error");

        assertThat(errorNode.asText()).contains("AFTER");
        assertThat(getComponentRule(componentRule).getPhase()).isEqualTo(RulePhase.BEFORE);
    }

    @Test
    void testCallRejectsAnInvalidCondition() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        JsonNode node = update(componentRule, "\"condition\": \"1 ==\"", toolContext(WORKSPACE_ID));

        assertThat(node.has("error")).isTrue();
        assertThat(getComponentRule(componentRule).getCondition()).isEqualTo("true");
    }

    @Test
    void testCallRejectsAnUpdateThatChangesNothing() throws Exception {
        ComponentRule componentRule = saveComponentRule(WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(
            toolCallback.call("{\"componentRuleId\": " + componentRule.getId() + "}", toolContext(WORKSPACE_ID)));

        JsonNode errorNode = node.get("error");

        assertThat(errorNode.asText()).contains("at least one field");
    }

    private void assertRefused(ComponentRule componentRule, ToolContext toolContext, String expectedMessage)
        throws Exception {

        JsonNode node = update(componentRule, "\"enabled\": false", toolContext);

        JsonNode errorNode = node.get("error");

        assertThat(errorNode.asText()).contains(expectedMessage);
        assertThat(getComponentRule(componentRule).isEnabled()).isTrue();
    }

    private ComponentRule getComponentRule(ComponentRule componentRule) {
        return componentRuleRepository.findById(componentRule.getId())
            .orElseThrow();
    }

    private JsonNode update(ComponentRule componentRule, String fields, ToolContext toolContext) throws Exception {
        String input = "{\"componentRuleId\": " + componentRule.getId() + ", " + fields + "}";

        return jsonMapper.readTree(toolCallback.call(input, toolContext));
    }
}
