/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
}
