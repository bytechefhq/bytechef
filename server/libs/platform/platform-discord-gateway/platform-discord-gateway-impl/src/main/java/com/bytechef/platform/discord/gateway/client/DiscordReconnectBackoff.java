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

import java.time.Duration;
import java.util.function.DoubleSupplier;

/**
 * @author Ivica Cardic
 */
public final class DiscordReconnectBackoff {

    private static final double MAX_JITTER = 0.5;

    private int attempts;
    private final Duration firstDelay;
    private final Duration maxDelay;
    private final DoubleSupplier randomSupplier;

    public DiscordReconnectBackoff(Duration firstDelay, Duration maxDelay, DoubleSupplier randomSupplier) {
        this.firstDelay = firstDelay;
        this.maxDelay = maxDelay;
        this.randomSupplier = randomSupplier;
    }

    public Duration next() {
        double delay = Math.min(firstDelay.toMillis() * Math.pow(2, attempts), maxDelay.toMillis());

        attempts++;

        return Duration.ofMillis(Math.round(delay * (1 - MAX_JITTER * randomSupplier.getAsDouble())));
    }

    public void reset() {
        attempts = 0;
    }
}
