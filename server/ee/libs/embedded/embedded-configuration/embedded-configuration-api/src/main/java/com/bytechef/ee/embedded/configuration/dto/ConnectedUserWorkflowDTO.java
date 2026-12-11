/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserWorkflowDTO(
    String workflowUuid, String name, Status status, String group, @Nullable Instant nextRun,
    @Nullable String lastRunStatus, @Nullable Instant lastRunDate) {

    public enum Status {
        ACTIVE, PAUSED
    }
}
