/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ChatWorkflowRunTarget(
    String workflowId, long projectDeploymentId, @Nullable String missingConnectionComponentName,
    Map<String, ?> inputs) {

    public ChatWorkflowRunTarget {
        inputs = Map.copyOf(inputs);
    }
}
