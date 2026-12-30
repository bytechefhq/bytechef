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

import java.time.Duration;

/**
 * @author Ivica Cardic
 */
public record RateLimitDecision(boolean allowed, boolean checked, Duration retryAfter) {

    public static final RateLimitDecision ALLOWED = new RateLimitDecision(true, true, Duration.ZERO);
    public static final RateLimitDecision UNCHECKED = new RateLimitDecision(true, false, Duration.ZERO);

    public static RateLimitDecision refused(Duration retryAfter) {
        return new RateLimitDecision(false, true, retryAfter);
    }

    public String getRefusalMessage() {
        return "Request limit reached. Try again in %d seconds.".formatted(getRetryAfterSeconds());
    }

    public long getRetryAfterSeconds() {
        Duration roundedUpRetryAfter = retryAfter.plusSeconds(1)
            .minusNanos(1);

        return roundedUpRetryAfter.toSeconds();
    }
}
