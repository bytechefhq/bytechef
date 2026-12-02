/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

/**
 * What a planned binding change does to the app's reach: a widening grants new access (any CREATE), a narrowing removes
 * access (any DELETE), a retarget points a binding at another connection or deployment, a version mismatch binds a
 * deployment that runs an older project version than the one the app was tested against, and a synthetic change puts
 * the version and the target into the acknowledgement hash.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum ChangeClass {

    WIDENING, NARROWING, RETARGET, VERSION_MISMATCH, SYNTHETIC
}
