/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.repository.AppBuilderPlanRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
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
public class AppBuilderPlanServiceImpl implements AppBuilderPlanService {

    private final AppBuilderPlanRepository appBuilderPlanRepository;

    @SuppressFBWarnings("EI")
    public AppBuilderPlanServiceImpl(AppBuilderPlanRepository appBuilderPlanRepository) {
        this.appBuilderPlanRepository = appBuilderPlanRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppBuilderPlan> fetchAppBuilderPlan(long appId) {
        return appBuilderPlanRepository.findByAppId(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppBuilderPlan> getAppBuilderPlans(Collection<Long> appIds) {
        if (appIds.isEmpty()) {
            return List.of();
        }

        return appBuilderPlanRepository.findAllByAppIdIn(appIds);
    }

    @Override
    public AppBuilderPlan save(AppBuilderPlan appBuilderPlan) {
        return appBuilderPlanRepository.save(appBuilderPlan);
    }
}
