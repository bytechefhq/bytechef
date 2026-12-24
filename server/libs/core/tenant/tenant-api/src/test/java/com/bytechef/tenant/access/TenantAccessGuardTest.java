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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TenantAccessGuardTest {

    private static final String TENANT_ID = "000001";

    private final TenantDeletionService tenantDeletionService = mock(TenantDeletionService.class);
    private final TenantAccessGuard tenantAccessGuard = new TenantAccessGuard(() -> tenantDeletionService);

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testCheckCurrentTenantAllowsActiveTenant() {
        TenantContext.setCurrentTenantId(TENANT_ID);

        assertThatCode(tenantAccessGuard::checkCurrentTenant).doesNotThrowAnyException();
    }

    @Test
    void testCheckCurrentTenantRefusesInactiveTenant() {
        when(tenantDeletionService.isInactive(TENANT_ID)).thenReturn(true);

        TenantContext.setCurrentTenantId(TENANT_ID);

        assertThatThrownBy(tenantAccessGuard::checkCurrentTenant).isInstanceOf(InactiveTenantException.class);
    }

    @Test
    void testCheckCurrentTenantDoesNotLookUpDefaultTenant() {
        tenantAccessGuard.checkCurrentTenant();

        verifyNoInteractions(tenantDeletionService);
    }

    @Test
    void testCheckCurrentTenantAllowsEveryTenantWithoutService() {
        TenantContext.setCurrentTenantId(TENANT_ID);

        TenantAccessGuard tenantAccessGuardWithoutService = new TenantAccessGuard(() -> null);

        assertThatCode(tenantAccessGuardWithoutService::checkCurrentTenant).doesNotThrowAnyException();
    }

    @Test
    void testRunAsMaintenanceAllowsInactiveTenantUntilItEnds() throws Exception {
        when(tenantDeletionService.isInactive(TENANT_ID)).thenReturn(true);

        TenantContext.setCurrentTenantId(TENANT_ID);

        TenantAccessGuard.runAsMaintenance(() -> {
            TenantAccessGuard.runAsMaintenance(tenantAccessGuard::checkCurrentTenant);

            tenantAccessGuard.checkCurrentTenant();
        });

        assertThatThrownBy(tenantAccessGuard::checkCurrentTenant).isInstanceOf(InactiveTenantException.class);
    }

    @Test
    void testRunAsMaintenanceEndsWhenWorkFails() {
        when(tenantDeletionService.isInactive(TENANT_ID)).thenReturn(true);

        TenantContext.setCurrentTenantId(TENANT_ID);

        assertThatThrownBy(() -> TenantAccessGuard.runAsMaintenance(() -> {
            throw new IllegalStateException("migration failed");
        })).isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(tenantAccessGuard::checkCurrentTenant).isInstanceOf(InactiveTenantException.class);
    }

    @Test
    void testRunAsTeardownAllowsInactiveTenantUntilItEnds() throws Exception {
        when(tenantDeletionService.isInactive(TENANT_ID)).thenReturn(true);

        TenantContext.setCurrentTenantId(TENANT_ID);

        TenantAccessGuard.runAsTeardown(() -> {
            tenantAccessGuard.checkCurrentTenant();

            assertThat(TenantAccessGuard.isTeardown()).isTrue();
        });

        assertThat(TenantAccessGuard.isTeardown()).isFalse();
        assertThatThrownBy(tenantAccessGuard::checkCurrentTenant).isInstanceOf(InactiveTenantException.class);
    }
}
