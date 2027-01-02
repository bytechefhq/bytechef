/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppBuilderPlanService {

    Optional<AppBuilderPlan> fetchAppBuilderPlan(long appId);

    List<AppBuilderPlan> getAppBuilderPlans(Collection<Long> appIds);

    AppBuilderPlan save(AppBuilderPlan appBuilderPlan);
}
