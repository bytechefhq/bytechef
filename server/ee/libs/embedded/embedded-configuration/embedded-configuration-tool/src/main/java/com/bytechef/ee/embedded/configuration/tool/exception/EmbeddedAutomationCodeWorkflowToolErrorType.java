/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedAutomationCodeWorkflowToolErrorType extends AbstractErrorType {

    public static final EmbeddedAutomationCodeWorkflowToolErrorType CREATE =
        new EmbeddedAutomationCodeWorkflowToolErrorType(100);
    public static final EmbeddedAutomationCodeWorkflowToolErrorType UPDATE_SOURCE =
        new EmbeddedAutomationCodeWorkflowToolErrorType(101);
    public static final EmbeddedAutomationCodeWorkflowToolErrorType GET_SOURCE =
        new EmbeddedAutomationCodeWorkflowToolErrorType(102);
    public static final EmbeddedAutomationCodeWorkflowToolErrorType LIST =
        new EmbeddedAutomationCodeWorkflowToolErrorType(103);
    public static final EmbeddedAutomationCodeWorkflowToolErrorType UNSUPPORTED_LANGUAGE =
        new EmbeddedAutomationCodeWorkflowToolErrorType(104);

    private EmbeddedAutomationCodeWorkflowToolErrorType(int errorKey) {
        super(EmbeddedAutomationCodeWorkflowToolErrorType.class, errorKey);
    }
}
