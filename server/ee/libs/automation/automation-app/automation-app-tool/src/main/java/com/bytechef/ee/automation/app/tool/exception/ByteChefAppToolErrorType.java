/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ByteChefAppToolErrorType extends AbstractErrorType {

    public static final ByteChefAppToolErrorType TOOL_REFUSED = new ByteChefAppToolErrorType(100);
    public static final ByteChefAppToolErrorType TOOL_FAILED = new ByteChefAppToolErrorType(101);

    private ByteChefAppToolErrorType(int errorKey) {
        super(ByteChefAppToolErrorType.class, errorKey);
    }
}
