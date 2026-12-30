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

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
final class LocalRateLimiterTest extends AbstractRateLimiterTest {

    private final AtomicLong currentNanos = new AtomicLong(Long.MAX_VALUE - 1_000);
    private final LocalRateLimiter localRateLimiter = new LocalRateLimiter(currentNanos::get);

    @Override
    protected RateLimiter getRateLimiter() {
        return localRateLimiter;
    }

    @Test
    void testRequestIsAllowedAgainAfterTheAnnouncedWait() {
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(6, 1);

        for (int i = 0; i < 6; i++) {
            assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();
        }

        RateLimitDecision rateLimitDecision = localRateLimiter.tryConsume("tenant", rateLimitPolicy);

        assertThat(rateLimitDecision.getRetryAfterSeconds()).isEqualTo(10);

        advance(Duration.ofSeconds(9));

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isFalse();

        advance(Duration.ofSeconds(1));

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();
        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isFalse();
    }

    @Test
    void testIdleTimeDoesNotAccumulateMoreThanTheBurst() {
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(2, 1);

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();

        advance(Duration.ofHours(5));

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();
        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();
        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isFalse();
    }

    @Test
    void testChangedPolicyAppliesToAnExistingBucket() {
        assertThat(isAllowed(localRateLimiter, "tenant", new RateLimitPolicy(100, 2))).isTrue();

        RateLimitPolicy lowerRateLimitPolicy = new RateLimitPolicy(1, 1);

        assertThat(isAllowed(localRateLimiter, "tenant", lowerRateLimitPolicy)).isTrue();
        assertThat(isAllowed(localRateLimiter, "tenant", lowerRateLimitPolicy)).isFalse();
    }

    @Test
    void testLargestPolicyIsAccepted() {
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(Integer.MAX_VALUE, Integer.MAX_VALUE);

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();

        advance(Duration.ofHours(1));

        assertThat(isAllowed(localRateLimiter, "tenant", rateLimitPolicy)).isTrue();
    }

    @Test
    void testIdleBucketsExpire() {
        localRateLimiter.tryConsume("tenant", new RateLimitPolicy(1, 2));

        advance(Duration.ofSeconds(119));

        assertThat(localRateLimiter.getBucketCount()).isEqualTo(1);

        advance(Duration.ofSeconds(2));

        assertThat(localRateLimiter.getBucketCount()).isZero();
    }

    @Test
    void testManyTenantsDoNotResetEachOther() {
        int tenantCount = 20_000;
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(1, 1);

        for (int i = 0; i < tenantCount; i++) {
            assertThat(isAllowed(localRateLimiter, "tenant" + i, rateLimitPolicy)).isTrue();
        }

        for (int i = 0; i < tenantCount; i++) {
            assertThat(isAllowed(localRateLimiter, "tenant" + i, rateLimitPolicy)).isFalse();
        }

        advance(Duration.ofMinutes(2));

        assertThat(localRateLimiter.getBucketCount()).isZero();
    }

    private void advance(Duration duration) {
        currentNanos.addAndGet(duration.toNanos());
    }
}
