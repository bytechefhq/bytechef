/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import java.util.List;

/**
 * Every binding change a promotion of an app instance would make, the connection rows of the preview, the bindings it
 * cannot promote (as warnings and as the source connections no target connection was found for) and the hash of the
 * changes the person acknowledges.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppInstancePromotionPlan(
    List<PlannedChange> changes, List<PromotionConnectionMapping> connections, List<String> warnings,
    String destructiveChangesHash, List<Long> unresolvedConnectionIds) {

    public AppInstancePromotionPlan {
        changes = List.copyOf(changes);
        connections = List.copyOf(connections);
        warnings = List.copyOf(warnings);
        unresolvedConnectionIds = List.copyOf(unresolvedConnectionIds);
    }

    public List<PromotionChange> promotionChanges() {
        return changes.stream()
            .map(PlannedChange::change)
            .toList();
    }

    public List<PlannedChange> widenings() {
        return changes.stream()
            .filter(plannedChange -> plannedChange.changeClass() == ChangeClass.WIDENING)
            .toList();
    }

    public List<PlannedChange> deferred() {
        return changes.stream()
            .filter(PlannedChange::isDeferred)
            .toList();
    }
}
