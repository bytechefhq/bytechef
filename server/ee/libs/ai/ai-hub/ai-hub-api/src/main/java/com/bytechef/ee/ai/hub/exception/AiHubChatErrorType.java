/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.exception;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubChatErrorType extends AbstractErrorType {

    public static final AiHubChatErrorType CHAT_NOT_FOUND = new AiHubChatErrorType(100);
    public static final AiHubChatErrorType NO_IN_FLIGHT_RUN = new AiHubChatErrorType(101);
    public static final AiHubChatErrorType CHAT_ALREADY_EXISTS = new AiHubChatErrorType(102);
    public static final AiHubChatErrorType TURN_IN_FLIGHT = new AiHubChatErrorType(103);
    public static final AiHubChatErrorType MESSAGE_ALREADY_REMOVED = new AiHubChatErrorType(104);
    public static final AiHubChatErrorType CONVERSATION_CHANGED = new AiHubChatErrorType(105);
    public static final AiHubChatErrorType GENERATE_TITLE = new AiHubChatErrorType(106);
    public static final AiHubChatErrorType CHAT_DELETED = new AiHubChatErrorType(107);
    public static final AiHubChatErrorType WORKFLOW_APPROVAL_NOT_FOUND = new AiHubChatErrorType(108);
    public static final AiHubChatErrorType WORKFLOW_APPROVAL_REFUSED = new AiHubChatErrorType(109);
    public static final AiHubChatErrorType WORKFLOW_APPROVAL_NOT_SUBMITTED = new AiHubChatErrorType(110);
    public static final AiHubChatErrorType CHAT_NOT_SHAREABLE = new AiHubChatErrorType(111);
    public static final AiHubChatErrorType UNSUPPORTED_VISIBILITY = new AiHubChatErrorType(112);
    public static final AiHubChatErrorType INVALID_GRANTEE = new AiHubChatErrorType(113);

    private AiHubChatErrorType(int errorKey) {
        super(AiHubChat.class, errorKey);
    }
}
