/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.tenant.repository.TenantDeletionRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TenantDeletionServiceTest {

    private static final Instant PURGE_AFTER = Instant.parse("2027-01-31T10:00:00Z");

    private final TenantDeletionRepository tenantDeletionRepository = mock(TenantDeletionRepository.class);

    @Test
    void testIsInactive() {
        when(tenantDeletionRepository.findInactiveTenantIds()).thenReturn(Set.of("000002"));

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(tenantDeletionRepository);

        assertThat(tenantDeletionService.isInactive(null)).isFalse();
        assertThat(tenantDeletionService.isInactive("000001")).isFalse();
        assertThat(tenantDeletionService.isInactive("000002")).isTrue();

        verify(tenantDeletionRepository, times(1)).findInactiveTenantIds();
    }

    @Test
    void testIsInactiveSeesLocalChangesAtOnce() {
        when(tenantDeletionRepository.findInactiveTenantIds()).thenReturn(Set.of());
        when(tenantDeletionRepository.savePendingDeletion(eq("000001"), eq("admin"), any(), eq(PURGE_AFTER)))
            .thenReturn(true);
        when(tenantDeletionRepository.updatePendingToPurged("000002")).thenReturn(true);

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(tenantDeletionRepository);

        assertThat(tenantDeletionService.isInactive("000001")).isFalse();
        assertThat(tenantDeletionService.markPendingDeletion("000001", "admin", PURGE_AFTER)).isTrue();
        assertThat(tenantDeletionService.isInactive("000001")).isTrue();

        tenantDeletionService.markPurged("000002");

        assertThat(tenantDeletionService.isInactive("000002")).isTrue();
    }

    @Test
    void testIsInactiveSeesChangesOfOtherNodesAfterRefresh() {
        when(tenantDeletionRepository.findInactiveTenantIds())
            .thenReturn(Set.of("000001"))
            .thenReturn(Set.of("000002"));

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(
            tenantDeletionRepository, Duration.ZERO);

        assertThat(tenantDeletionService.isInactive("000001")).isTrue();
        assertThat(tenantDeletionService.isInactive("000001")).isFalse();
        assertThat(tenantDeletionService.isInactive("000002")).isTrue();
    }

    @Test
    void testIsInactiveKeepsLastKnownTenantsWhenRefreshFails() {
        when(tenantDeletionRepository.findInactiveTenantIds())
            .thenReturn(Set.of("000001"))
            .thenThrow(new IllegalStateException("Database is down"));

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(
            tenantDeletionRepository, Duration.ZERO);

        assertThat(tenantDeletionService.isInactive("000001")).isTrue();
        assertThat(tenantDeletionService.isInactive("000001")).isTrue();
        assertThat(tenantDeletionService.isInactive("000002")).isFalse();
    }

    @Test
    void testIsInactiveFailsWhenTenantsWereNeverRead() {
        when(tenantDeletionRepository.findInactiveTenantIds())
            .thenThrow(new IllegalStateException("Database is down"));

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(tenantDeletionRepository);

        assertThatThrownBy(() -> tenantDeletionService.isInactive("000001"))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testIsInactiveDoesNotWaitForRefreshOfAnotherThread() throws InterruptedException {
        CountDownLatch refreshStarted = new CountDownLatch(1);
        CountDownLatch finishRefresh = new CountDownLatch(1);

        when(tenantDeletionRepository.findInactiveTenantIds())
            .thenReturn(Set.of("000001"))
            .thenAnswer(invocation -> {
                refreshStarted.countDown();

                if (!finishRefresh.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The refresh was never released");
                }

                return Set.of();
            });

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(
            tenantDeletionRepository, Duration.ZERO);

        assertThat(tenantDeletionService.isInactive("000001")).isTrue();

        Thread refresher = new Thread(() -> tenantDeletionService.isInactive("000001"));

        refresher.start();

        assertThat(refreshStarted.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(tenantDeletionService.isInactive("000001")).isTrue();

        verify(tenantDeletionRepository, times(2)).findInactiveTenantIds();

        finishRefresh.countDown();

        refresher.join(10_000);
    }

    @Test
    void testMarkPurgedFailsWhenTenantIsNotPending() {
        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(tenantDeletionRepository);

        assertThatThrownBy(() -> tenantDeletionService.markPurged("000001"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not pending deletion");
    }

    @Test
    void testRefreshUnderWayDoesNotHideLocalChange() throws InterruptedException {
        CountDownLatch readStarted = new CountDownLatch(1);
        CountDownLatch finishRead = new CountDownLatch(1);

        when(tenantDeletionRepository.findInactiveTenantIds()).thenAnswer(invocation -> {
            readStarted.countDown();

            if (!finishRead.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The read was never released");
            }

            return Set.of();
        });
        when(tenantDeletionRepository.savePendingDeletion(any(), any(), any(), any())).thenReturn(true);

        TenantDeletionServiceImpl tenantDeletionService = new TenantDeletionServiceImpl(tenantDeletionRepository);

        Thread reader = new Thread(() -> tenantDeletionService.isInactive("000009"));

        reader.start();

        assertThat(readStarted.await(10, TimeUnit.SECONDS)).isTrue();

        Thread marker = new Thread(
            () -> tenantDeletionService.markPendingDeletion("000001", "admin", PURGE_AFTER));

        marker.start();
        marker.join(200);

        finishRead.countDown();

        reader.join(10_000);
        marker.join(10_000);

        assertThat(tenantDeletionService.isInactive("000001")).isTrue();
    }
}
