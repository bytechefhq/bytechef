/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.APPLIED_CHANGES;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.CHANGE_CLASS;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.NARROWING;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.PENDING_CHANGES;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.RETARGET;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.REVERTED_CHANGES;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.SKIPPED_CHANGES;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.WARNINGS;
import static com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges.WIDENING;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * An app instance's visible promotion: the latest one when it is open, or failed with skipped changes and not
 * dismissed. The counts come from the recorded changes by change class: {@code widenings} are the widenings still
 * applied, {@code narrowings} and {@code retargets} the ones still pending while the promotion is open and the ones
 * applied once it completed, {@code skipped} the changes that were left alone and {@code reverted} the widenings that
 * were undone. A skipped widening on a failed promotion is still applied, so it is counted in both {@code widenings}
 * and {@code skipped}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppInstancePromotionDTO(
    long id, AppInstancePromotionStatus status, AppVersionDTO version, @Nullable AppDeploymentDTO deployment,
    int widenings, int narrowings, int retargets, int skipped, int reverted, List<String> warnings,
    @Nullable String reason, boolean ciDeployRequired, Instant createdDate) {

    public AppInstancePromotionDTO {
        warnings = List.copyOf(warnings);
    }

    public static AppInstancePromotionDTO of(
        AppInstancePromotion appInstancePromotion, AppVersionDTO appVersion, @Nullable AppDeploymentDTO appDeployment) {

        Map<String, ?> changes = appInstancePromotion.getChanges();
        AppInstancePromotionStatus status = appInstancePromotion.getStatus();

        List<?> appliedChanges = getList(changes, APPLIED_CHANGES);
        List<?> deferredChanges = status == AppInstancePromotionStatus.COMPLETED
            ? appliedChanges : getList(changes, PENDING_CHANGES);
        List<?> revertedChanges = getList(changes, REVERTED_CHANGES);
        List<?> skippedChanges = getList(changes, SKIPPED_CHANGES);

        return new AppInstancePromotionDTO(
            appInstancePromotion.getId(), status, appVersion, appDeployment, count(appliedChanges, WIDENING),
            count(deferredChanges, NARROWING), count(deferredChanges, RETARGET), skippedChanges.size(),
            revertedChanges.size(), getWarnings(changes), appInstancePromotion.getReason(),
            status == AppInstancePromotionStatus.BINDINGS_ONLY, appInstancePromotion.getCreatedDate());
    }

    private static int count(List<?> recordedChanges, String changeClass) {
        int count = 0;

        for (Object recordedChange : recordedChanges) {
            if (recordedChange instanceof Map<?, ?> recordedChangeMap &&
                changeClass.equals(recordedChangeMap.get(CHANGE_CLASS))) {

                count++;
            }
        }

        return count;
    }

    private static List<?> getList(Map<String, ?> changes, String name) {
        return changes.get(name) instanceof List<?> list ? list : List.of();
    }

    private static List<String> getWarnings(Map<String, ?> changes) {
        List<?> warnings = getList(changes, WARNINGS);

        return warnings.stream()
            .map(String::valueOf)
            .toList();
    }
}
