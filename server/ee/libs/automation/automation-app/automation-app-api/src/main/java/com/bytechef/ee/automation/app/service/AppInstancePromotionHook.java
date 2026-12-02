/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

/**
 * Lets the promotion module act on the open promotion of an app instance, without the app service depending on it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppInstancePromotionHook {

    /**
     * Fails the instance's open promotion without reverting its applied changes. Called after the termination commits,
     * in a transaction of its own; an error here does not undo the termination.
     */
    void onAppInstanceTerminating(long appInstanceId);

    /**
     * Fails the instance's open promotion, reverting the widenings it applied, in a transaction of its own. Does
     * nothing when the instance has no open promotion, and refuses with {@code APP_PROMOTION_IN_PROGRESS} while the
     * promotion is deploying, because the deploying version needs those widenings. The caller must hold no lock on the
     * instance row, because the failure path takes it.
     */
    void dropPendingPromotion(long appInstanceId);
}
