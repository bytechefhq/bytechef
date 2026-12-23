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

package com.bytechef.tenant.service;

import com.bytechef.tenant.domain.TenantDeletion;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Keeps track of tenants whose deletion was requested. Available in multi-tenant mode only.
 *
 * @author Ivica Cardic
 */
public interface TenantDeletionService {

    Optional<TenantDeletion> fetchTenantDeletion(String tenantId);

    /**
     * Returns the deletions that are pending and whose grace period is over.
     */
    List<TenantDeletion> getDuePurges();

    /**
     * Returns the deletions that are pending and whose teardown is not complete.
     */
    List<TenantDeletion> getPendingTeardowns();

    /**
     * Returns whether the tenant's deletion was requested or carried out. The answer comes from memory: a request made
     * on another node is seen with a delay of up to 30 seconds.
     *
     * @throws RuntimeException if the deletions could not be read since the server started
     */
    boolean isInactive(@Nullable String tenantId);

    /**
     * Requests the deletion of the tenant.
     *
     * @return {@code false} if the deletion was already requested or carried out; the existing request is not changed
     */
    boolean markPendingDeletion(String tenantId, String requestedBy, Instant purgeAfter);

    /**
     * Records that the data of a tenant pending deletion is gone.
     *
     * @throws IllegalStateException if the tenant is not pending deletion
     */
    void markPurged(String tenantId);

    /**
     * Records that everything the tenant had running is stopped. It does nothing if the tenant is no longer pending
     * deletion.
     */
    void markTornDown(String tenantId);

    /**
     * Runs the purge of the tenant unless another node runs it. The lock is held for as long as the purge takes and is
     * released when the node dies.
     *
     * @return {@code false} if another node holds the lock and nothing was run
     */
    boolean runPurgeExclusively(String tenantId, Runnable runnable);
}
