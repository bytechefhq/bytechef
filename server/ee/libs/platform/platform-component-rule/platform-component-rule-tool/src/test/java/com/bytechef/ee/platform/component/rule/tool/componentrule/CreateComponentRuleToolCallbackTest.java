/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CreateComponentRuleToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final ComponentRuleFacade componentRuleFacade = mock(ComponentRuleFacade.class);
    private final CreateComponentRuleToolCallback toolCallback =
        new CreateComponentRuleToolCallback(componentRuleFacade);

    @Test
    void testCallReturnsErrorAndWritesNothingWhenWorkspaceIsUnresolvable() throws Exception {
        String input =
            """
                {"componentName": "slack", "toolName": "sendMessage", "phase": "BEFORE", "ruleAction": "TAG",
                 "condition": "true"}""";

        String result = toolCallback.call(input);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");

        verify(componentRuleFacade, never()).saveComponentRule(any());
    }

    @Test
    void testCallInputSchemaHasNoWorkspaceIdField() {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).doesNotContain("workspaceId");
    }
}
