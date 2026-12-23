/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.service;

import com.bytechef.ee.tenant.repository.TenantDeletionRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Keeps the ids of the inactive tenants in memory, because they are checked far more often than they change. A change
 * made on this node is visible at once, a change made on another node after the next refresh.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class TenantDeletionServiceImpl implements TenantDeletionService {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(30);

    private static final Logger log = LoggerFactory.getLogger(TenantDeletionServiceImpl.class);

    private final ReentrantLock lock = new ReentrantLock();
    private final long refreshIntervalNanos;
    private final TenantDeletionRepository tenantDeletionRepository;

    private volatile @Nullable Snapshot snapshot;

    @Autowired
    @SuppressFBWarnings("EI")
    public TenantDeletionServiceImpl(TenantDeletionRepository tenantDeletionRepository) {
        this(tenantDeletionRepository, REFRESH_INTERVAL);
    }

    TenantDeletionServiceImpl(TenantDeletionRepository tenantDeletionRepository, Duration refreshInterval) {
        this.refreshIntervalNanos = refreshInterval.toNanos();
        this.tenantDeletionRepository = tenantDeletionRepository;
    }

    @Override
    public Optional<TenantDeletion> fetchTenantDeletion(String tenantId) {
        return tenantDeletionRepository.findByTenantId(tenantId);
    }

    @Override
    public List<TenantDeletion> getDuePurges() {
        return tenantDeletionRepository.findDuePurges(Instant.now());
    }

    @Override
    public List<TenantDeletion> getPendingTeardowns() {
        return tenantDeletionRepository.findPendingTeardowns();
    }

    @Override
    public boolean isInactive(@Nullable String tenantId) {
        if (tenantId == null) {
            return false;
        }

        Snapshot currentSnapshot = snapshot;

        if (currentSnapshot == null) {
            currentSnapshot = refresh();
        } else if (isStale(currentSnapshot) && lock.tryLock()) {
            // One thread refreshes and the others go on with the last known tenants, so a slow database does not hold
            // up
            // every connection.

            try {
                currentSnapshot = refresh();
            } finally {
                lock.unlock();
            }
        }

        Set<String> tenantIds = currentSnapshot.tenantIds();

        return tenantIds.contains(tenantId);
    }

    @Override
    public boolean markPendingDeletion(String tenantId, String requestedBy, Instant purgeAfter) {
        boolean marked = tenantDeletionRepository.savePendingDeletion(
            tenantId, requestedBy, Instant.now(), purgeAfter);

        if (marked) {
            addToSnapshot(tenantId);
        }

        return marked;
    }

    @Override
    public void markPurged(String tenantId) {
        if (!tenantDeletionRepository.updatePendingToPurged(tenantId)) {
            throw new IllegalStateException("Tenant " + tenantId + " is not pending deletion");
        }

        addToSnapshot(tenantId);
    }

    @Override
    public void markTornDown(String tenantId) {
        tenantDeletionRepository.updatePendingTeardownDate(tenantId, Instant.now());
    }

    @Override
    public boolean runPurgeExclusively(String tenantId, Runnable runnable) {
        return tenantDeletionRepository.runWithPurgeLock(tenantId, runnable);
    }

    /**
     * Waits for a refresh that is under way, which may have read the table before the tenant was marked.
     */
    private void addToSnapshot(String tenantId) {
        lock.lock();

        try {
            Snapshot currentSnapshot = snapshot;

            if (currentSnapshot != null) {
                Set<String> tenantIds = new HashSet<>(currentSnapshot.tenantIds());

                tenantIds.add(tenantId);

                snapshot = new Snapshot(Set.copyOf(tenantIds), currentSnapshot.refreshedAtNanos());
            }
        } finally {
            lock.unlock();
        }
    }

    private boolean isStale(Snapshot currentSnapshot) {
        return System.nanoTime() - currentSnapshot.refreshedAtNanos() >= refreshIntervalNanos;
    }

    private Snapshot refresh() {
        lock.lock();

        try {
            Snapshot currentSnapshot = snapshot;

            if (currentSnapshot != null && !isStale(currentSnapshot)) {
                return currentSnapshot;
            }

            Set<String> tenantIds;

            try {
                tenantIds = tenantDeletionRepository.findInactiveTenantIds();
            } catch (RuntimeException runtimeException) {
                if (currentSnapshot == null) {
                    throw runtimeException;
                }

                log.warn("Unable to refresh the inactive tenants, keeping the last known ones", runtimeException);

                tenantIds = currentSnapshot.tenantIds();
            }

            Snapshot refreshedSnapshot = new Snapshot(Set.copyOf(tenantIds), System.nanoTime());

            snapshot = refreshedSnapshot;

            return refreshedSnapshot;
        } finally {
            lock.unlock();
        }
    }

    private record Snapshot(Set<String> tenantIds, long refreshedAtNanos) {
    }
}
