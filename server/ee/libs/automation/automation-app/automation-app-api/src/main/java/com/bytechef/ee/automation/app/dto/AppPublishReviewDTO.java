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
public record AppPublishReviewDTO(
    long appId, String name, State state, @Nullable String details, @Nullable String sourceSha256,
    @Nullable String needsSha256, boolean needsAcceptedAfterSource, @Nullable String contentKey) {

    public enum State {

        PUBLISHED, LEFT_OUT, CHANGED, SOURCE_UNREAD, WORKFLOW_MISSING, AGENT_MISSING
    }
}
