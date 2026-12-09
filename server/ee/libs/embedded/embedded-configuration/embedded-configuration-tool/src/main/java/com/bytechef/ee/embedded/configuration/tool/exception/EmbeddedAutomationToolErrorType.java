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
public class EmbeddedAutomationToolErrorType extends AbstractErrorType {

    public static final EmbeddedAutomationToolErrorType LIST = new EmbeddedAutomationToolErrorType(100);
    public static final EmbeddedAutomationToolErrorType GET = new EmbeddedAutomationToolErrorType(101);
    public static final EmbeddedAutomationToolErrorType CREATE = new EmbeddedAutomationToolErrorType(102);
    public static final EmbeddedAutomationToolErrorType PUBLISH = new EmbeddedAutomationToolErrorType(103);

    private EmbeddedAutomationToolErrorType(int errorKey) {
        super(EmbeddedAutomationToolErrorType.class, errorKey);
    }
}
