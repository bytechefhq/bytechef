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

package com.bytechef.platform.plan.domain;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record PlanLimits(
    @Nullable Integer apiRequestsPerMinute, @Nullable Integer asyncRequestsPerMinute,
    @Nullable Integer connectedUserRequestsPerMinute,
    @Nullable Integer maxConcurrentExecutions, @Nullable Integer syncRequestsPerMinute, int burstMultiplier,
    @Nullable Duration staleExecutionAfter) {

    public static final PlanLimits UNLIMITED = new PlanLimits(null, null, null, null, null, 1, null);

    public PlanLimits {
        validateLimit("apiRequestsPerMinute", apiRequestsPerMinute);
        validateLimit("asyncRequestsPerMinute", asyncRequestsPerMinute);
        validateLimit("connectedUserRequestsPerMinute", connectedUserRequestsPerMinute);
        validateLimit("maxConcurrentExecutions", maxConcurrentExecutions);
        validateLimit("syncRequestsPerMinute", syncRequestsPerMinute);

        if (burstMultiplier < 1) {
            throw new IllegalArgumentException(
                "Plan limit burstMultiplier must be at least 1, but it is " + burstMultiplier);
        }

        if (maxConcurrentExecutions != null &&
            (staleExecutionAfter == null || !staleExecutionAfter.isPositive())) {

            throw new IllegalArgumentException(
                "Plan limit maxConcurrentExecutions needs a positive staleExecutionAfter, but it is " +
                    staleExecutionAfter);
        }
    }

    private static void validateLimit(String name, @Nullable Integer limit) {
        if (limit != null && limit < 1) {
            throw new IllegalArgumentException(
                "Plan limit %s must be at least 1, but it is %d. Leave it unset for no limit".formatted(name, limit));
        }
    }
}
