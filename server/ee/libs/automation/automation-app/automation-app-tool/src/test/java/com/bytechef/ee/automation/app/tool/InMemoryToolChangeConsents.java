/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.tool.consent.ToolChangeConsents;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class InMemoryToolChangeConsents implements ToolChangeConsents {

    private boolean available = true;
    private final Set<List<Object>> consents = new HashSet<>();
    private boolean storing = true;

    @Override
    public boolean allowChange(@Nullable String threadId, @Nullable Long userId, String type, String id) {
        checkAvailable();

        if (!storing || threadId == null || userId == null) {
            return false;
        }

        consents.add(List.of(threadId, userId, type, id));

        return true;
    }

    @Override
    public boolean isChangeAllowed(@Nullable String threadId, @Nullable Long userId, String type, String id) {
        checkAvailable();

        return threadId != null && userId != null &&
            consents.contains(List.of(threadId, Objects.requireNonNull(userId), type, id));
    }

    int size() {
        return consents.size();
    }

    void stopStoring() {
        storing = false;
    }

    void turnOff() {
        available = false;
    }

    private void checkAvailable() {
        if (!available) {
            throw new IllegalStateException("database down");
        }
    }
}
