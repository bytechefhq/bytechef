/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.dto;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record EnvironmentPromotionResult(
    long targetId, boolean created, @Nullable String targetUrl, List<Long> unresolvedConnectionIds,
    List<String> warnings, List<String> promotedDependencies) {

    public EnvironmentPromotionResult {
        unresolvedConnectionIds = List.copyOf(unresolvedConnectionIds);
        warnings = List.copyOf(warnings);
        promotedDependencies = List.copyOf(promotedDependencies);
    }

    public EnvironmentPromotionResult(
        long targetId, boolean created, @Nullable String targetUrl, List<Long> unresolvedConnectionIds,
        List<String> warnings) {

        this(targetId, created, targetUrl, unresolvedConnectionIds, warnings, List.of());
    }

    /**
     * Returns a copy that lists the dependencies promoted with this resource, as {@code resourceType:sourceId}, and has
     * the given warnings appended after its own.
     */
    public EnvironmentPromotionResult withDependencies(List<String> promotedDependencies, List<String> extraWarnings) {
        List<String> allWarnings = new ArrayList<>(warnings);

        allWarnings.addAll(extraWarnings);

        return new EnvironmentPromotionResult(
            targetId, created, targetUrl, unresolvedConnectionIds, allWarnings, promotedDependencies);
    }
}
