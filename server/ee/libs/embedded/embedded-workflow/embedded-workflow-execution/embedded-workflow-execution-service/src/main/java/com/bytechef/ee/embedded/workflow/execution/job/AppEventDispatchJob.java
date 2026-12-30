/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.job;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Sends the start event again for App Event runs that were created but never started, and forgets old idempotency keys.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppEventDispatchJob {

    private static final Logger log = LoggerFactory.getLogger(AppEventDispatchJob.class);

    private static final String IDEMPOTENCY_KEY_RETENTION_PROPERTY =
        "bytechef.embedded.app-event.idempotency-key-retention";
    private static final int START_BATCH_SIZE = 100;
    private static final Duration START_GRACE_PERIOD = Duration.ofMinutes(1);

    private final AppEventDispatchService appEventDispatchService;
    private final AppEventRequestService appEventRequestService;
    private final Duration idempotencyKeyRetention;
    private final JobFacade jobFacade;
    private final TenantService tenantService;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public AppEventDispatchJob(
        AppEventDispatchService appEventDispatchService, AppEventRequestService appEventRequestService,
        ApplicationProperties applicationProperties, JobFacade jobFacade, TenantService tenantService) {

        this.appEventDispatchService = appEventDispatchService;
        this.appEventRequestService = appEventRequestService;
        this.idempotencyKeyRetention = getIdempotencyKeyRetention(applicationProperties);
        this.jobFacade = jobFacade;
        this.tenantService = tenantService;
    }

    @Scheduled(fixedDelay = 2, timeUnit = TimeUnit.MINUTES)
    @SchedulerLock(name = "startCreatedAppEventJobs", lockAtLeastFor = "PT30S", lockAtMostFor = "PT10M")
    public void startCreatedJobs() {
        Instant startRequestedBefore = Instant.now()
            .minus(START_GRACE_PERIOD);

        runForEachTenant(() -> startJobsRequestedBefore(startRequestedBefore));
    }

    @Scheduled(cron = "0 15 * * * ?")
    @SchedulerLock(name = "purgeExpiredAppEventRequests", lockAtLeastFor = "PT5M", lockAtMostFor = "PT1H")
    public void purgeExpiredRequests() {
        Instant lastUsedBefore = Instant.now()
            .minus(idempotencyKeyRetention);

        runForEachTenant(() -> purgeRequestsLastUsedBefore(lastUsedBefore));
    }

    private static Duration getIdempotencyKeyRetention(ApplicationProperties applicationProperties) {
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.AppEvent appEvent = embedded.getAppEvent();

        Duration idempotencyKeyRetention = Objects.requireNonNull(
            appEvent.getIdempotencyKeyRetention(), IDEMPOTENCY_KEY_RETENTION_PROPERTY + " must be set");

        if (idempotencyKeyRetention.isNegative() || idempotencyKeyRetention.isZero()) {
            throw new IllegalStateException(
                IDEMPOTENCY_KEY_RETENTION_PROPERTY + " must be greater than 0, but is " + idempotencyKeyRetention);
        }

        return idempotencyKeyRetention;
    }

    private static void logJobsToStart(List<AppEventDispatch> appEventDispatches) {
        Instant oldestCreatedDate = appEventDispatches.stream()
            .map(AppEventDispatch::getCreatedDate)
            .filter(Objects::nonNull)
            .min(Comparator.naturalOrder())
            .orElse(null);

        log.warn(
            "Tenant {}: {} App Event run(s){} were created but not started, the oldest at {}. Sending their start " +
                "events again",
            TenantContext.getCurrentTenantId(), appEventDispatches.size(),
            appEventDispatches.size() == START_BATCH_SIZE ? " (the limit of one pass)" : "", oldestCreatedDate);
    }

    private void purgeRequestsLastUsedBefore(Instant lastUsedBefore) {
        int deleted = appEventRequestService.deleteAppEventRequestsLastUsedBefore(lastUsedBefore);

        if (deleted > 0) {
            log.info("App Event request retention: deleted {} row(s) last used before {}", deleted, lastUsedBefore);
        } else {
            log.debug("App Event request retention: no rows last used before {}", lastUsedBefore);
        }
    }

    private void runForEachTenant(Runnable task) {
        if (!tenantService.isMultiTenantEnabled()) {
            task.run();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, task::run);
            } catch (RuntimeException exception) {
                log.error("App Event background task failed for tenant {}", tenantId, exception);
            }
        }
    }

    private void startJobsRequestedBefore(Instant startRequestedBefore) {
        List<AppEventDispatch> appEventDispatches = appEventDispatchService.getDispatchesToStart(
            startRequestedBefore, START_BATCH_SIZE);

        if (!appEventDispatches.isEmpty()) {
            logJobsToStart(appEventDispatches);
        }

        for (AppEventDispatch appEventDispatch : appEventDispatches) {
            long appEventDispatchId = Objects.requireNonNull(appEventDispatch.getId());
            long jobId = appEventDispatch.getJobId();

            try {
                // The date is updated first, so a run that cannot be started moves to the end of the list and does not
                // block the others.
                appEventDispatchService.updateStartRequestedDate(appEventDispatchId, Instant.now());

                jobFacade.startCreatedJob(jobId);
            } catch (RuntimeException exception) {
                log.error(
                    "Could not start job {} of App Event dispatch {}", jobId, appEventDispatchId, exception);
            }
        }
    }
}
