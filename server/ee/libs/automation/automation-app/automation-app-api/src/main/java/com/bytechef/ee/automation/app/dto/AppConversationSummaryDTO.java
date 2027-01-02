/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.time.Instant;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationSummaryDTO(String id, String title, Instant lastMessageDate, boolean isRunning) {
}
