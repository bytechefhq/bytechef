/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.event.AppDeploymentFinishedEvent;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Finishes or undoes the open promotion of an app instance when one of its deployments ends.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionEventListener {

    private static final Logger log = LoggerFactory.getLogger(AppInstancePromotionEventListener.class);

    private final AppDeploymentService appDeploymentService;
    private final AppInstancePromotionApplier appInstancePromotionApplier;
    private final AppInstancePromotionService appInstancePromotionService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionEventListener(
        AppDeploymentService appDeploymentService, AppInstancePromotionApplier appInstancePromotionApplier,
        AppInstancePromotionService appInstancePromotionService) {

        this.appDeploymentService = appDeploymentService;
        this.appInstancePromotionApplier = appInstancePromotionApplier;
        this.appInstancePromotionService = appInstancePromotionService;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onAppDeploymentFinished(AppDeploymentFinishedEvent appDeploymentFinishedEvent) {
        try {
            finishOrUndoOpenPromotion(appDeploymentFinishedEvent);
        } catch (RuntimeException exception) {
            log.warn(
                "The open promotion of app instance {} could not be finished or undone after app deployment {} ended",
                appDeploymentFinishedEvent.appInstanceId(), appDeploymentFinishedEvent.appDeploymentId(), exception);
        }
    }

    private void finishOrUndoOpenPromotion(AppDeploymentFinishedEvent appDeploymentFinishedEvent) {
        Optional<AppInstancePromotion> openPromotionOptional = appInstancePromotionService.fetchOpenPromotion(
            appDeploymentFinishedEvent.appInstanceId());

        if (openPromotionOptional.isEmpty()) {
            return;
        }

        AppInstancePromotion openPromotion = openPromotionOptional.get();

        long promotionId = openPromotion.getId();
        long appDeploymentId = appDeploymentFinishedEvent.appDeploymentId();
        AppDeploymentStatus status = appDeploymentFinishedEvent.status();

        boolean promotedVersion = Objects.equals(
            openPromotion.getAppVersionId(), appDeploymentFinishedEvent.appVersionId());

        Long recordedAppDeploymentId = openPromotion.getAppDeploymentId();

        boolean promotedDeployment = recordedAppDeploymentId == null
            ? promotedVersion : recordedAppDeploymentId == appDeploymentId;

        if (status == AppDeploymentStatus.READY) {
            if (promotedVersion) {
                appInstancePromotionApplier.runStage3(promotionId, appDeploymentId);
            } else if (openPromotion.getStatus() == AppInstancePromotionStatus.BINDINGS_ONLY) {
                appInstancePromotionApplier.runFailurePath(
                    promotionId, AppInstancePromotionApplier.DIFFERENT_VERSION_DEPLOYED, false);
            }
        } else if (promotedDeployment &&
            (status == AppDeploymentStatus.FAILED || status == AppDeploymentStatus.CANCELED)) {

            AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

            appInstancePromotionApplier.runFailurePath(
                promotionId, appDeploymentId,
                AppInstancePromotionApplier.getDeploymentEndReason(status, appDeployment.getErrorMessage()), true);
        }
    }
}
