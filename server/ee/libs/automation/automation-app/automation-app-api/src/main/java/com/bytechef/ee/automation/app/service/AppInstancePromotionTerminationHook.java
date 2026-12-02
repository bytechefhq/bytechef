/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

/**
 * Lets the promotion module fail the open promotion of an app instance that is being terminated, without the app
 * service depending on it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppInstancePromotionTerminationHook {

    /**
     * Fails the instance's open promotion without reverting its applied changes. Called after the termination commits,
     * in a transaction of its own; an error here does not undo the termination.
     */
    void onAppInstanceTerminating(long appInstanceId);
}
