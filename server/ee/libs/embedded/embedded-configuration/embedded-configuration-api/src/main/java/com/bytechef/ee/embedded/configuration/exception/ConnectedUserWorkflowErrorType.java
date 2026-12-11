/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.exception;

import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ConnectedUserWorkflowErrorType extends AbstractErrorType {

    public static final ConnectedUserWorkflowErrorType CONFIRMATION_INVALID = new ConnectedUserWorkflowErrorType(100);
    public static final ConnectedUserWorkflowErrorType TOOL_NOT_CONFIGURED = new ConnectedUserWorkflowErrorType(101);
    public static final ConnectedUserWorkflowErrorType LIMIT_REACHED = new ConnectedUserWorkflowErrorType(103);
    public static final ConnectedUserWorkflowErrorType CONNECTED_USER_WORKFLOW_NOT_FOUND =
        new ConnectedUserWorkflowErrorType(104);

    private ConnectedUserWorkflowErrorType(int errorKey) {
        super(ConnectedUserWorkflowDTO.class, errorKey);
    }
}
