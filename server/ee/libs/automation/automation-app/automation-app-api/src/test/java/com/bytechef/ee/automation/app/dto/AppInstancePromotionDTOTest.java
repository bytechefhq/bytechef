/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppInstancePromotionDTOTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-12-02T10:00:00Z");

    private static final AppVersionDTO APP_VERSION = new AppVersionDTO(
        7L, 1L, "1.0", null, null, null, "admin", CREATED_DATE);

    @Test
    void testAnOpenRowCountsAppliedWideningsAndPendingNarrowingsAndRetargets() {
        AppInstancePromotionDTO appInstancePromotionDTO = AppInstancePromotionDTO.of(
            promotion(
                AppInstancePromotionStatus.DEPLOYING,
                Map.of(
                    "appliedChanges", List.of(change("WIDENING"), change("WIDENING")),
                    "pendingChanges", List.of(change("NARROWING"), change("RETARGET"), change("RETARGET")),
                    "revertedChanges", List.of(),
                    "skippedChanges", List.of(),
                    "warnings", List.of("a warning"))),
            APP_VERSION, null);

        assertThat(appInstancePromotionDTO.widenings()).isEqualTo(2);
        assertThat(appInstancePromotionDTO.narrowings()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.retargets()).isEqualTo(2);
        assertThat(appInstancePromotionDTO.skipped()).isZero();
        assertThat(appInstancePromotionDTO.reverted()).isZero();
        assertThat(appInstancePromotionDTO.warnings()).containsExactly("a warning");
        assertThat(appInstancePromotionDTO.ciDeployRequired()).isFalse();
        assertThat(appInstancePromotionDTO.deployment()).isNull();
        assertThat(appInstancePromotionDTO.version()).isEqualTo(APP_VERSION);
    }

    @Test
    void testABindingsOnlyRowRequiresACiDeploy() {
        AppInstancePromotionDTO appInstancePromotionDTO = AppInstancePromotionDTO.of(
            promotion(AppInstancePromotionStatus.BINDINGS_ONLY, Map.of("pendingChanges", List.of(change("NARROWING")))),
            APP_VERSION, null);

        assertThat(appInstancePromotionDTO.ciDeployRequired()).isTrue();
        assertThat(appInstancePromotionDTO.narrowings()).isEqualTo(1);
    }

    @Test
    void testACompletedRowCountsTheNarrowingsAndRetargetsThatWereApplied() {
        AppInstancePromotionDTO appInstancePromotionDTO = AppInstancePromotionDTO.of(
            promotion(
                AppInstancePromotionStatus.COMPLETED,
                Map.of(
                    "appliedChanges", List.of(change("WIDENING"), change("NARROWING"), change("RETARGET")),
                    "pendingChanges", List.of(),
                    "skippedChanges", List.of(change("NARROWING")))),
            APP_VERSION, null);

        assertThat(appInstancePromotionDTO.widenings()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.narrowings()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.retargets()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.skipped()).isEqualTo(1);
    }

    @Test
    void testAFailedRowCountsASkippedWideningAsBothSkippedAndWidening() {
        AppInstancePromotion appInstancePromotion = promotion(
            AppInstancePromotionStatus.FAILED,
            Map.of(
                "appliedChanges", List.of(change("WIDENING")),
                "droppedChanges", List.of(change("NARROWING")),
                "pendingChanges", List.of(),
                "revertedChanges", List.of(change("WIDENING"), change("WIDENING")),
                "skippedChanges", List.of(change("WIDENING"))));

        appInstancePromotion.setReason("Dropped");

        AppInstancePromotionDTO appInstancePromotionDTO = AppInstancePromotionDTO.of(
            appInstancePromotion, APP_VERSION, null);

        assertThat(appInstancePromotionDTO.widenings()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.narrowings()).isZero();
        assertThat(appInstancePromotionDTO.retargets()).isZero();
        assertThat(appInstancePromotionDTO.skipped()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.reverted()).isEqualTo(2);
        assertThat(appInstancePromotionDTO.reason()).isEqualTo("Dropped");
        assertThat(appInstancePromotionDTO.status()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(appInstancePromotionDTO.createdDate()).isEqualTo(CREATED_DATE);
    }

    @Test
    void testARowWithNoRecordedChangesCountsNothing() {
        AppInstancePromotionDTO appInstancePromotionDTO = AppInstancePromotionDTO.of(
            promotion(AppInstancePromotionStatus.DEPLOYING, Map.of()), APP_VERSION, null);

        assertThat(appInstancePromotionDTO.widenings()).isZero();
        assertThat(appInstancePromotionDTO.narrowings()).isZero();
        assertThat(appInstancePromotionDTO.retargets()).isZero();
        assertThat(appInstancePromotionDTO.skipped()).isZero();
        assertThat(appInstancePromotionDTO.reverted()).isZero();
        assertThat(appInstancePromotionDTO.warnings()).isEmpty();
    }

    private static Map<String, Object> change(String changeClass) {
        return Map.of("changeClass", changeClass, "key", "crm");
    }

    private static AppInstancePromotion promotion(AppInstancePromotionStatus status, Map<String, ?> changes) {
        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setAppVersionId(7L);
        appInstancePromotion.setChanges(changes);
        appInstancePromotion.setCreatedDate(CREATED_DATE);
        appInstancePromotion.setId(3L);
        appInstancePromotion.setStatus(status);
        appInstancePromotion.setTargetAppInstanceId(50L);

        return appInstancePromotion;
    }
}
