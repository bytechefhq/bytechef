/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionTerminationHook;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppInstancePromotionTerminationHookImpl implements AppInstancePromotionTerminationHook {

    private final AppInstancePromotionApplier appInstancePromotionApplier;
    private final AppInstancePromotionService appInstancePromotionService;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionTerminationHookImpl(
        AppInstancePromotionApplier appInstancePromotionApplier,
        AppInstancePromotionService appInstancePromotionService) {

        this.appInstancePromotionApplier = appInstancePromotionApplier;
        this.appInstancePromotionService = appInstancePromotionService;
    }

    @Override
    public void onAppInstanceTerminating(long appInstanceId) {
        Optional<AppInstancePromotion> openPromotionOptional =
            appInstancePromotionService.fetchOpenPromotion(appInstanceId);

        if (openPromotionOptional.isPresent()) {
            AppInstancePromotion openPromotion = openPromotionOptional.get();

            appInstancePromotionApplier.runFailurePath(
                openPromotion.getId(), AppInstancePromotionApplier.INSTANCE_TERMINATED, false);
        }
    }
}
