/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppChatDTO(
    String agentLabel, boolean remembers, @Nullable AppConversationDTO conversation, int maxMessageLength,
    AppChatFileLimitsDTO files) {
}
