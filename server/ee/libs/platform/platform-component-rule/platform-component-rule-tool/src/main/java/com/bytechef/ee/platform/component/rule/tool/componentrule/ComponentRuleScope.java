/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ComponentRuleScope(@Nullable Long workspaceId) {

    public static final String ORGANIZATION_RULE_LEVEL = "ORGANIZATION";
    public static final String TOOL_CONTEXT_RULE_LEVEL_KEY = "bytechef.componentRuleTool.ruleLevel";

    static final String UNAVAILABLE_MESSAGE =
        "Workspace context unavailable - open this chat from the AI Hub or the Agent Rules page of a workspace.";

    static @Nullable ComponentRuleScope fetchScope(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> context = toolContext.getContext();

        if (ORGANIZATION_RULE_LEVEL.equals(context.get(TOOL_CONTEXT_RULE_LEVEL_KEY))) {
            return new ComponentRuleScope(null);
        }

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null || invocationContext.workspaceId() == null) {
            return null;
        }

        return new ComponentRuleScope(invocationContext.workspaceId());
    }

    boolean owns(ComponentRule componentRule) {
        return Objects.equals(workspaceId, componentRule.getWorkspaceId());
    }

    String appliesTo() {
        return workspaceId == null ? "EVERY_WORKSPACE" : "THIS_WORKSPACE";
    }
}
