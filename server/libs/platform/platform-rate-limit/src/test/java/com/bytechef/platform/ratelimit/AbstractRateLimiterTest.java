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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
abstract class AbstractRateLimiterTest {

    private static final RateLimitPolicy ONE_REQUEST_PER_MINUTE = new RateLimitPolicy(1, 1);

    private final String key = String.valueOf(UUID.randomUUID());

    protected abstract RateLimiter getRateLimiter();

    @Test
    void testAllowsTheBurstAndRefusesTheNextRequest() {
        RateLimiter rateLimiter = getRateLimiter();
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(3, 2);

        for (int i = 0; i < 6; i++) {
            assertThat(isAllowed(rateLimiter, key, rateLimitPolicy)).isTrue();
        }

        RateLimitDecision rateLimitDecision = rateLimiter.tryConsume(key, rateLimitPolicy);

        assertThat(rateLimitDecision.allowed()).isFalse();
        assertThat(rateLimitDecision.retryAfter()).isBetween(Duration.ofSeconds(1), Duration.ofSeconds(20));
        assertThat(rateLimitDecision.getRetryAfterSeconds()).isBetween(1L, 20L);
    }

    @Test
    void testKeysDoNotShareABucket() {
        RateLimiter rateLimiter = getRateLimiter();

        assertThat(isAllowed(rateLimiter, key, ONE_REQUEST_PER_MINUTE)).isTrue();
        assertThat(isAllowed(rateLimiter, key, ONE_REQUEST_PER_MINUTE)).isFalse();
        assertThat(isAllowed(rateLimiter, key + "-other", ONE_REQUEST_PER_MINUTE)).isTrue();
    }

    @Test
    void testParallelRequestsDoNotExceedTheBurst() throws Exception {
        RateLimiter rateLimiter = getRateLimiter();
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(5, 1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(8)) {
            List<Future<Boolean>> futures = IntStream.range(0, 40)
                .mapToObj(index -> executorService.submit(() -> isAllowed(rateLimiter, key, rateLimitPolicy)))
                .toList();

            int allowedCount = 0;

            for (Future<Boolean> future : futures) {
                if (future.get()) {
                    allowedCount++;
                }
            }

            assertThat(allowedCount).isEqualTo(5);
        }
    }

    protected static boolean isAllowed(RateLimiter rateLimiter, String key, RateLimitPolicy rateLimitPolicy) {
        RateLimitDecision rateLimitDecision = rateLimiter.tryConsume(key, rateLimitPolicy);

        return rateLimitDecision.allowed();
    }
}
