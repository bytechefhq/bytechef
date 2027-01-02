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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/**
 * @author Ivica Cardic
 */
class RedisRateLimiterTest {

    private static final RateLimitPolicy ONE_REQUEST_PER_MINUTE = new RateLimitPolicy(1, 1);

    @Test
    @SuppressFBWarnings("UNENCRYPTED_SERVER_SOCKET")
    void testParallelRequestsDoNotWaitForEachOtherWhenRedisNeverAnswered() throws Exception {
        try (ServerSocket silentServerSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            InetAddress inetAddress = silentServerSocket.getInetAddress();

            LettuceConnectionFactory silentConnectionFactory = new LettuceConnectionFactory(
                inetAddress.getHostAddress(), silentServerSocket.getLocalPort());

            silentConnectionFactory.afterPropertiesSet();

            try (RedisRateLimiter redisRateLimiter = new RedisRateLimiter(silentConnectionFactory);
                ExecutorService executorService = Executors.newFixedThreadPool(40)) {

                long startNanos = System.nanoTime();

                List<Future<RateLimitDecision>> futures = IntStream.range(0, 40)
                    .mapToObj(
                        index -> executorService.submit(
                            () -> redisRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE)))
                    .toList();

                for (Future<RateLimitDecision> future : futures) {
                    assertThat(future.get()).isEqualTo(RateLimitDecision.UNCHECKED);
                }

                assertThat(Duration.ofNanos(System.nanoTime() - startNanos)).isLessThan(Duration.ofSeconds(4));
            } finally {
                silentConnectionFactory.destroy();
            }
        }
    }

    @Test
    void testScriptWithoutAResultIsAFailure() {
        AtomicLong currentNanos = new AtomicLong();
        LettuceConnectionFactory lettuceConnectionFactory = mock(LettuceConnectionFactory.class);
        RedisConnection redisConnection = mock(RedisConnection.class);

        when(lettuceConnectionFactory.getConnection()).thenReturn(redisConnection);
        when(redisConnection.evalSha(anyString(), any(), anyInt(), any(byte[][].class)))
            .thenReturn(null, null, 0L);

        try (RedisRateLimiter redisRateLimiter = new RedisRateLimiter(lettuceConnectionFactory, currentNanos::get)) {
            assertThat(redisRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                .isEqualTo(RateLimitDecision.UNCHECKED);
            assertThat(redisRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                .isEqualTo(RateLimitDecision.UNCHECKED);

            verify(lettuceConnectionFactory, times(1)).getConnection();

            currentNanos.addAndGet(Duration.ofSeconds(6)
                .toNanos());

            assertThat(redisRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                .isEqualTo(RateLimitDecision.UNCHECKED);

            currentNanos.addAndGet(Duration.ofSeconds(6)
                .toNanos());

            assertThat(redisRateLimiter.tryConsume("tenant", ONE_REQUEST_PER_MINUTE))
                .isEqualTo(RateLimitDecision.ALLOWED);
        }
    }
}
