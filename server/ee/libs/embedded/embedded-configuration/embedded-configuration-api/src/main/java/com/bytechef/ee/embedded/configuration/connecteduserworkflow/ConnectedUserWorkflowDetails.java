/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserWorkflowDetails(
    String name, @Nullable Instant nextRun, @Nullable String lastRunStatus, @Nullable Instant lastRunDate) {

    public ConnectedUserWorkflowDetails(String name, @Nullable Instant nextRun, @Nullable String lastRunStatus) {
        this(name, nextRun, lastRunStatus, null);
    }
}
