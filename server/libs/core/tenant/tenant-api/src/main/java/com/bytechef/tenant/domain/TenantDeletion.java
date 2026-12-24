/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.tenant.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The deletion of a tenant. The record is kept after the tenant's data is gone, so its id is never used again.
 *
 * @author Ivica Cardic
 */
public record TenantDeletion(
    String tenantId, Status status, String requestedBy, Instant requestedDate, Instant purgeAfter,
    @Nullable Instant teardownDate) {

    /**
     * Stored by ordinal: append new values, never reorder them.
     */
    public enum Status {
        PENDING_DELETION, PURGED, CANCELLED
    }
}
