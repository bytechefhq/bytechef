/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.facade;

import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventTriggerFacade {

    /**
     * Starts every enabled workflow of the connected user that has an App Event trigger with this event selected. A
     * workflow that the idempotency key already started is not started again.
     *
     * @param payload the parsed JSON payload; null counts as an empty object
     * @return the labels of the workflows that could not be started; when it is empty, every subscribed workflow has a
     *         run, otherwise the caller must report a failure
     * @throws com.bytechef.exception.NotFoundException if no App Event has this name
     * @throws com.bytechef.exception.ConflictException if the key was already used with a different payload
     * @throws IllegalStateException                    if it is not known which workflows were started; the call can be
     *                                                  repeated with the same key
     */
    List<String> fireAppEvent(
        String externalUserId, Environment environment, String eventName, String idempotencyKey,
        @Nullable Object payload);
}
