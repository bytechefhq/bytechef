/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ComponentRuleErrorType extends AbstractErrorType {

    public static final ComponentRuleErrorType BLOCK_AFTER_UNSUPPORTED = new ComponentRuleErrorType(100);
    public static final ComponentRuleErrorType INVALID_CONDITION = new ComponentRuleErrorType(101);
    public static final ComponentRuleErrorType COMPONENT_RULE_NOT_FOUND = new ComponentRuleErrorType(102);
    public static final ComponentRuleErrorType APPROVAL_AFTER_UNSUPPORTED = new ComponentRuleErrorType(103);
    public static final ComponentRuleErrorType INVALID_APPROVAL_EXPIRY = new ComponentRuleErrorType(104);
    public static final ComponentRuleErrorType INVALID_APPROVAL_CHANNEL = new ComponentRuleErrorType(105);

    private ComponentRuleErrorType(int errorKey) {
        super(ComponentRule.class, errorKey);
    }
}
