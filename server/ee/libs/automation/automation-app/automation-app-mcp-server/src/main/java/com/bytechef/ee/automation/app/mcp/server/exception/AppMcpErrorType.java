/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppMcpErrorType extends AbstractErrorType {

    public static final AppMcpErrorType ENVIRONMENT_NOT_SUPPORTED = new AppMcpErrorType(100);
    public static final AppMcpErrorType NOT_PERMITTED = new AppMcpErrorType(101);

    private AppMcpErrorType(int errorKey) {
        super(AppMcpErrorType.class, errorKey);
    }
}
