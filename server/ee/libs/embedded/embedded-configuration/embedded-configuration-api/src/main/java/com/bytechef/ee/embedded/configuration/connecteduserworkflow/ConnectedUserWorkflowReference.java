/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserWorkflowReference(
    String workflowUuid, String workflowId, long projectId, long projectDeploymentId, String group,
    boolean enabled, @Nullable Instant createdDate) {

    public ConnectedUserWorkflowReference {
        Objects.requireNonNull(workflowUuid, "workflowUuid");
        Objects.requireNonNull(workflowId, "workflowId");
        Objects.requireNonNull(group, "group");
    }
}
