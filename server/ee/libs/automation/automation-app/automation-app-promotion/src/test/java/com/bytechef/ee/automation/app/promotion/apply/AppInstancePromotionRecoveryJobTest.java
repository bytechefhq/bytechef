/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.tenant.service.TenantService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppInstancePromotionRecoveryJobTest {

    private static final long APP_VERSION_ID = 21L;
    private static final long OTHER_APP_VERSION_ID = 22L;
    private static final long DEPLOYMENT_ID = 31L;
    private static final long PROMOTION_ID = 41L;
    private static final long SECOND_PROMOTION_ID = 42L;
    private static final long TARGET_ID = 51L;
    private static final Instant NOW = Instant.parse("2026-12-02T12:00:00Z");

    private final AppDeploymentService appDeploymentService = mock(AppDeploymentService.class);
    private final AppInstancePromotionApplier appInstancePromotionApplier = mock(AppInstancePromotionApplier.class);
    private final AppInstancePromotionService appInstancePromotionService = mock(AppInstancePromotionService.class);
    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);

    private AppInstancePromotionRecoveryJob appInstancePromotionRecoveryJob;

    @BeforeEach
    void beforeEach() {
        appInstancePromotionRecoveryJob = createJob();
    }

    @Test
    void testRecoverRunsStage3ForAReadyDeployment() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(3));
        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments(deployment(DEPLOYMENT_ID, APP_VERSION_ID, AppDeploymentStatus.READY, Duration.ofMinutes(2)));

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runStage3(PROMOTION_ID, DEPLOYMENT_ID);
        verify(appInstancePromotionApplier, never()).runFailurePath(anyLong(), anyString(), anyBoolean());
    }

    @Test
    void testRecoverFailsWithRevertForAFailedDeployment() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(3));
        givenTarget(AppInstanceStatus.ACTIVE, null);

        AppDeployment failedDeployment = deployment(
            DEPLOYMENT_ID, APP_VERSION_ID, AppDeploymentStatus.FAILED, Duration.ofMinutes(2));

        when(failedDeployment.getErrorMessage()).thenReturn("build exploded");

        givenDeployments(failedDeployment);

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runFailurePath(PROMOTION_ID, DEPLOYMENT_ID, "build exploded", true);
    }

    @Test
    void testRecoverFailsAPromotionWhoseDeploymentNeverStartedAfter15Minutes() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(15));
        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments();

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runFailurePath(PROMOTION_ID, "the deployment never started", true);
    }

    @Test
    void testRecoverLeavesARunningDeploymentAlone() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(40));
        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments(
            deployment(DEPLOYMENT_ID, APP_VERSION_ID, AppDeploymentStatus.BUILDING, Duration.ofMinutes(39)));

        appInstancePromotionRecoveryJob.recover();

        verifyNothingApplied();
    }

    @Test
    void testRecoverLeavesAYoungPromotionWithoutDeploymentAlone() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(14));
        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments();

        appInstancePromotionRecoveryJob.recover();

        verifyNothingApplied();
    }

    @Test
    void testRecoverIgnoresDeploymentsOfAnotherVersionOrOlderThanThePromotion() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(3));
        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments(
            deployment(DEPLOYMENT_ID, OTHER_APP_VERSION_ID, AppDeploymentStatus.READY, Duration.ofMinutes(2)),
            deployment(DEPLOYMENT_ID + 1, APP_VERSION_ID, AppDeploymentStatus.READY, Duration.ofMinutes(4)));

        appInstancePromotionRecoveryJob.recover();

        verifyNothingApplied();
    }

    @Test
    void testRecoverCompletesABindingsOnlyPromotionWhoseVersionIsCurrent() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.BINDINGS_ONLY, Duration.ofHours(2));
        givenTarget(AppInstanceStatus.ACTIVE, DEPLOYMENT_ID);

        AppDeployment currentDeployment = deployment(
            DEPLOYMENT_ID, APP_VERSION_ID, AppDeploymentStatus.READY, Duration.ofMinutes(1));

        when(appDeploymentService.getAppDeployment(DEPLOYMENT_ID)).thenReturn(currentDeployment);

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runStage3(PROMOTION_ID, DEPLOYMENT_ID);
    }

    @Test
    void testRecoverLeavesABindingsOnlyPromotionAloneWhileAnotherVersionIsCurrent() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.BINDINGS_ONLY, Duration.ofHours(2));
        givenTarget(AppInstanceStatus.ACTIVE, DEPLOYMENT_ID);

        AppDeployment currentDeployment = deployment(
            DEPLOYMENT_ID, OTHER_APP_VERSION_ID, AppDeploymentStatus.READY, Duration.ofMinutes(1));

        when(appDeploymentService.getAppDeployment(DEPLOYMENT_ID)).thenReturn(currentDeployment);

        appInstancePromotionRecoveryJob.recover();

        verifyNothingApplied();
    }

    @Test
    void testRecoverFailsAnOpenPromotionOfATerminatedTarget() {
        givenOpenPromotion(PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(1));
        givenTarget(AppInstanceStatus.TERMINATED, null);

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runFailurePath(PROMOTION_ID, "instance terminated", false);
        verify(appInstancePromotionApplier, never()).runStage3(anyLong());
        verify(appInstancePromotionApplier, never()).runStage3(anyLong(), anyLong());
    }

    @Test
    void testRecoverContinuesAfterOnePromotionThrows() {
        AppInstancePromotion firstPromotion = promotion(
            PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(20));
        AppInstancePromotion secondPromotion = promotion(
            SECOND_PROMOTION_ID, AppInstancePromotionStatus.DEPLOYING, Duration.ofMinutes(20));

        when(appInstancePromotionService.getOpenPromotions()).thenReturn(List.of(firstPromotion, secondPromotion));

        givenTarget(AppInstanceStatus.ACTIVE, null);
        givenDeployments();

        doThrow(new IllegalStateException("boom")).when(appInstancePromotionApplier)
            .runFailurePath(PROMOTION_ID, "the deployment never started", true);

        appInstancePromotionRecoveryJob.recover();

        verify(appInstancePromotionApplier).runFailurePath(SECOND_PROMOTION_ID, "the deployment never started", true);
    }

    @Test
    void testRecoverRunsOnOneCoordinatorAtATime() throws NoSuchMethodException {
        SchedulerLock schedulerLock = AppInstancePromotionRecoveryJob.class
            .getMethod("recover")
            .getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("recoverAppInstancePromotions");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT1M");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT10M");
    }

    private AppInstancePromotionRecoveryJob createJob() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("clock", Clock.fixed(NOW, ZoneOffset.UTC));

        return new AppInstancePromotionRecoveryJob(
            appDeploymentService, appInstancePromotionApplier, appInstancePromotionService, appInstanceService,
            beanFactory.getBeanProvider(Clock.class), beanFactory.getBeanProvider(TenantService.class));
    }

    private AppDeployment deployment(long id, long appVersionId, AppDeploymentStatus status, Duration age) {
        AppDeployment appDeployment = mock(AppDeployment.class);

        when(appDeployment.getId()).thenReturn(id);
        when(appDeployment.getAppVersionId()).thenReturn(appVersionId);
        when(appDeployment.getStatus()).thenReturn(status);
        when(appDeployment.getCreatedDate()).thenReturn(NOW.minus(age));

        return appDeployment;
    }

    private void givenDeployments(AppDeployment... appDeployments) {
        when(appDeploymentService.getAppDeployments(TARGET_ID, 50)).thenReturn(List.of(appDeployments));
    }

    private void givenOpenPromotion(long id, AppInstancePromotionStatus status, Duration age) {
        when(appInstancePromotionService.getOpenPromotions()).thenReturn(List.of(promotion(id, status, age)));
    }

    private void givenTarget(AppInstanceStatus status, Long currentAppDeploymentId) {
        AppInstance appInstance = mock(AppInstance.class);

        when(appInstance.getStatus()).thenReturn(status);
        when(appInstance.getCurrentAppDeploymentId()).thenReturn(currentAppDeploymentId);
        when(appInstanceService.getAppInstance(TARGET_ID)).thenReturn(appInstance);
    }

    private AppInstancePromotion promotion(long id, AppInstancePromotionStatus status, Duration age) {
        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setAppVersionId(APP_VERSION_ID);
        appInstancePromotion.setCreatedDate(NOW.minus(age));
        appInstancePromotion.setId(id);
        appInstancePromotion.setStatus(status);
        appInstancePromotion.setTargetAppInstanceId(TARGET_ID);

        return appInstancePromotion;
    }

    private void verifyNothingApplied() {
        verify(appInstancePromotionApplier, never()).runStage3(anyLong());
        verify(appInstancePromotionApplier, never()).runStage3(anyLong(), anyLong());
        verify(appInstancePromotionApplier, never()).runFailurePath(anyLong(), anyString(), anyBoolean());
        verify(appInstancePromotionApplier, never()).runFailurePath(anyLong(), anyLong(), anyString(), anyBoolean());
    }
}
