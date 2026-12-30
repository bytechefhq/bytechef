/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.tenant.teardown.TenantTeardownExecutor;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.domain.TenantDeletion.Status;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.teardown.TenantPurgeContributor;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TenantPurgeMonitorTest {

    private static final String TENANT_ID = "000001";

    private final TenantPurgeContributor firstPurgeContributor = mock(TenantPurgeContributor.class);
    private final TenantPurgeContributor secondPurgeContributor = mock(TenantPurgeContributor.class);
    private final TenantDeletionService tenantDeletionService = mock(TenantDeletionService.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final TenantTeardownContributor teardownContributor = mock(TenantTeardownContributor.class);
    private final TenantPurgeMonitor tenantPurgeMonitor = new TenantPurgeMonitor(
        tenantDeletionService, tenantService,
        new TenantTeardownExecutor(
            List.of(firstPurgeContributor, secondPurgeContributor), List.of(teardownContributor)));

    @BeforeEach
    void beforeEach() {
        mockDeletion(Status.PENDING_DELETION, Duration.ofDays(30));

        when(tenantDeletionService.runPurgeExclusively(any(), any())).thenAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(1);

            runnable.run();

            return true;
        });
        when(tenantService.getTenantIdsIncludingPendingDeletion()).thenReturn(List.of(TENANT_ID));
    }

    @Test
    void testPurgeDueTenantsDropsTheSchemaLast() {
        doAnswer(invocation -> {
            assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TENANT_ID);
            assertThat(TenantAccessGuard.isTeardown()).isTrue();

            return null;
        }).when(firstPurgeContributor)
            .purge(TENANT_ID);

        tenantPurgeMonitor.purgeDueTenants();

        InOrder inOrder = inOrder(
            teardownContributor, firstPurgeContributor, secondPurgeContributor, tenantService, tenantDeletionService);

        inOrder.verify(teardownContributor)
            .tearDown();
        inOrder.verify(firstPurgeContributor)
            .purge(TENANT_ID);
        inOrder.verify(secondPurgeContributor)
            .purge(TENANT_ID);
        inOrder.verify(tenantService)
            .deleteTenant(TENANT_ID);
        inOrder.verify(tenantDeletionService)
            .markPurged(TENANT_ID);
    }

    @Test
    void testPurgeDueTenantsKeepsTheSchemaWhenAContributorFails() {
        doThrow(new IllegalStateException("S3 is down")).when(firstPurgeContributor)
            .purge(TENANT_ID);

        tenantPurgeMonitor.purgeDueTenants();

        verify(secondPurgeContributor).purge(TENANT_ID);

        verifyNotPurged();
    }

    @Test
    void testPurgeDueTenantsKeepsAllDataWhenARequiredTeardownFails() {
        when(teardownContributor.isRequiredForPurge()).thenReturn(true);
        when(teardownContributor.tearDown()).thenReturn(List.of("subscription is active"));

        tenantPurgeMonitor.purgeDueTenants();

        verifyNoInteractions(firstPurgeContributor);

        verifyNotPurged();
    }

    @Test
    void testPurgeDueTenantsGoesAheadWhenAnotherTeardownFails() {
        when(teardownContributor.tearDown()).thenReturn(List.of("provider is unreachable"));

        tenantPurgeMonitor.purgeDueTenants();

        verify(tenantService).deleteTenant(TENANT_ID);
        verify(tenantDeletionService).markPurged(TENANT_ID);
    }

    @Test
    void testPurgeDueTenantsOnlyMarksATenantWhoseSchemaIsGone() {
        when(tenantService.getTenantIdsIncludingPendingDeletion()).thenReturn(List.of("000002"));

        tenantPurgeMonitor.purgeDueTenants();

        verifyNoInteractions(firstPurgeContributor, teardownContributor);
        verify(tenantService, never()).deleteTenant(any());
        verify(tenantDeletionService).markPurged(TENANT_ID);
    }

    @Test
    void testPurgeDueTenantsReadsTheDeletionAgainUnderTheLock() {
        when(tenantDeletionService.fetchTenantDeletion(TENANT_ID))
            .thenReturn(Optional.of(tenantDeletion(TENANT_ID, Status.CANCELLED, Duration.ofDays(30))));

        tenantPurgeMonitor.purgeDueTenants();

        verifyNoInteractions(firstPurgeContributor, teardownContributor);

        verifyNotPurged();
    }

    @Test
    void testPurgeDueTenantsKeepsAllDataWhenSupportCancelsDuringTheTeardown() {
        when(tenantDeletionService.fetchTenantDeletion(TENANT_ID))
            .thenReturn(Optional.of(tenantDeletion(TENANT_ID, Status.PENDING_DELETION, Duration.ofDays(30))))
            .thenReturn(Optional.of(tenantDeletion(TENANT_ID, Status.CANCELLED, Duration.ofDays(30))));

        tenantPurgeMonitor.purgeDueTenants();

        verify(teardownContributor).tearDown();
        verifyNoInteractions(firstPurgeContributor);

        verifyNotPurged();
    }

    @Test
    void testPurgeDueTenantsWaitsUntilOtherNodesKnowOfTheRequest() {
        mockDeletion(Status.PENDING_DELETION, Duration.ofSeconds(20));

        tenantPurgeMonitor.purgeDueTenants();

        verifyNotPurged();
    }

    @Test
    void testPurgeDueTenantsRefusesThePublicSchema() {
        when(tenantDeletionService.getDuePurges())
            .thenReturn(List.of(tenantDeletion("public", Status.PENDING_DELETION, Duration.ofDays(30))));

        tenantPurgeMonitor.purgeDueTenants();

        verify(tenantDeletionService, never()).runPurgeExclusively(any(), any());
    }

    private void mockDeletion(Status status, Duration age) {
        TenantDeletion tenantDeletion = tenantDeletion(TENANT_ID, status, age);

        when(tenantDeletionService.getDuePurges()).thenReturn(List.of(tenantDeletion));
        when(tenantDeletionService.fetchTenantDeletion(TENANT_ID)).thenReturn(Optional.of(tenantDeletion));
    }

    private void verifyNotPurged() {
        verify(tenantService, never()).deleteTenant(any());
        verify(tenantDeletionService, never()).markPurged(any());
    }

    private static TenantDeletion tenantDeletion(String tenantId, Status status, Duration age) {
        Instant requestedDate = Instant.now()
            .minus(age);

        return new TenantDeletion(tenantId, status, "admin", requestedDate, requestedDate, null);
    }
}
