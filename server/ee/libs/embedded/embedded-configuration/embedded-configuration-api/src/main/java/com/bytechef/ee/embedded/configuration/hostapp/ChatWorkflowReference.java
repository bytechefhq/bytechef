/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ChatWorkflowReference(
    String workflowUuid, String workflowId, long projectId, long projectDeploymentId, String chatId,
    boolean enabled, @Nullable Instant createdDate) {

    public ChatWorkflowReference {
        Objects.requireNonNull(workflowUuid, "workflowUuid");
        Objects.requireNonNull(workflowId, "workflowId");
        Objects.requireNonNull(chatId, "chatId");
    }
}
