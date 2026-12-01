/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.config;

import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class ProjectDeploymentOwnershipStub {

    private final Map<ProjectDeploymentOwner, Set<Long>> projectDeploymentIdsByOwner = new ConcurrentHashMap<>();

    public void markOwned(ProjectDeploymentOwner projectDeploymentOwner, long projectDeploymentId) {
        Set<Long> projectDeploymentIds = projectDeploymentIdsByOwner.computeIfAbsent(
            projectDeploymentOwner, owner -> ConcurrentHashMap.newKeySet());

        projectDeploymentIds.add(projectDeploymentId);
    }

    public void clear() {
        projectDeploymentIdsByOwner.clear();
    }

    public String getConditionTemplate(ProjectDeploymentOwner projectDeploymentOwner) {
        Set<Long> projectDeploymentIds = projectDeploymentIdsByOwner.getOrDefault(projectDeploymentOwner, Set.of());

        if (projectDeploymentIds.isEmpty()) {
            return "%1$s = 0";
        }

        return "%1$s IN (" + projectDeploymentIds.stream()
            .map(String::valueOf)
            .collect(Collectors.joining(", ")) + ")";
    }
}
