/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * An app instance's visible promotion: the open one, or the latest failed one that was not dismissed. The counts come
 * from the recorded changes by change class: {@code widenings} are the widenings still applied, {@code narrowings} and
 * {@code retargets} the ones still pending while the promotion is open and the ones applied once it completed,
 * {@code skipped} the changes that were left alone and {@code reverted} the widenings that were undone. A skipped
 * widening on a failed promotion is still applied, so it is counted in both {@code widenings} and {@code skipped}.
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

    private static final String APPLIED_CHANGES = "appliedChanges";
    private static final String CHANGE_CLASS = "changeClass";
    private static final String NARROWING = "NARROWING";
    private static final String PENDING_CHANGES = "pendingChanges";
    private static final String RETARGET = "RETARGET";
    private static final String REVERTED_CHANGES = "revertedChanges";
    private static final String SKIPPED_CHANGES = "skippedChanges";
    private static final String WARNINGS = "warnings";
    private static final String WIDENING = "WIDENING";

    public AppInstancePromotionDTO {
        warnings = List.copyOf(warnings);
    }

    public static AppInstancePromotionDTO of(
        AppInstancePromotion appInstancePromotion, AppVersionDTO appVersion, @Nullable AppDeploymentDTO appDeployment) {

        Map<String, ?> changes = appInstancePromotion.getChanges();
        AppInstancePromotionStatus status = appInstancePromotion.getStatus();

        List<?> deferredChanges = status == AppInstancePromotionStatus.COMPLETED
            ? getList(changes, APPLIED_CHANGES) : getList(changes, PENDING_CHANGES);

        return new AppInstancePromotionDTO(
            appInstancePromotion.getId(), status, appVersion, appDeployment,
            count(getList(changes, APPLIED_CHANGES), WIDENING), count(deferredChanges, NARROWING),
            count(deferredChanges, RETARGET), getList(changes, SKIPPED_CHANGES).size(),
            getList(changes, REVERTED_CHANGES).size(), getWarnings(changes), appInstancePromotion.getReason(),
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
        return getList(changes, WARNINGS).stream()
            .map(String::valueOf)
            .toList();
    }
}
