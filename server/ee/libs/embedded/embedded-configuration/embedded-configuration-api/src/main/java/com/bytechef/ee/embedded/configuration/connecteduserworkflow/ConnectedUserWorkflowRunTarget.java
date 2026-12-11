/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserWorkflowRunTarget(
    String workflowId, long projectDeploymentId, @Nullable String missingConnectionComponentName,
    Map<String, ?> inputs) {

    public ConnectedUserWorkflowRunTarget {
        inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
    }
}
