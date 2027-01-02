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

import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * @author Ivica Cardic
 */
public class RedisRateLimiter implements AutoCloseable, RateLimiter {

    static final String KEY_PREFIX = "bytechef:rate-limit:";

    private static final long PAUSE_AFTER_FAILURE_NANOS = TimeUnit.SECONDS.toNanos(5);

    private static final RedisScript<Long> TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>("""
        local capacity = tonumber(ARGV[1])
        local request_cost = tonumber(ARGV[2])
        local time = redis.call('TIME')
        local now = tonumber(time[1]) * 1000000 + tonumber(time[2])
        local bucket = redis.call('HMGET', KEYS[1], 'available', 'updated')
        local available = tonumber(bucket[1]) or capacity
        local updated = tonumber(bucket[2]) or now

        available = math.min(capacity, available + math.max(0, now - updated))

        if available < request_cost then
            return request_cost - available
        end

        redis.call('HSET', KEYS[1], 'available', available - request_cost, 'updated', now)
        redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / 1000))

        return 0
        """, Long.class);

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    private volatile boolean available;
    private final LettuceConnectionFactory lettuceConnectionFactory;
    private volatile long pauseEndNanos;
    private final AtomicBoolean probing = new AtomicBoolean();
    private final StringRedisTemplate stringRedisTemplate;
    private final Ticker ticker;
    private final WarningThrottle warningThrottle = new WarningThrottle();

    public RedisRateLimiter(LettuceConnectionFactory lettuceConnectionFactory) {
        this(ShortTimeoutConnectionFactories.create(lettuceConnectionFactory), Ticker.systemTicker());
    }

    RedisRateLimiter(LettuceConnectionFactory lettuceConnectionFactory, Ticker ticker) {
        this.lettuceConnectionFactory = lettuceConnectionFactory;
        this.pauseEndNanos = ticker.read();
        this.stringRedisTemplate = new StringRedisTemplate(lettuceConnectionFactory);
        this.ticker = ticker;
    }

    @Override
    public void close() {
        lettuceConnectionFactory.destroy();
    }

    @Override
    public RateLimitDecision tryConsume(String key, RateLimitPolicy rateLimitPolicy) {
        if (available) {
            return consume(key, rateLimitPolicy);
        }

        if (!probing.compareAndSet(false, true)) {
            return RateLimitDecision.UNCHECKED;
        }

        try {
            if (ticker.read() - pauseEndNanos < 0) {
                return RateLimitDecision.UNCHECKED;
            }

            return consume(key, rateLimitPolicy);
        } finally {
            probing.set(false);
        }
    }

    private RateLimitDecision consume(String key, RateLimitPolicy rateLimitPolicy) {
        long retryAfterMicros;

        try {
            Long result = stringRedisTemplate.execute(
                TOKEN_BUCKET_SCRIPT, List.of(KEY_PREFIX + key),
                String.valueOf(rateLimitPolicy.getCapacity(TimeUnit.MICROSECONDS)),
                String.valueOf(rateLimitPolicy.getRequestCost(TimeUnit.MICROSECONDS)));

            retryAfterMicros = Objects.requireNonNull(result, "The request limit script returned no result");
        } catch (RuntimeException runtimeException) {
            pauseEndNanos = ticker.read() + PAUSE_AFTER_FAILURE_NANOS;
            available = false;

            if (warningThrottle.tryAcquire("redis")) {
                log.warn("Request limits could not be checked in Redis, requests are allowed", runtimeException);
            }

            return RateLimitDecision.UNCHECKED;
        }

        available = true;

        if (retryAfterMicros <= 0) {
            return RateLimitDecision.ALLOWED;
        }

        return RateLimitDecision.refused(Duration.of(retryAfterMicros, ChronoUnit.MICROS));
    }
}
