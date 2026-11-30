/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.domain;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum TriggerSubscriptionDisableReason {

    CONNECTION_DELETED,
    CONNECTION_INVALID,
    INTEGRATION_INSTANCE_DISABLED,
    INTEGRATION_INSTANCE_DELETED,
    CONNECTED_USER_DISABLED,
    CONNECTED_USER_DELETED
}
