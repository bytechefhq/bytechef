/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.service;

import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import java.time.Instant;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventRequestService {

    AppEventRequest create(AppEventRequest appEventRequest);

    int deleteAppEventRequestsCreatedBefore(Instant createdBefore);

    Optional<AppEventRequest> fetchAppEventRequest(long connectedUserId, long appEventId, String idempotencyKey);

    /**
     * Returns false when the request no longer exists.
     */
    boolean updateLastUsedDate(long id, Instant lastUsedDate);
}
