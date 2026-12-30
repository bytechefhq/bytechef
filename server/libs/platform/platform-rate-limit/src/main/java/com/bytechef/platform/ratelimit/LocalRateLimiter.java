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

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * @author Ivica Cardic
 */
public class LocalRateLimiter implements RateLimiter {

    private final Ticker ticker;
    private final Cache<String, TokenBucket> tokenBuckets;

    public LocalRateLimiter() {
        this(Ticker.systemTicker());
    }

    LocalRateLimiter(Ticker ticker) {
        this.ticker = ticker;
        this.tokenBuckets = Caffeine.newBuilder()
            .executor(Runnable::run)
            .expireAfter(Expiry.<String, TokenBucket>accessing((key, tokenBucket) -> tokenBucket.getRefillDuration()))
            .ticker(ticker)
            .build();
    }

    @Override
    public RateLimitDecision tryConsume(String key, RateLimitPolicy rateLimitPolicy) {
        TokenBucket tokenBucket = tokenBuckets.get(key, bucketKey -> new TokenBucket(rateLimitPolicy, ticker));

        return tokenBucket.tryConsume(rateLimitPolicy);
    }

    long getBucketCount() {
        tokenBuckets.cleanUp();

        return tokenBuckets.estimatedSize();
    }

    private static final class TokenBucket {

        private long availableNanos;
        private volatile long capacityNanos;
        private final Ticker ticker;
        private long updatedNanos;

        private TokenBucket(RateLimitPolicy rateLimitPolicy, Ticker ticker) {
            this.capacityNanos = rateLimitPolicy.getCapacity(TimeUnit.NANOSECONDS);
            this.availableNanos = capacityNanos;
            this.ticker = ticker;
            this.updatedNanos = ticker.read();
        }

        private Duration getRefillDuration() {
            return Duration.ofNanos(capacityNanos);
        }

        private synchronized RateLimitDecision tryConsume(RateLimitPolicy rateLimitPolicy) {
            capacityNanos = rateLimitPolicy.getCapacity(TimeUnit.NANOSECONDS);

            refill();

            long requestCostNanos = rateLimitPolicy.getRequestCost(TimeUnit.NANOSECONDS);

            if (availableNanos < requestCostNanos) {
                return RateLimitDecision.refused(Duration.ofNanos(requestCostNanos - availableNanos));
            }

            availableNanos -= requestCostNanos;

            return RateLimitDecision.ALLOWED;
        }

        private void refill() {
            long currentNanos = ticker.read();

            long elapsedNanos = currentNanos - updatedNanos;

            updatedNanos = currentNanos;

            if (elapsedNanos >= capacityNanos - availableNanos) {
                availableNanos = capacityNanos;
            } else {
                availableNanos += elapsedNanos;
            }
        }
    }
}
