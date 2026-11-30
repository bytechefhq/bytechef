/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.trigger.subscription;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TriggerSubscriptionEnablingException extends RuntimeException {

    public TriggerSubscriptionEnablingException(long subscriptionId) {
        super(
            "Trigger subscription id=%d is being enabled, the event is delivered once enabling completes".formatted(
                subscriptionId),
            null, false, false);
    }
}
