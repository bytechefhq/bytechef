/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

/**
 * Persisted as INT ordinal — append-only, never reorder.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AppKind {

    BYTECHEF, STANDALONE;

    public boolean supports(AppHostingTarget hostingTarget) {
        return (this == BYTECHEF) == (hostingTarget == AppHostingTarget.BYTECHEF);
    }
}
