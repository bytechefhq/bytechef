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

import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStaticMasterReplicaConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class RedisRateLimiterIntTest extends AbstractRateLimiterTest {

    private static final RateLimitPolicy ONE_REQUEST_PER_MINUTE = new RateLimitPolicy(1, 1);
    private static final RateLimitPolicy TWO_REQUESTS_PER_MINUTE = new RateLimitPolicy(2, 1);

    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory lettuceConnectionFactory;
    private static RedisRateLimiter redisRateLimiter;

    @BeforeAll
    static void beforeAll() {
        lettuceConnectionFactory = createConnectionFactory(redis);
        redisRateLimiter = new RedisRateLimiter(createConnectionFactory(redis), Ticker.systemTicker());

        assertThat(redisRateLimiter.tryConsume("warm-up", TWO_REQUESTS_PER_MINUTE))
            .isEqualTo(RateLimitDecision.ALLOWED);
    }

    @AfterAll
    static void afterAll() {
        redisRateLimiter.close();
        lettuceConnectionFactory.destroy();
    }

    @Override
    protected RateLimiter getRateLimiter() {
        return redisRateLimiter;
    }

    @Test
    void testNodesShareOneBucket() {
        String key = String.valueOf(UUID.randomUUID());

        try (RedisRateLimiter otherRedisRateLimiter = new RedisRateLimiter(
            createConnectionFactory(redis), Ticker.systemTicker())) {

            assertThat(isAllowed(redisRateLimiter, key, TWO_REQUESTS_PER_MINUTE)).isTrue();
            assertThat(isAllowed(otherRedisRateLimiter, key, TWO_REQUESTS_PER_MINUTE)).isTrue();
            assertThat(isAllowed(redisRateLimiter, key, TWO_REQUESTS_PER_MINUTE)).isFalse();
            assertThat(isAllowed(otherRedisRateLimiter, key, TWO_REQUESTS_PER_MINUTE)).isFalse();
        }
    }

    @Test
    void testRequestIsAllowedAgainAfterTheAnnouncedWait() throws Exception {
        String key = String.valueOf(UUID.randomUUID());
        RateLimitPolicy rateLimitPolicy = new RateLimitPolicy(15, 1);

        Duration retryAfter = consumeUntilRefused(redisRateLimiter, key, rateLimitPolicy);

        assertThat(retryAfter).isBetween(Duration.ofMillis(1), Duration.ofSeconds(4));

        Thread.sleep(retryAfter.plusMillis(50));

        assertThat(isAllowed(redisRateLimiter, key, rateLimitPolicy)).isTrue();
        assertThat(isAllowed(redisRateLimiter, key, rateLimitPolicy)).isFalse();
    }

    @Test
    void testStaticMasterReplicaConfigurationIsUsed() {
        String key = String.valueOf(UUID.randomUUID());

        LettuceConnectionFactory masterReplicaConnectionFactory = new LettuceConnectionFactory(
            new RedisStaticMasterReplicaConfiguration(redis.getHost(), redis.getMappedPort(6379)));

        masterReplicaConnectionFactory.afterPropertiesSet();

        try (RedisRateLimiter masterReplicaRateLimiter = new RedisRateLimiter(masterReplicaConnectionFactory)) {
            for (int i = 0; i < 5 && !hasBucket(key); i++) {
                masterReplicaRateLimiter.tryConsume(key, TWO_REQUESTS_PER_MINUTE);
            }

            assertThat(hasBucket(key)).isTrue();
        } finally {
            masterReplicaConnectionFactory.destroy();
        }
    }

    @Test
    void testRequestsAreAllowedUncheckedWhenRedisRefusesTheConnection() {
        try (GenericContainer<?> protectedRedis = new GenericContainer<>("redis:8-alpine")
            .withCommand("redis-server", "--requirepass", String.valueOf(UUID.randomUUID()))
            .withExposedPorts(6379)) {

            protectedRedis.start();

            LettuceConnectionFactory protectedConnectionFactory = createConnectionFactory(protectedRedis);

            try (RedisRateLimiter protectedRateLimiter = new RedisRateLimiter(protectedConnectionFactory)) {
                for (int i = 0; i < 5; i++) {
                    assertThat(protectedRateLimiter.tryConsume("tenant", TWO_REQUESTS_PER_MINUTE))
                        .isEqualTo(RateLimitDecision.UNCHECKED);
                }
            } finally {
                protectedConnectionFactory.destroy();
            }
        }
    }

    @Test
    void testBucketsExpire() {
        String key = String.valueOf(UUID.randomUUID());

        redisRateLimiter.tryConsume(key, new RateLimitPolicy(1, 2));

        StringRedisTemplate stringRedisTemplate = new StringRedisTemplate(lettuceConnectionFactory);

        assertThat(stringRedisTemplate.getExpire(RedisRateLimiter.KEY_PREFIX + key, TimeUnit.SECONDS))
            .isBetween(110L, 120L);
    }

    @Test
    void testRequestsAreAllowedWhenRedisStops() {
        AtomicLong currentNanos = new AtomicLong();

        try (GenericContainer<?> stoppedRedis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379)) {
            stoppedRedis.start();

            LettuceConnectionFactory stoppedConnectionFactory = createConnectionFactory(stoppedRedis);

            try (RedisRateLimiter stoppedRateLimiter = new RedisRateLimiter(
                ShortTimeoutConnectionFactories.create(stoppedConnectionFactory), currentNanos::get)) {

                assertThat(isRefusedAgain(stoppedRateLimiter, currentNanos)).isTrue();

                stoppedRedis.stop();

                long startNanos = System.nanoTime();

                for (int i = 0; i < 5; i++) {
                    assertThat(stoppedRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                        .isEqualTo(RateLimitDecision.UNCHECKED);

                    currentNanos.addAndGet(TimeUnit.SECONDS.toNanos(6));
                }

                assertThat(Duration.ofNanos(System.nanoTime() - startNanos)).isLessThan(Duration.ofSeconds(5));
            } finally {
                stoppedConnectionFactory.destroy();
            }
        }
    }

    @Test
    void testRequestsAreAllowedWhileRedisHangsAndLimitedAgainAfterwards() {
        AtomicLong currentNanos = new AtomicLong();

        try (GenericContainer<?> pausedRedis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379)) {
            pausedRedis.start();

            LettuceConnectionFactory pausedConnectionFactory = createConnectionFactory(pausedRedis);

            try (RedisRateLimiter pausedRateLimiter = new RedisRateLimiter(
                ShortTimeoutConnectionFactories.create(pausedConnectionFactory), currentNanos::get)) {

                assertThat(isRefusedAgain(pausedRateLimiter, currentNanos)).isTrue();

                pausedRedis.getDockerClient()
                    .pauseContainerCmd(pausedRedis.getContainerId())
                    .exec();

                long startNanos = System.nanoTime();

                for (int i = 0; i < 50; i++) {
                    assertThat(pausedRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                        .isEqualTo(RateLimitDecision.UNCHECKED);
                }

                assertThat(Duration.ofNanos(System.nanoTime() - startNanos)).isLessThan(Duration.ofSeconds(2));

                pausedRedis.getDockerClient()
                    .unpauseContainerCmd(pausedRedis.getContainerId())
                    .exec();

                assertThat(pausedRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                    .isEqualTo(RateLimitDecision.UNCHECKED);

                assertThat(isRefusedAgain(pausedRateLimiter, currentNanos)).isTrue();
            } finally {
                pausedConnectionFactory.destroy();
            }
        }
    }

    private static Duration consumeUntilRefused(
        RateLimiter rateLimiter, String key, RateLimitPolicy rateLimitPolicy) {

        for (int i = 0; i < 200; i++) {
            RateLimitDecision rateLimitDecision = rateLimiter.tryConsume(key, rateLimitPolicy);

            if (!rateLimitDecision.allowed()) {
                return rateLimitDecision.retryAfter();
            }
        }

        throw new AssertionError("No request was refused");
    }

    private static boolean hasBucket(String key) {
        StringRedisTemplate stringRedisTemplate = new StringRedisTemplate(lettuceConnectionFactory);

        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(RedisRateLimiter.KEY_PREFIX + key));
    }

    private static boolean isRefusedAgain(RateLimiter rateLimiter, AtomicLong currentNanos) {
        for (int i = 0; i < 20; i++) {
            if (!isAllowed(rateLimiter, "tenant", ONE_REQUEST_PER_MINUTE)) {
                return true;
            }

            currentNanos.addAndGet(TimeUnit.SECONDS.toNanos(6));
        }

        return false;
    }

    private static LettuceConnectionFactory createConnectionFactory(GenericContainer<?> container) {
        LettuceConnectionFactory connectionFactory = new LettuceConnectionFactory(
            container.getHost(), container.getMappedPort(6379));

        connectionFactory.afterPropertiesSet();

        return connectionFactory;
    }
}
