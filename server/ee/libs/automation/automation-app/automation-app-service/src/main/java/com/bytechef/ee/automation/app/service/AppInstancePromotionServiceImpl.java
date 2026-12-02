/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppInstancePromotionRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppInstancePromotionServiceImpl implements AppInstancePromotionService {

    private final AppInstancePromotionRepository appInstancePromotionRepository;

    @SuppressFBWarnings("EI")
    public AppInstancePromotionServiceImpl(AppInstancePromotionRepository appInstancePromotionRepository) {
        this.appInstancePromotionRepository = appInstancePromotionRepository;
    }

    @Override
    public AppInstancePromotion create(AppInstancePromotion appInstancePromotion) {
        return appInstancePromotionRepository.save(appInstancePromotion);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstancePromotion> fetchOpenPromotion(long targetAppInstanceId) {
        return appInstancePromotionRepository.findOpenByTargetAppInstanceId(targetAppInstanceId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppInstancePromotion> fetchLatestVisiblePromotion(long targetAppInstanceId) {
        return appInstancePromotionRepository.findLatestVisibleByTargetAppInstanceId(targetAppInstanceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppInstancePromotion> getOpenPromotions() {
        return appInstancePromotionRepository.findAllOpen();
    }

    @Override
    @Transactional(readOnly = true)
    public AppInstancePromotion getPromotion(long id) {
        return appInstancePromotionRepository.findById(id)
            .orElseThrow(() -> promotionNotFound(id));
    }

    @Override
    public AppInstancePromotion lockPromotion(long id) {
        return appInstancePromotionRepository.lockById(id)
            .orElseThrow(() -> promotionNotFound(id));
    }

    @Override
    public AppInstancePromotion update(AppInstancePromotion appInstancePromotion) {
        return appInstancePromotionRepository.save(appInstancePromotion);
    }

    private static ConfigurationException promotionNotFound(long id) {
        return new ConfigurationException(
            "App instance promotion %s not found".formatted(id), AppErrorType.APP_PROMOTION_TARGET_INVALID);
    }
}
