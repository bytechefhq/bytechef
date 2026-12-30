/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.monitor;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Stops everything a tenant pending deletion still has running, and repeats it until nothing fails. It covers the
 * monolith only: in a distributed deployment no single app has all the {@link TenantTeardownContributor}s.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class TenantTeardownMonitor {

    /**
     * Other nodes notice a request up to 30 seconds late and can start work until then. A teardown that began earlier
     * than this after the request does not count as the last one.
     */
    static final Duration SETTLE_TIME = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(TenantTeardownMonitor.class);

    private final TenantDeletionService tenantDeletionService;
    private final List<TenantTeardownContributor> tenantTeardownContributors;

    @SuppressFBWarnings("EI")
    public TenantTeardownMonitor(
        TenantDeletionService tenantDeletionService, List<TenantTeardownContributor> tenantTeardownContributors) {

        this.tenantDeletionService = tenantDeletionService;
        this.tenantTeardownContributors = tenantTeardownContributors;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT15M")
    @SchedulerLock(name = "tenantTeardownMonitor", lockAtLeastFor = "PT5M", lockAtMostFor = "PT1H")
    public void tearDownPendingTenants() {
        for (TenantDeletion tenantDeletion : tenantDeletionService.getPendingTeardowns()) {
            String tenantId = tenantDeletion.tenantId();

            try {
                tearDown(tenantDeletion);
            } catch (Exception exception) {
                log.error("Teardown of tenant {} failed, it is repeated on the next sweep", tenantId, exception);
            }
        }
    }

    private void tearDown(TenantDeletion tenantDeletion) throws Exception {
        String tenantId = tenantDeletion.tenantId();
        Instant startDate = Instant.now();

        List<String> failures = new ArrayList<>();

        TenantAccessGuard.runAsTeardown(
            () -> TenantContext.runWithTenantId(
                tenantId, () -> SecurityUtils.runAsSystem(() -> failures.addAll(runContributors(tenantId)))));

        if (!failures.isEmpty()) {
            log.warn("Teardown of tenant {} is incomplete, it is repeated on the next sweep: {}", tenantId, failures);

            return;
        }

        Instant settledDate = tenantDeletion.requestedDate()
            .plus(SETTLE_TIME);

        if (startDate.isBefore(settledDate)) {
            return;
        }

        tenantDeletionService.markTornDown(tenantId);

        log.info("Teardown of tenant {} is complete", tenantId);
    }

    private List<String> runContributors(String tenantId) {
        List<String> failures = new ArrayList<>();

        for (TenantTeardownContributor tenantTeardownContributor : tenantTeardownContributors) {
            Class<?> contributorClass = tenantTeardownContributor.getClass();

            try {
                failures.addAll(tenantTeardownContributor.tearDown());
            } catch (RuntimeException runtimeException) {
                log.error(
                    "Teardown {} failed for tenant {}", contributorClass.getSimpleName(), tenantId, runtimeException);

                failures.add(contributorClass.getSimpleName() + ": " + runtimeException.getMessage());
            }
        }

        return failures;
    }
}
