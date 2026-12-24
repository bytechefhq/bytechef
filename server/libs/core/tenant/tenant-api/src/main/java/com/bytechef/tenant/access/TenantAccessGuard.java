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

    private static final ThreadLocal<Scope> currentScope = ThreadLocal.withInitial(() -> Scope.NONE);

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
        runInScope(Scope.MAINTENANCE, runnable);
    }

    /**
     * Runs the teardown of a tenant pending deletion. A connection opened for the tenant sees only the tenant's own
     * schema and not {@code public}, so that a query fails when the schema is gone, instead of reaching the rows of
     * {@code public}. It applies to the current thread only, and not to a transaction that is already open.
     */
    public static void runAsTeardown(TenantContext.Runnable runnable) throws Exception {
        runInScope(Scope.TEARDOWN, runnable);
    }

    /**
     * Returns whether the current thread runs inside {@link #runAsTeardown(TenantContext.Runnable)}.
     */
    public static boolean isTeardown() {
        return currentScope.get() == Scope.TEARDOWN;
    }

    /**
     * @throws InactiveTenantException if the current tenant is inactive
     */
    public void checkCurrentTenant() {
        String tenantId = TenantContext.getCurrentTenantId();

        if (TenantContext.DEFAULT_TENANT_ID.equals(tenantId) || currentScope.get() != Scope.NONE) {
            return;
        }

        TenantDeletionService tenantDeletionService = tenantDeletionServiceSupplier.get();

        if (tenantDeletionService != null && tenantDeletionService.isInactive(tenantId)) {
            throw new InactiveTenantException(tenantId);
        }
    }

    private static void runInScope(Scope scope, TenantContext.Runnable runnable) throws Exception {
        Scope previousScope = currentScope.get();

        currentScope.set(scope);

        try {
            runnable.run();
        } finally {
            currentScope.set(previousScope);
        }
    }

    private enum Scope {
        NONE, MAINTENANCE, TEARDOWN
    }
}
