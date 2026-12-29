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

package com.bytechef.platform.discord.gateway.client;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * @author Ivica Cardic
 */
public record DiscordGatewayTimings(
    Duration firstReconnectDelay, Duration maxReconnectDelay, Supplier<Duration> invalidSessionDelaySupplier,
    Duration closeTimeout, Duration readyTimeout, Duration failedRetryDelay, Duration tokenCheckInterval,
    DoubleSupplier randomSupplier) {

    public static DiscordGatewayTimings createDefault() {
        return new DiscordGatewayTimings(
            Duration.ofSeconds(1), Duration.ofMinutes(5), DiscordGatewayTimings::getInvalidSessionDelay,
            Duration.ofSeconds(2), Duration.ofSeconds(30), Duration.ofHours(1), Duration.ofMinutes(1),
            DiscordGatewayTimings::getRandom);
    }

    private static Duration getInvalidSessionDelay() {
        return Duration.ofMillis(1000 + Math.round(4000 * getRandom()));
    }

    @SuppressFBWarnings("PREDICTABLE_RANDOM")
    private static double getRandom() {
        return ThreadLocalRandom.current()
            .nextDouble();
    }
}
