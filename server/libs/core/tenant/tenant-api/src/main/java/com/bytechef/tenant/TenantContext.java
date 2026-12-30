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

package com.bytechef.tenant;

import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.exception.InactiveTenantException;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 */
public class TenantContext {

    public static final String CURRENT_TENANT_ID = "CURRENT_TENANT_ID";
    public static final String DEFAULT_TENANT_ID = "public";
    private static final String TENANT_PATTERN = TenantConstants.TENANT_PREFIX + "_";

    private static final ThreadLocal<String> currentTenant = ThreadLocal.withInitial(() -> DEFAULT_TENANT_ID);
    private static final Logger log = LoggerFactory.getLogger(TenantContext.class);

    public static <V> V callWithTenantId(String tenantId, Callable<V> callable) {
        validateTenantId(tenantId);

        String curTenantId = getCurrentTenantId();

        try {
            setCurrentTenantId(tenantId);

            return callable.call();
        } catch (Exception e) {
            log.error("Unable to execute call with tenant ID {}", tenantId);

            throw new RuntimeException(e);
        } finally {
            setCurrentTenantId(curTenantId);
        }
    }

    public static String getCurrentDatabaseSchema() {
        return getCurrentDatabaseSchema(null);
    }

    public static String getCurrentDatabaseSchema(String vectorSchemaSuffix) {
        if (Objects.equals(getCurrentTenantId(), DEFAULT_TENANT_ID)) {
            return DEFAULT_TENANT_ID;
        }

        String currentSuffix = "";

        if (Objects.nonNull(vectorSchemaSuffix)) {
            currentSuffix = vectorSchemaSuffix + "_";
        }

        return TENANT_PATTERN + currentSuffix + getCurrentTenantId();
    }

    public static String getCurrentTenantId() {
        return currentTenant.get();
    }

    public static void resetCurrentTenantId() {
        setCurrentTenantId(DEFAULT_TENANT_ID);
    }

    public static void runWithTenantId(String tenantId, Runnable runnable) {
        validateTenantId(tenantId);

        String curTenantId = getCurrentTenantId();

        try {
            setCurrentTenantId(tenantId);

            try {
                runnable.run();
            } catch (Exception e) {
                throw new RuntimeException("Unable to execute run with tenant ID " + tenantId, e);
            }
        } finally {
            setCurrentTenantId(curTenantId);
        }
    }

    /**
     * Runs a message handler for the tenant and drops the message if the tenant is inactive. The handler returns
     * normally then, so the broker does not deliver the message again.
     */
    public static void runUnlessInactive(String tenantId, Runnable runnable) {
        try {
            runWithTenantId(tenantId, runnable);
        } catch (RuntimeException exception) {
            if (!InactiveTenantException.isCauseOf(exception)) {
                throw exception;
            }

            log.debug("Dropped a message of inactive tenant {}", tenantId);
        }
    }

    public static void setCurrentTenantId(String tenantId) {
        validateTenantId(tenantId);

        currentTenant.set(tenantId);

        MDC.put("tenantId", tenantId);
    }

    private static void validateTenantId(String tenantId) {
        Assert.notNull(tenantId, "tenantId must not be null");

        TenantIdValidator.validate(tenantId);
    }

    @FunctionalInterface
    public interface Runnable {

        void run() throws Exception;
    }
}
