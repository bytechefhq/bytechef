/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.dto;

import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AiHubChatStatusDTO(
    String threadId, long eventVersion, @Nullable String activeRunId, @Nullable Long activeRunUserId,
    boolean pendingApproval) {
}
