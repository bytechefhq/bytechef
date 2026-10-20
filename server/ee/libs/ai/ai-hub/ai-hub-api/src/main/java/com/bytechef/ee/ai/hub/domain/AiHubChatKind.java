/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AiHubChatKind {

    STANDARD,

    WORKFLOW_CHAT;

    public boolean isWebhookBridged() {
        return this == WORKFLOW_CHAT;
    }
}
