/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppNeedChoices(
    Map<String, Long> tableIds, Map<String, Long> connectionIds, Map<String, Long> projectDeploymentIds,
    Map<String, Long> apiCollectionIds, Map<String, Long> agentProjectDeploymentIds) {

    public AppNeedChoices {
        tableIds = tableIds == null ? Map.of() : Map.copyOf(tableIds);
        connectionIds = connectionIds == null ? Map.of() : Map.copyOf(connectionIds);
        projectDeploymentIds = projectDeploymentIds == null ? Map.of() : Map.copyOf(projectDeploymentIds);
        apiCollectionIds = apiCollectionIds == null ? Map.of() : Map.copyOf(apiCollectionIds);
        agentProjectDeploymentIds = agentProjectDeploymentIds == null
            ? Map.of() : Map.copyOf(agentProjectDeploymentIds);
    }

    public AppNeedChoices(
        Map<String, Long> tableIds, Map<String, Long> connectionIds, Map<String, Long> projectDeploymentIds,
        Map<String, Long> apiCollectionIds) {

        this(tableIds, connectionIds, projectDeploymentIds, apiCollectionIds, Map.of());
    }

    public static AppNeedChoices empty() {
        return new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of());
    }
}
