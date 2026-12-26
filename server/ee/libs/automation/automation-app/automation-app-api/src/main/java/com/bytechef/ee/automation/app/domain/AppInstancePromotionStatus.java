/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

/**
 * Persisted as INT ordinal: append-only, never reorder.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AppInstancePromotionStatus {

    DEPLOYING, BINDINGS_ONLY, COMPLETED, FAILED;

    public boolean isOpen() {
        return this == DEPLOYING || this == BINDINGS_ONLY;
    }
}
