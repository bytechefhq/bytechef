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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CreateComponentRuleToolCallbackIntTest extends AbstractComponentRuleToolIntTest {

    @Test
    void testCallPersistsARuleScopedToTheSessionWorkspace() throws Exception {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "TAG",
                 "condition": "true"}""";

        JsonNode node = jsonMapper.readTree(toolCallback.call(input, toolContext(WORKSPACE_ID)));

        JsonNode componentRuleIdNode = node.get("componentRuleId");

        Optional<ComponentRule> componentRuleOptional = componentRuleRepository.findById(
            componentRuleIdNode.asLong());

        assertThat(componentRuleOptional)
            .hasValueSatisfying(componentRule -> {
                assertThat(componentRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
                assertThat(componentRule.getComponentName()).isEqualTo("slack");
                assertThat(componentRule.getToolName()).isEqualTo("sendMessage");
            });
    }

    @Test
    void testCallPersistsARuleForEveryWorkspaceFromTheOrganizationPage() throws Exception {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "TAG",
                 "condition": "true"}""";

        JsonNode node = jsonMapper.readTree(toolCallback.call(input, organizationToolContext(WORKSPACE_ID)));

        JsonNode appliesToNode = node.get("appliesTo");
        JsonNode componentRuleIdNode = node.get("componentRuleId");

        Optional<ComponentRule> componentRuleOptional = componentRuleRepository.findById(
            componentRuleIdNode.asLong());

        assertThat(appliesToNode.asText()).isEqualTo("EVERY_WORKSPACE");
        assertThat(componentRuleOptional)
            .hasValueSatisfying(componentRule -> assertThat(componentRule.getWorkspaceId()).isNull());
    }

    @Test
    void testCallStoresARequireApprovalRuleAsStrict() throws Exception {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE",
                 "ruleAction": "REQUIRE_APPROVAL", "condition": "true", "strict": true}""";

        JsonNode node = jsonMapper.readTree(toolCallback.call(input, toolContext(WORKSPACE_ID)));

        JsonNode componentRuleIdNode = node.get("componentRuleId");

        Optional<ComponentRule> componentRuleOptional = componentRuleRepository.findById(
            componentRuleIdNode.asLong());

        assertThat(componentRuleOptional)
            .hasValueSatisfying(componentRule -> {
                assertThat(componentRule.getRuleAction()).isEqualTo(RuleAction.REQUIRE_APPROVAL);
                assertThat(componentRule.isStrict()).isTrue();
                assertThat(componentRule.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
            });
    }

    @Test
    void testCallReportsThatObserveModeIsOn() {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "BLOCK",
                 "condition": "true"}""";

        assertThat(observeMode(toolCallback.call(input, toolContext(WORKSPACE_ID)))).isFalse();

        enableObserveMode(WORKSPACE_ID);

        assertThat(observeMode(toolCallback.call(input, toolContext(WORKSPACE_ID)))).isTrue();
    }

    @Test
    void testCallRejectsABlockRuleInTheAfterPhase() {
        assertRejectedWithoutWriting(
            """
                {"componentName": "slack", "phase": "AFTER", "ruleAction": "BLOCK", "condition": "true"}""",
            "AFTER");
    }

    @Test
    void testCallRejectsARequireApprovalRuleInTheAfterPhase() {
        assertRejectedWithoutWriting(
            """
                {"componentName": "slack", "phase": "AFTER", "ruleAction": "REQUIRE_APPROVAL",
                 "condition": "true"}""",
            "AFTER");
    }

    @Test
    void testCallRejectsAnUnrecognizedPhase() {
        assertRejectedWithoutWriting(
            """
                {"componentName": "slack", "phase": "FOO", "ruleAction": "TAG", "condition": "true"}""",
            "FOO");
    }

    @Test
    void testCallWritesNothingWithoutAWorkspace() throws Exception {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "TAG",
                 "condition": "true"}""";

        JsonNode node = jsonMapper.readTree(toolCallback.call(input));

        JsonNode errorNode = node.get("error");

        assertThat(errorNode.asText()).contains("Workspace context unavailable");
        assertThat(componentRuleRepository.count()).isZero();
    }

    @Test
    void testInputSchemaHasNoWorkspaceIdField() {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).doesNotContain("workspaceId");
    }

    private void assertRejectedWithoutWriting(String input, String expectedMessage) {
        CreateComponentRuleToolCallback toolCallback = new CreateComponentRuleToolCallback(componentRuleFacade);

        String result = toolCallback.call(input, toolContext(WORKSPACE_ID));

        assertThat(result).containsIgnoringCase(expectedMessage);
        assertThat(componentRuleRepository.count()).isZero();
    }
}
