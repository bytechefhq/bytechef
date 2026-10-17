/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.exception;

import com.bytechef.ee.ai.hub.domain.AiHubToolApprovalRule;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubToolApprovalRuleErrorType extends AbstractErrorType {

    public static final AiHubToolApprovalRuleErrorType TOOL_APPROVAL_RULE_NOT_FOUND =
        new AiHubToolApprovalRuleErrorType(100);

    private AiHubToolApprovalRuleErrorType(int errorKey) {
        super(AiHubToolApprovalRule.class, errorKey);
    }
}
