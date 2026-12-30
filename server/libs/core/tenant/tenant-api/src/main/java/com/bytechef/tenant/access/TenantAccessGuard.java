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

package com.bytechef.tenant.access;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Refuses work for a tenant whose deletion was requested or carried out. Only code inside {@link #runAsMaintenance} may
 * still reach such a tenant.
 *
 * @author Ivica Cardic
 */
public class TenantAccessGuard {

    private static final ThreadLocal<Boolean> maintenance = ThreadLocal.withInitial(() -> false);

    private final Supplier<@Nullable TenantDeletionService> tenantDeletionServiceSupplier;

    /**
     * @param tenantDeletionServiceSupplier is called on each check, because the service itself needs a data source that
     *                                      uses this guard. When it returns {@code null}, every tenant is active.
     */
    public TenantAccessGuard(Supplier<@Nullable TenantDeletionService> tenantDeletionServiceSupplier) {
        this.tenantDeletionServiceSupplier = tenantDeletionServiceSupplier;
    }

    /**
     * Runs schema work, such as migrations, that must also cover a tenant pending deletion. It applies to the current
     * thread only.
     */
    public static void runAsMaintenance(TenantContext.Runnable runnable) throws Exception {
        boolean previousMaintenance = maintenance.get();

        maintenance.set(true);

        try {
            runnable.run();
        } finally {
            maintenance.set(previousMaintenance);
        }
    }

    /**
     * @throws InactiveTenantException if the current tenant is inactive
     */
    public void checkCurrentTenant() {
        String tenantId = TenantContext.getCurrentTenantId();

        if (TenantContext.DEFAULT_TENANT_ID.equals(tenantId) || maintenance.get()) {
            return;
        }

        TenantDeletionService tenantDeletionService = tenantDeletionServiceSupplier.get();

        if (tenantDeletionService != null && tenantDeletionService.isInactive(tenantId)) {
            throw new InactiveTenantException(tenantId);
        }
    }
}
