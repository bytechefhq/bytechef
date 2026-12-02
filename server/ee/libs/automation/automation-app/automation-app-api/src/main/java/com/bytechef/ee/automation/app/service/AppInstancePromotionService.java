/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppInstancePromotionService {

    AppInstancePromotion create(AppInstancePromotion appInstancePromotion);

    /**
     * Returns the target's newest promotion that completed.
     */
    Optional<AppInstancePromotion> fetchLatestCompletedPromotion(long targetAppInstanceId);

    /**
     * Returns the target's promotion that is still deploying or waiting for its bindings.
     */
    Optional<AppInstancePromotion> fetchOpenPromotion(long targetAppInstanceId);

    /**
     * Returns the target's newest promotion when it is open, or failed with skipped changes and not dismissed. A newer
     * promotion of any other kind hides an older failure.
     */
    Optional<AppInstancePromotion> fetchPendingPromotion(long targetAppInstanceId);

    List<AppInstancePromotion> getOpenPromotions();

    /**
     * @throws com.bytechef.exception.ConfigurationException with {@code APP_PROMOTION_TARGET_INVALID} when there is no
     *                                                       such promotion
     */
    AppInstancePromotion getPromotion(long id);

    /**
     * Reads the promotion under a row lock held until the transaction ends.
     */
    AppInstancePromotion lockPromotion(long id);

    AppInstancePromotion update(AppInstancePromotion appInstancePromotion);
}
