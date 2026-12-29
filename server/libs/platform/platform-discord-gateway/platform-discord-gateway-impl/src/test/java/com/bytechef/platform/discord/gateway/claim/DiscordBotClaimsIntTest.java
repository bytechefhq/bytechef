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

package com.bytechef.platform.discord.gateway.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.cache.CacheManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Testcontainers
class DiscordBotClaimsIntTest {

    private static final String CACHE_NAME = "claims";
    private static final Duration TIME_TO_LIVE = Duration.ofSeconds(2);

    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    @Test
    void testOneOfTwoServersWinsEveryRound() {
        runWithTwoServers((firstDiscordBotClaims, secondDiscordBotClaims) -> {
            try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
                for (int round = 0; round < 20; round++) {
                    String botId = "round-" + round;

                    List<Callable<Boolean>> callables = List.of(
                        () -> firstDiscordBotClaims.claimOrRenew(botId),
                        () -> secondDiscordBotClaims.claimOrRenew(botId));

                    int winners = 0;

                    for (Future<Boolean> future : executorService.invokeAll(callables)) {
                        winners += future.get() ? 1 : 0;
                    }

                    assertThat(winners).isEqualTo(1);
                }
            }
        });
    }

    @Test
    void testClaimRunsOutWithoutARenewal() {
        runWithTwoServers((firstDiscordBotClaims, secondDiscordBotClaims) -> {
            assertThat(firstDiscordBotClaims.claimOrRenew("expiring")).isTrue();
            assertThat(secondDiscordBotClaims.claimOrRenew("expiring")).isFalse();

            await().atMost(Duration.ofSeconds(10))
                .until(() -> secondDiscordBotClaims.claimOrRenew("expiring"));

            assertThat(firstDiscordBotClaims.claimOrRenew("expiring")).isFalse();
        });
    }

    @Test
    void testRenewalExtendsTheClaim() {
        runWithTwoServers((firstDiscordBotClaims, secondDiscordBotClaims) -> await()
            .pollInterval(Duration.ofMillis(300))
            .during(TIME_TO_LIVE.plusSeconds(1))
            .atMost(Duration.ofSeconds(10))
            .until(
                () -> firstDiscordBotClaims.claimOrRenew("renewed") &&
                    !secondDiscordBotClaims.claimOrRenew("renewed")));
    }

    @Test
    void testReleasedBotGoesToTheOtherServer() {
        runWithTwoServers((firstDiscordBotClaims, secondDiscordBotClaims) -> {
            firstDiscordBotClaims.claimOrRenew("released");
            secondDiscordBotClaims.release("released");

            assertThat(secondDiscordBotClaims.claimOrRenew("released")).isFalse();

            firstDiscordBotClaims.release("released");

            assertThat(secondDiscordBotClaims.claimOrRenew("released")).isTrue();
        });
    }

    private static void runWithTwoServers(TwoServers twoServers) {
        SharedCacheContextRunners.create(redis, CACHE_NAME, TIME_TO_LIVE)
            .run(
                firstContext -> SharedCacheContextRunners.create(redis, CACHE_NAME, TIME_TO_LIVE)
                    .run(
                        secondContext -> twoServers.accept(
                            new DiscordBotClaims(firstContext.getBean(CacheManager.class), CACHE_NAME, "server-1"),
                            new DiscordBotClaims(secondContext.getBean(CacheManager.class), CACHE_NAME, "server-2"))));
    }

    @FunctionalInterface
    private interface TwoServers {

        void accept(DiscordBotClaims firstDiscordBotClaims, DiscordBotClaims secondDiscordBotClaims) throws Exception;
    }
}
