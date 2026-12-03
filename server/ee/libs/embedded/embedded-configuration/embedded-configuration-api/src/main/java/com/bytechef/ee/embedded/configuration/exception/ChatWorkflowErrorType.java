/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.exception;

import com.bytechef.ee.embedded.configuration.dto.ChatWorkflowDTO;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ChatWorkflowErrorType extends AbstractErrorType {

    public static final ChatWorkflowErrorType CONFIRMATION_INVALID = new ChatWorkflowErrorType(100);
    public static final ChatWorkflowErrorType HOST_APP_NOT_CONFIGURED = new ChatWorkflowErrorType(101);
    public static final ChatWorkflowErrorType LIMIT_REACHED = new ChatWorkflowErrorType(103);
    public static final ChatWorkflowErrorType CHAT_WORKFLOW_NOT_FOUND = new ChatWorkflowErrorType(104);
    public static final ChatWorkflowErrorType PROTECTED_INPUT_USED = new ChatWorkflowErrorType(106);

    private ChatWorkflowErrorType(int errorKey) {
        super(ChatWorkflowDTO.class, errorKey);
    }
}
