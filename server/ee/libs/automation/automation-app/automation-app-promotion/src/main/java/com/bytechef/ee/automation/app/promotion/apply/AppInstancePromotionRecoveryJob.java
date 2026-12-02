/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Finishes or undoes the open promotions whose deployment event was missed. Runs on
 * {@code bytechef.app.promotion.recovery-cron}; it calls no hosting provider, so it does not use {@code appExecutor}.
 * An open promotion of a terminated target is failed first. A {@code DEPLOYING} promotion is matched to the target's
 * deployment of its version created at or after the promotion, as the event does: {@code READY} runs stage 3,
 * {@code FAILED} or {@code CANCELED} runs the failure path with a revert, a deployment still running is left alone, and
 * none after 15 minutes fails the promotion. A {@code BINDINGS_ONLY} promotion whose version is the target's current
 * deployment runs stage 3.
 *
 * <p>
 * Every tenant is swept under its own context. Each promotion is handled on its own, so one failure is logged by class
 * name and does not stop the sweep.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionRecoveryJob {

    static final String DEPLOYMENT_NEVER_STARTED = "the deployment never started";

    private static final Logger log = LoggerFactory.getLogger(AppInstancePromotionRecoveryJob.class);

    private static final int DEPLOYMENT_LOOKUP_LIMIT = 50;
    private static final Duration DEPLOYMENT_START_DEADLINE = Duration.ofMinutes(15);

    private final AppDeploymentService appDeploymentService;
    private final AppInstancePromotionApplier appInstancePromotionApplier;
    private final AppInstancePromotionService appInstancePromotionService;
    private final AppInstanceService appInstanceService;
    private final ObjectProvider<Clock> clockProvider;
    private final ObjectProvider<TenantService> tenantServiceProvider;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionRecoveryJob(
        AppDeploymentService appDeploymentService, AppInstancePromotionApplier appInstancePromotionApplier,
        AppInstancePromotionService appInstancePromotionService, AppInstanceService appInstanceService,
        ObjectProvider<Clock> clockProvider, ObjectProvider<TenantService> tenantServiceProvider) {

        this.appDeploymentService = appDeploymentService;
        this.appInstancePromotionApplier = appInstancePromotionApplier;
        this.appInstancePromotionService = appInstancePromotionService;
        this.appInstanceService = appInstanceService;
        this.clockProvider = clockProvider;
        this.tenantServiceProvider = tenantServiceProvider;
    }

    @Scheduled(cron = "${bytechef.app.promotion.recovery-cron:0 */5 * * * *}")
    @SchedulerLock(name = "recoverAppInstancePromotions", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void recover() {
        TenantService tenantService = tenantServiceProvider.getIfAvailable();

        if (tenantService == null) {
            recoverForCurrentTenant();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, this::recoverForCurrentTenant);
            } catch (RuntimeException exception) {
                Class<? extends RuntimeException> exceptionClass = exception.getClass();

                log.warn(
                    "App instance promotion recovery failed for tenant {} ({})", tenantId, exceptionClass.getName());
            }
        }
    }

    private AppDeployment findPromotionDeployment(AppInstancePromotion appInstancePromotion) {
        List<AppDeployment> appDeployments = appDeploymentService.getAppDeployments(
            appInstancePromotion.getTargetAppInstanceId(), DEPLOYMENT_LOOKUP_LIMIT);

        for (AppDeployment appDeployment : appDeployments) {
            Instant createdDate = appDeployment.getCreatedDate();

            if (Objects.equals(appDeployment.getAppVersionId(), appInstancePromotion.getAppVersionId()) &&
                createdDate != null && !createdDate.isBefore(appInstancePromotion.getCreatedDate())) {

                return appDeployment;
            }
        }

        return null;
    }

    private void recoverBindingsOnlyPromotion(AppInstancePromotion appInstancePromotion, AppInstance target) {
        Long currentAppDeploymentId = target.getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            return;
        }

        AppDeployment currentAppDeployment = appDeploymentService.getAppDeployment(currentAppDeploymentId);

        if (Objects.equals(currentAppDeployment.getAppVersionId(), appInstancePromotion.getAppVersionId())) {
            appInstancePromotionApplier.runStage3(appInstancePromotion.getId(), currentAppDeploymentId);
        }
    }

    private void recoverDeployingPromotion(AppInstancePromotion appInstancePromotion) {
        long promotionId = appInstancePromotion.getId();

        AppDeployment appDeployment = findPromotionDeployment(appInstancePromotion);

        if (appDeployment == null) {
            Clock clock = clockProvider.getIfAvailable(Clock::systemUTC);
            Instant createdDate = appInstancePromotion.getCreatedDate();

            Instant deadline = createdDate.plus(DEPLOYMENT_START_DEADLINE);
            Instant now = clock.instant();

            if (!now.isBefore(deadline)) {

                appInstancePromotionApplier.runFailurePath(promotionId, DEPLOYMENT_NEVER_STARTED, true);
            }

            return;
        }

        long appDeploymentId = appDeployment.getId();
        AppDeploymentStatus status = appDeployment.getStatus();

        if (status == AppDeploymentStatus.READY) {
            appInstancePromotionApplier.runStage3(promotionId, appDeploymentId);
        } else if (status == AppDeploymentStatus.FAILED || status == AppDeploymentStatus.CANCELED) {
            appInstancePromotionApplier.runFailurePath(
                promotionId, appDeploymentId,
                AppInstancePromotionApplier.getDeploymentEndReason(status, appDeployment.getErrorMessage()), true);
        }
    }

    private void recoverForCurrentTenant() {
        for (AppInstancePromotion appInstancePromotion : appInstancePromotionService.getOpenPromotions()) {
            try {
                recoverPromotion(appInstancePromotion);
            } catch (RuntimeException exception) {
                Class<? extends RuntimeException> exceptionClass = exception.getClass();

                log.warn(
                    "App instance promotion {} could not be recovered ({})", appInstancePromotion.getId(),
                    exceptionClass.getName());
            }
        }
    }

    private void recoverPromotion(AppInstancePromotion appInstancePromotion) {
        AppInstance target = appInstanceService.getAppInstance(appInstancePromotion.getTargetAppInstanceId());

        if (target.getStatus() == AppInstanceStatus.TERMINATED) {
            appInstancePromotionApplier.runFailurePath(
                appInstancePromotion.getId(), AppInstancePromotionApplier.INSTANCE_TERMINATED, false);

            return;
        }

        if (appInstancePromotion.getStatus() == AppInstancePromotionStatus.DEPLOYING) {
            recoverDeployingPromotion(appInstancePromotion);
        } else {
            recoverBindingsOnlyPromotion(appInstancePromotion, target);
        }
    }
}
