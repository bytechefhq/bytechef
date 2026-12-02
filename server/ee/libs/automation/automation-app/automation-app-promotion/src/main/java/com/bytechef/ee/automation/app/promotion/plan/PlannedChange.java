/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One change of a promotion plan: the hashable {@link PromotionChange}, its class, the target binding it edits (with
 * the binding's version at planning time for a deferred change, so a binding edited since can be skipped) and what the
 * applier needs to carry it out.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PlannedChange(
    PromotionChange change, ChangeClass changeClass, @Nullable Long bindingId, @Nullable Long bindingVersion,
    Map<String, ?> applyData) {

    public PlannedChange {
        applyData = Map.copyOf(applyData);
    }

    public boolean isDeferred() {
        return changeClass == ChangeClass.NARROWING || changeClass == ChangeClass.RETARGET;
    }
}
