/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ComponentRuleInputUtils {

    private ComponentRuleInputUtils() {
    }

    static void checkPhaseSupportsRuleAction(RulePhase phase, RuleAction ruleAction) {
        if (phase == RulePhase.AFTER && ruleAction != RuleAction.TAG) {
            throw new IllegalArgumentException(
                "A rule evaluated in the AFTER phase must use TAG — the tool has already run, so neither a "
                    + "block nor an approval can prevent anything.");
        }
    }

    static RulePhase toPhase(@Nullable String phase) {
        if (StringUtils.isBlank(phase)) {
            throw new IllegalArgumentException("phase is required (BEFORE or AFTER)");
        }

        try {
            return RulePhase.valueOf(phase);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("phase must be BEFORE or AFTER, got '" + phase + "'", exception);
        }
    }

    static RuleAction toRuleAction(@Nullable String ruleAction) {
        if (StringUtils.isBlank(ruleAction)) {
            throw new IllegalArgumentException("ruleAction is required (BLOCK, TAG or REQUIRE_APPROVAL)");
        }

        try {
            return RuleAction.valueOf(ruleAction);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                "ruleAction must be BLOCK, TAG or REQUIRE_APPROVAL, got '" + ruleAction + "'", exception);
        }
    }
}
