/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ExistingTargetConnections {

    private final Map<Long, List<Long>> targetConnectionIdsBySourceConnectionId = new HashMap<>();

    public void add(long sourceConnectionId, long targetConnectionId) {
        List<Long> targetConnectionIds = targetConnectionIdsBySourceConnectionId.computeIfAbsent(
            sourceConnectionId, id -> new ArrayList<>());

        if (!targetConnectionIds.contains(targetConnectionId)) {
            targetConnectionIds.add(targetConnectionId);
        }
    }

    public void addAll(ExistingTargetConnections existingTargetConnections) {
        Map<Long, List<Long>> addedTargetConnectionIds =
            existingTargetConnections.targetConnectionIdsBySourceConnectionId;

        for (Map.Entry<Long, List<Long>> entry : addedTargetConnectionIds.entrySet()) {
            for (Long targetConnectionId : entry.getValue()) {
                add(entry.getKey(), targetConnectionId);
            }
        }
    }

    public List<Long> getTargetConnectionIds(long sourceConnectionId) {
        return List.copyOf(targetConnectionIdsBySourceConnectionId.getOrDefault(sourceConnectionId, List.of()));
    }

    @Nullable
    public Long findFirstTargetConnectionId(long sourceConnectionId) {
        List<Long> targetConnectionIds = getTargetConnectionIds(sourceConnectionId);

        return targetConnectionIds.isEmpty() ? null : targetConnectionIds.getFirst();
    }
}
