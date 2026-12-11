/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserRun(
    long connectedUserId, String externalUserId, Environment environment, @Nullable String agentWorkflowUuid) {

    public ConnectedUserRun {
        Objects.requireNonNull(externalUserId, "externalUserId");
        Objects.requireNonNull(environment, "environment");
    }
}
