/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.exception;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubToolApprovalErrorType extends AbstractErrorType {

    public static final AiHubToolApprovalErrorType TOOL_APPROVAL_NOT_FOUND = new AiHubToolApprovalErrorType(100);
    public static final AiHubToolApprovalErrorType TOOL_APPROVAL_ALREADY_DECIDED = new AiHubToolApprovalErrorType(101);
    public static final AiHubToolApprovalErrorType TOOL_APPROVAL_SUPERSEDED = new AiHubToolApprovalErrorType(102);
    public static final AiHubToolApprovalErrorType TOOL_APPROVAL_EXPIRED = new AiHubToolApprovalErrorType(103);
    public static final AiHubToolApprovalErrorType TOOL_APPROVAL_PENDING = new AiHubToolApprovalErrorType(104);

    private AiHubToolApprovalErrorType(int errorKey) {
        super(AiHubToolApproval.class, errorKey);
    }
}
