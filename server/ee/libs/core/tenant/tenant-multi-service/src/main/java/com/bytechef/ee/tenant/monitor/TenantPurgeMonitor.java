/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.monitor;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.tenant.teardown.TenantTeardownExecutor;
import com.bytechef.ee.tenant.teardown.TenantTeardownExecutor.TenantTeardownResult;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.util.TenantIdUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes the data of tenants whose grace period is over. Each step can be repeated and the schema is dropped last, so
 * a purge that fails or whose node dies is repeated from the start on the next sweep. Like
 * {@link TenantTeardownMonitor}, it covers the monolith only.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnEEVersion
@ConditionalOnBooleanProperty("bytechef.tenant.deletion.enabled")
@ConditionalOnMultiTenant
public class TenantPurgeMonitor {

    private static final Logger log = LoggerFactory.getLogger(TenantPurgeMonitor.class);

    private final TenantDeletionService tenantDeletionService;
    private final TenantService tenantService;
    private final TenantTeardownExecutor tenantTeardownExecutor;

    @SuppressFBWarnings("EI")
    public TenantPurgeMonitor(
        TenantDeletionService tenantDeletionService, TenantService tenantService,
        TenantTeardownExecutor tenantTeardownExecutor) {

        this.tenantDeletionService = tenantDeletionService;
        this.tenantService = tenantService;
        this.tenantTeardownExecutor = tenantTeardownExecutor;
    }

    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT15M")
    public void purgeDueTenants() {
        for (TenantDeletion tenantDeletion : tenantDeletionService.getDuePurges()) {
            String tenantId = tenantDeletion.tenantId();

            try {
                TenantIdUtils.requireDeletable(tenantId);

                if (!tenantDeletionService.runPurgeExclusively(tenantId, () -> purge(tenantId))) {
                    log.debug("Another node purges tenant {}", tenantId);
                }
            } catch (RuntimeException runtimeException) {
                log.error("Purge of tenant {} failed, it is repeated on the next sweep", tenantId, runtimeException);
            }
        }
    }

    private void purge(String tenantId) {
        if (!isDue(tenantId)) {
            return;
        }

        if (hasSchema(tenantId) && !purgeData(tenantId)) {
            return;
        }

        tenantDeletionService.markPurged(tenantId);

        log.info("Tenant {} is purged", tenantId);
    }

    /**
     * Reads the deletion again under the lock: another node can have purged the tenant, and support can have cancelled
     * the deletion, since the sweep began.
     */
    private boolean isDue(String tenantId) {
        Instant now = Instant.now();

        Optional<TenantDeletion> tenantDeletionOptional = tenantDeletionService.fetchTenantDeletion(tenantId);

        return tenantDeletionOptional
            .filter(tenantDeletion -> tenantDeletion.status() == TenantDeletion.Status.PENDING_DELETION)
            .filter(tenantDeletion -> !now.isBefore(tenantDeletion.purgeAfter()))
            .filter(tenantDeletion -> !now.isBefore(
                tenantDeletion.requestedDate()
                    .plus(TenantTeardownMonitor.SETTLE_TIME)))
            .isPresent();
    }

    private boolean hasSchema(String tenantId) {
        List<String> tenantIds = tenantService.getTenantIdsIncludingPendingDeletion();

        return tenantIds.contains(tenantId);
    }

    private boolean purgeData(String tenantId) {
        TenantTeardownResult tenantTeardownResult = tenantTeardownExecutor.tearDown(tenantId);

        List<String> purgeBlockingFailures = tenantTeardownResult.purgeBlockingFailures();

        if (!purgeBlockingFailures.isEmpty()) {
            log.error("Tenant {} is not purged, because it still has to be stopped: {}", tenantId,
                purgeBlockingFailures);

            return false;
        }

        List<String> teardownFailures = tenantTeardownResult.failures();

        if (!teardownFailures.isEmpty()) {
            log.warn("Tenant {} is purged although not everything could be stopped: {}", tenantId, teardownFailures);
        }

        // The teardown can take long, and until here nothing is lost when support cancels the deletion
        if (!isDue(tenantId)) {
            return false;
        }

        List<String> purgeFailures = tenantTeardownExecutor.purge(tenantId);

        if (!purgeFailures.isEmpty()) {
            log.error(
                "Purge of tenant {} is incomplete, it is repeated on the next sweep: {}", tenantId, purgeFailures);

            return false;
        }

        tenantService.deleteTenant(tenantId);

        return true;
    }
}
