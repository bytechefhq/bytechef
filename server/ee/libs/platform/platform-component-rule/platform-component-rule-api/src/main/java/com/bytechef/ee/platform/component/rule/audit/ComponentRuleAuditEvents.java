/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.audit;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ComponentRuleAuditEvents {

    public static final String COMPONENT_RULE_APPROVAL_DECIDED = "COMPONENT_RULE_APPROVAL_DECIDED";
    public static final String COMPONENT_RULE_CHANGED = "COMPONENT_RULE_CHANGED";
    public static final String COMPONENT_RULE_MATCHED = "COMPONENT_RULE_MATCHED";
    public static final String COMPONENT_RULE_SETTINGS_UPDATED = "COMPONENT_RULE_SETTINGS_UPDATED";

    private ComponentRuleAuditEvents() {
    }
}
