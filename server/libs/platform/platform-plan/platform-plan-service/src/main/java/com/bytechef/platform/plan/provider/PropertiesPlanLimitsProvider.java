/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.plan.provider;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.plan.domain.PlanLimits;

/**
 * @author Ivica Cardic
 */
public class PropertiesPlanLimitsProvider implements PlanLimitsProvider {

    private final PlanLimits planLimits;

    public PropertiesPlanLimitsProvider(ApplicationProperties.Plan.Limits limits) {
        this.planLimits = new PlanLimits(
            limits.getApiRequestsPerMinute(), limits.getAsyncRequestsPerMinute(),
            limits.getConnectedUserRequestsPerMinute(), limits.getMaxConcurrentExecutions(),
            limits.getSyncRequestsPerMinute(), limits.getBurstMultiplier(), limits.getStaleExecutionAfter());
    }

    @Override
    public PlanLimits getPlanLimits(String tenantId) {
        return planLimits;
    }
}
