/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.copilot.util.Mode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum ComponentRuleAgentType implements AgentType {

    COMPONENT_RULE_ASK(ComponentRuleCopilotSource.COMPONENT_RULE, Mode.ASK),
    COMPONENT_RULE_BUILD(ComponentRuleCopilotSource.COMPONENT_RULE, Mode.BUILD);

    private final String key;

    ComponentRuleAgentType(ComponentRuleCopilotSource source, Mode mode) {
        this(source.agentId(mode));
    }

    ComponentRuleAgentType(String key) {
        this.key = key;
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public boolean isFallback() {
        return false;
    }
}
