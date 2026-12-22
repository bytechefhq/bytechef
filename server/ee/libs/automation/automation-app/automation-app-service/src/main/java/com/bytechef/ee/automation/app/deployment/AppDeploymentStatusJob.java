/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.async.config.AsyncConfiguration;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Follows provider deployments that have not finished. Runs on {@code bytechef.app.deployment.poll-cron}; for every
 * deployment that is neither {@code READY}, {@code FAILED} nor {@code CANCELED} it asks the provider for the
 * deployment, on {@code appExecutor}, and applies the answer. A started deployment still unfinished
 * {@code bytechef.app.deployment.timeout} (30 minutes when that is unset or not positive) after its start is marked
 * {@code FAILED} without asking the provider. Waiting deployments are then started on the sweep's own thread, one at a
 * time. {@link #requestStart(long)} starts them sooner, in a single run on the task scheduler, without waiting for a
 * permit. Without {@code appExecutor} (it exists only when {@code bytechef.app.execution.concurrency-limit} is set)
 * nothing is started or followed, and a sweep that finds waiting deployments logs one warning.
 *
 * <p>
 * Every tenant is swept under its own context; a tenant whose sweep fails is logged and the remaining tenants are still
 * swept. A deployment without a tenant service sweeps the scheduler thread's current tenant.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppDeploymentStatusJob {

    private static final Logger log = LoggerFactory.getLogger(AppDeploymentStatusJob.class);

    private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(30);
    private static final Duration MAX_ANSWER_WAIT = Duration.ofMinutes(5);
    private static final long MAX_SWEEP_WAIT_MINUTES = 5;
    private static final String NO_ANSWER =
        "The hosting provider's answer was not received. It may have accepted the release: check there before you " +
            "retry it";
    private static final String NO_APP_EXECUTOR_WARNING =
        "Waiting app releases cannot start: there is no appExecutor (set bytechef.app.execution.concurrency-limit)";

    private final ObjectProvider<AsyncTaskExecutor> appExecutorProvider;
    private final ApplicationProperties applicationProperties;
    private final AppDeploymentService appDeploymentService;
    private final AppDeploymentSynchronizer appDeploymentSynchronizer;
    private final AppInstanceService appInstanceService;
    private final AppReleaseStarter appReleaseStarter;
    private final AtomicBoolean requestedRunScheduled = new AtomicBoolean();
    private final Queue<RequestedStart> requestedStarts = new ConcurrentLinkedQueue<>();
    private final ObjectProvider<TaskScheduler> taskSchedulerProvider;
    private final ObjectProvider<TenantService> tenantServiceProvider;

    @SuppressFBWarnings("EI")
    public AppDeploymentStatusJob(
        @Qualifier(AsyncConfiguration.APP_EXECUTOR) ObjectProvider<AsyncTaskExecutor> appExecutorProvider,
        ApplicationProperties applicationProperties, AppDeploymentService appDeploymentService,
        AppDeploymentSynchronizer appDeploymentSynchronizer, AppInstanceService appInstanceService,
        AppReleaseStarter appReleaseStarter, ObjectProvider<TaskScheduler> taskSchedulerProvider,
        ObjectProvider<TenantService> tenantServiceProvider) {

        this.appExecutorProvider = appExecutorProvider;
        this.applicationProperties = applicationProperties;
        this.appDeploymentService = appDeploymentService;
        this.appDeploymentSynchronizer = appDeploymentSynchronizer;
        this.appInstanceService = appInstanceService;
        this.appReleaseStarter = appReleaseStarter;
        this.taskSchedulerProvider = taskSchedulerProvider;
        this.tenantServiceProvider = tenantServiceProvider;
    }

    @Scheduled(cron = "${bytechef.app.deployment.poll-cron:*/30 * * * * *}")
    @SchedulerLock(name = "pollAppDeployments", lockAtLeastFor = "PT10S", lockAtMostFor = "PT10M")
    public void pollDeployments() {
        AsyncTaskExecutor appExecutor = appExecutorProvider.getIfAvailable();

        if (appExecutor == null) {
            if (hasWaitingDeployments()) {
                log.warn(NO_APP_EXECUTOR_WARNING);
            }

            return;
        }

        ApplicationProperties.App.Deployment deployment = applicationProperties.getApp()
            .getDeployment();

        Duration configuredTimeout = deployment.getTimeout();
        Duration timeout = configuredTimeout == null || configuredTimeout.isZero() || configuredTimeout.isNegative()
            ? DEFAULT_TIMEOUT : configuredTimeout;

        TenantService tenantService = tenantServiceProvider.getIfAvailable();

        if (tenantService == null) {
            pollDeploymentsForCurrentTenant(appExecutor, timeout);

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, () -> pollDeploymentsForCurrentTenant(appExecutor, timeout));
            } catch (RuntimeException exception) {
                log.warn("App deployment status sweep failed for tenant {}", tenantId, exception);
            }
        }
    }

    public void requestStart(long appInstanceId) {
        requestedStarts.add(new RequestedStart(TenantContext.getCurrentTenantId(), appInstanceId));

        scheduleRequestedRun();
    }

    private static String describe(Duration timeout) {
        long seconds = timeout.toSeconds();

        if (seconds % 60 == 0) {
            return "%d minutes".formatted(seconds / 60);
        }

        return "%d seconds".formatted(seconds);
    }

    private boolean hasWaitingDeployments() {
        TenantService tenantService = tenantServiceProvider.getIfAvailable();

        if (tenantService == null) {
            return hasWaitingDeploymentsForCurrentTenant();
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                if (TenantContext.callWithTenantId(tenantId, this::hasWaitingDeploymentsForCurrentTenant)) {
                    return true;
                }
            } catch (RuntimeException exception) {
                log.debug("Could not look for waiting app releases of tenant {}", tenantId, exception);
            }
        }

        return false;
    }

    private boolean hasWaitingDeploymentsForCurrentTenant() {
        return appDeploymentService.getNonTerminalAppDeployments()
            .stream()
            .anyMatch(appDeployment -> appDeployment.getStatus() == AppDeploymentStatus.QUEUED);
    }

    private static boolean isExpired(AppDeployment appDeployment, Duration timeout, Instant now) {
        Instant startedDate = appDeployment.getStartedDate();

        if (startedDate == null) {
            startedDate = appDeployment.getCreatedDate();
        }

        if (startedDate == null) {
            return false;
        }

        Instant deadline = startedDate.plus(timeout);

        return deadline.isBefore(now);
    }

    private void failExpiredDeployment(AppDeployment appDeployment, String errorMessage) {
        Optional<AppDeployment> failedAppDeployment;

        try {
            failedAppDeployment = appDeploymentSynchronizer.fail(appDeployment.getId(), errorMessage);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not mark app deployment {} as timed out ({})", appDeployment.getId(), exception.getClass()
                    .getName());

            return;
        }

        failedAppDeployment.ifPresent(failed -> {
            String providerDeploymentId = failed.getProviderDeploymentId();

            if (providerDeploymentId != null) {
                appDeploymentSynchronizer.cancelAtProvider(failed, providerDeploymentId);
            }
        });
    }

    private void pollDeployment(AppDeployment appDeployment, String providerDeploymentId) {
        try {
            AppInstance appInstance = appInstanceService.getAppInstance(appDeployment.getAppInstanceId());

            Long deploymentConnectionId = appInstance.getDeploymentConnectionId();
            Optional<AppDeploymentProvider> appDeploymentProvider = appDeploymentSynchronizer.fetchProvider(
                appDeployment.getProvider());

            if (deploymentConnectionId == null || appDeploymentProvider.isEmpty()) {
                log.debug(
                    "App deployment {} cannot be followed: no provider or no deployment connection",
                    appDeployment.getId());

                return;
            }

            AppDeploymentProvider provider = appDeploymentProvider.get();

            if (!appDeploymentSynchronizer.isConnectionOfProviderComponent(provider, deploymentConnectionId)) {
                appDeploymentSynchronizer.fail(
                    appDeployment.getId(), AppDeploymentSynchronizer.CONNECTION_COMPONENT_MISMATCH_MESSAGE);

                return;
            }

            ProviderDeployment providerDeployment = provider.getDeployment(
                new ProviderDeploymentRef(
                    deploymentConnectionId, appInstance.getDeploymentSettings(), providerDeploymentId));

            appDeploymentSynchronizer.applyProviderDeployment(appDeployment.getId(), providerDeployment);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not follow app deployment {} ({})", appDeployment.getId(), exception.getClass()
                    .getName());
        }
    }

    private void pollDeploymentsForCurrentTenant(AsyncTaskExecutor appExecutor, Duration timeout) {
        Instant now = Instant.now();
        String tenantId = TenantContext.getCurrentTenantId();
        List<CompletableFuture<Void>> pollFutures = new ArrayList<>();
        Set<Long> waitingAppInstanceIds = new LinkedHashSet<>();

        for (AppDeployment appDeployment : appDeploymentService.getNonTerminalAppDeployments()) {
            String providerDeploymentId = appDeployment.getProviderDeploymentId();

            if (appDeployment.getStatus() == AppDeploymentStatus.QUEUED) {
                waitingAppInstanceIds.add(appDeployment.getAppInstanceId());
            } else if (providerDeploymentId == null) {
                if (isExpired(appDeployment, MAX_ANSWER_WAIT, now)) {
                    pollFutures.add(
                        runAsync(appExecutor, tenantId, () -> failExpiredDeployment(appDeployment, NO_ANSWER)));
                }
            } else if (isExpired(appDeployment, timeout, now)) {
                pollFutures.add(
                    runAsync(
                        appExecutor, tenantId,
                        () -> failExpiredDeployment(
                            appDeployment, "The deployment did not finish within " + describe(timeout))));
            } else {
                pollFutures.add(
                    runAsync(appExecutor, tenantId, () -> pollDeployment(appDeployment, providerDeploymentId)));
            }
        }

        await(pollFutures, tenantId);

        for (long appInstanceId : waitingAppInstanceIds) {
            startQueued(appInstanceId);
        }
    }

    private static CompletableFuture<Void> runAsync(
        AsyncTaskExecutor appExecutor, String tenantId, TenantContext.Runnable runnable) {

        return CompletableFuture.runAsync(() -> TenantContext.runWithTenantId(tenantId, runnable), appExecutor);
    }

    private void scheduleRequestedRun() {
        if (requestedStarts.isEmpty() || !requestedRunScheduled.compareAndSet(false, true)) {
            return;
        }

        TaskScheduler taskScheduler = taskSchedulerProvider.getIfUnique();

        if (taskScheduler == null) {
            requestedStarts.clear();
            requestedRunScheduled.set(false);

            log.debug("Requested app releases wait for the next sweep: there is no task scheduler");

            return;
        }

        try {
            taskScheduler.schedule(this::startRequestedReleases, Instant.now());
        } catch (RuntimeException exception) {
            requestedStarts.clear();
            requestedRunScheduled.set(false);

            log.warn(
                "Requested app releases wait for the next sweep ({})", exception.getClass()
                    .getName());
        }
    }

    private void startRequestedReleases() {
        try {
            if (appExecutorProvider.getIfAvailable() == null) {
                requestedStarts.clear();

                log.warn(NO_APP_EXECUTOR_WARNING);

                return;
            }

            while (true) {
                RequestedStart requestedStart = requestedStarts.poll();

                if (requestedStart == null) {
                    break;
                }

                TenantContext.runWithTenantId(
                    requestedStart.tenantId(), () -> startQueued(requestedStart.appInstanceId()));
            }
        } finally {
            requestedRunScheduled.set(false);
        }

        scheduleRequestedRun();
    }

    private void startQueued(long appInstanceId) {
        try {
            appReleaseStarter.startQueued(appInstanceId);
        } catch (RuntimeException exception) {
            log.warn(
                "Could not start the waiting release of app instance {} ({})", appInstanceId, exception.getClass()
                    .getName());
        }
    }

    private static void await(List<CompletableFuture<Void>> futures, String tenantId) {
        if (futures.isEmpty()) {
            return;
        }

        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .orTimeout(MAX_SWEEP_WAIT_MINUTES, TimeUnit.MINUTES)
                .join();
        } catch (CompletionException completionException) {
            log.warn(
                "App deployment status sweep for tenant {} did not finish within {} minutes", tenantId,
                MAX_SWEEP_WAIT_MINUTES);
        }
    }

    private record RequestedStart(String tenantId, long appInstanceId) {
    }
}
