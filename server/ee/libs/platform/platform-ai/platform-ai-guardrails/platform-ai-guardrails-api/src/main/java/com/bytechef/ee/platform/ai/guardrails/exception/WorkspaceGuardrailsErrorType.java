/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.exception;

import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkspaceGuardrailsErrorType extends AbstractErrorType {

    public static final WorkspaceGuardrailsErrorType BLOCKED_TERM_TOO_LONG = new WorkspaceGuardrailsErrorType(100);
    public static final WorkspaceGuardrailsErrorType TOO_MANY_BLOCKED_TERMS = new WorkspaceGuardrailsErrorType(101);

    private WorkspaceGuardrailsErrorType(int errorKey) {
        super(WorkspaceGuardrailsSettings.class, errorKey);
    }
}
