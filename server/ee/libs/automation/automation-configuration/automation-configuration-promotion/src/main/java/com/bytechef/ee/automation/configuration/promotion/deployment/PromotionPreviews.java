/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.promotion.connection.PromotionConnectionCandidates;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class PromotionPreviews {

    private PromotionPreviews() {
    }

    public static List<PromotionConnectionMapping> connectionMappings(
        List<SourceBinding> sourceBindings, ExistingTargetConnectionMap existingTargetConnectionMap,
        ConnectionService connectionService,
        Function<Connection, List<PromotionConnectionCandidate>> targetCandidatesLookup) {

        return connectionMappings(
            sourceBindings, existingTargetConnectionMap, Map.of(), connectionService, targetCandidatesLookup);
    }

    public static List<PromotionConnectionMapping> connectionMappings(
        List<SourceBinding> sourceBindings, ExistingTargetConnectionMap existingTargetConnectionMap,
        Map<Long, List<String>> extraUsages, ConnectionService connectionService,
        Function<Connection, List<PromotionConnectionCandidate>> targetCandidatesLookup) {

        Map<Long, Set<String>> usagesByConnectionId = new LinkedHashMap<>();

        for (SourceBinding sourceBinding : sourceBindings) {
            Set<String> usages =
                usagesByConnectionId.computeIfAbsent(sourceBinding.connectionId(), id -> new LinkedHashSet<>());

            usages.add(sourceBinding.workflowLabel() + " › " + sourceBinding.nodeName());
        }

        for (Map.Entry<Long, List<String>> extraUsage : extraUsages.entrySet()) {
            Set<String> usages = usagesByConnectionId.computeIfAbsent(extraUsage.getKey(), id -> new LinkedHashSet<>());

            usages.addAll(extraUsage.getValue());
        }

        if (usagesByConnectionId.isEmpty()) {
            return List.of();
        }

        List<Long> connectionIds = usagesByConnectionId.keySet()
            .stream()
            .sorted()
            .toList();

        List<PromotionConnectionMapping> promotionConnectionMappings = new ArrayList<>();

        for (Connection connection : connectionService.getConnections(connectionIds)) {
            long connectionId = connection.getId();

            Collection<String> usedBy = usagesByConnectionId.getOrDefault(connectionId, Set.of());
            List<PromotionConnectionCandidate> targetCandidates = targetCandidatesLookup.apply(connection);

            Long suggestedTargetConnectionId = existingTargetConnectionMap.findFirstTargetConnectionId(connectionId);

            if (suggestedTargetConnectionId == null) {
                suggestedTargetConnectionId = PromotionConnectionCandidates.suggestByName(
                    connection.getName(), targetCandidates);
            }

            promotionConnectionMappings.add(
                new PromotionConnectionMapping(
                    connectionId, connection.getName(), connection.getComponentName(),
                    connection.getConnectionVersion(), suggestedTargetConnectionId,
                    existingTargetConnectionMap.getTargetConnectionIds(connectionId), List.copyOf(usedBy),
                    targetCandidates));
        }

        return promotionConnectionMappings;
    }
}
