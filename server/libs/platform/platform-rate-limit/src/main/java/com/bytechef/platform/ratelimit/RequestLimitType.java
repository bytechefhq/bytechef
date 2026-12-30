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

package com.bytechef.platform.ratelimit;

import com.bytechef.platform.plan.domain.PlanLimits;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public enum RequestLimitType {

    A2A("a2a", PlanLimits::syncRequestsPerMinute),
    API("api", PlanLimits::apiRequestsPerMinute),
    CONNECTED_USER("connected_user", PlanLimits::connectedUserRequestsPerMinute),
    MCP("mcp", PlanLimits::syncRequestsPerMinute),
    RUN("run", PlanLimits::asyncRequestsPerMinute),
    SYNC("sync", PlanLimits::syncRequestsPerMinute);

    private final String label;
    private final Function<PlanLimits, @Nullable Integer> requestsPerMinuteFunction;

    RequestLimitType(String label, Function<PlanLimits, @Nullable Integer> requestsPerMinuteFunction) {
        this.label = label;
        this.requestsPerMinuteFunction = requestsPerMinuteFunction;
    }

    String getLabel() {
        return label;
    }

    @Nullable
    Integer getRequestsPerMinute(PlanLimits planLimits) {
        return requestsPerMinuteFunction.apply(planLimits);
    }
}
