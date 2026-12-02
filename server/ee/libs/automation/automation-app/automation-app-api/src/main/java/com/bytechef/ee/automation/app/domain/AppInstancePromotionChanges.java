/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

/**
 * The names the promotion's changes JSON is written and read with: the lists it keeps and the change classes of the
 * entries in them. The promotion module writes the JSON and the app service reads it, so both use these.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppInstancePromotionChanges {

    public static final String APPLIED_CHANGES = "appliedChanges";
    public static final String CHANGE_CLASS = "changeClass";
    public static final String DROPPED_CHANGES = "droppedChanges";
    public static final String NARROWING = "NARROWING";
    public static final String PENDING_CHANGES = "pendingChanges";
    public static final String RETARGET = "RETARGET";
    public static final String REVERTED_CHANGES = "revertedChanges";
    public static final String SKIPPED_CHANGES = "skippedChanges";
    public static final String WARNINGS = "warnings";
    public static final String WIDENING = "WIDENING";

    private AppInstancePromotionChanges() {
    }
}
