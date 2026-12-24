/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.tenant.teardown.TenantTeardownExecutor;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.domain.TenantDeletion.Status;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TenantTeardownMonitorTest {

    private final TenantTeardownContributor firstContributor = mock(TenantTeardownContributor.class);
    private final TenantTeardownContributor secondContributor = mock(TenantTeardownContributor.class);
    private final TenantDeletionService tenantDeletionService = mock(TenantDeletionService.class);
    private final TenantTeardownMonitor tenantTeardownMonitor = new TenantTeardownMonitor(
        tenantDeletionService,
        new TenantTeardownExecutor(List.of(), List.of(firstContributor, secondContributor)));

    @Test
    void testTearDownPendingTenantsRunsContributorsForTheTenantInTeardownScope() {
        mockPendingTeardowns(tenantDeletion("000001", Duration.ofMinutes(15)));

        List<String> tenantIds = new ArrayList<>();

        when(firstContributor.tearDown()).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            assertThat(TenantAccessGuard.isTeardown()).isTrue();

            return List.of();
        });

        tenantTeardownMonitor.tearDownPendingTenants();

        assertThat(tenantIds).containsExactly("000001");

        verify(secondContributor).tearDown();
        verify(tenantDeletionService).markTornDown("000001");
    }

    @Test
    void testTearDownPendingTenantsRepeatsAfterReportedFailure() {
        mockPendingTeardowns(tenantDeletion("000001", Duration.ofMinutes(15)));

        when(firstContributor.tearDown()).thenReturn(List.of("trigger failed"));

        tenantTeardownMonitor.tearDownPendingTenants();

        verify(secondContributor).tearDown();
        verify(tenantDeletionService, never()).markTornDown(any());
    }

    @Test
    void testTearDownPendingTenantsContinuesAfterException() {
        mockPendingTeardowns(
            tenantDeletion("000001", Duration.ofMinutes(15)), tenantDeletion("000002", Duration.ofMinutes(15)));

        when(firstContributor.tearDown())
            .thenThrow(new IllegalStateException("schema is gone"))
            .thenReturn(List.of());

        tenantTeardownMonitor.tearDownPendingTenants();

        verify(tenantDeletionService, never()).markTornDown("000001");
        verify(tenantDeletionService).markTornDown("000002");
    }

    @Test
    void testTearDownPendingTenantsRepeatsWhenOtherNodesMayNotKnowOfTheRequest() {
        mockPendingTeardowns(tenantDeletion("000001", Duration.ofSeconds(20)));

        tenantTeardownMonitor.tearDownPendingTenants();

        verify(firstContributor).tearDown();
        verify(tenantDeletionService, never()).markTornDown(any());
    }

    private void mockPendingTeardowns(TenantDeletion... tenantDeletions) {
        when(tenantDeletionService.getPendingTeardowns()).thenReturn(List.of(tenantDeletions));
    }

    private static TenantDeletion tenantDeletion(String tenantId, Duration age) {
        Instant requestedDate = Instant.now()
            .minus(age);

        return new TenantDeletion(
            tenantId, Status.PENDING_DELETION, "admin", requestedDate, requestedDate.plus(Duration.ofDays(30)), null);
    }
}
