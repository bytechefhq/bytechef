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

package com.bytechef.platform.discord.gateway.message;

import com.bytechef.platform.discord.gateway.exception.DiscordRestException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class DiscordMessageRetry {

    private static final List<Duration> DELAYS = List.of(
        Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4), Duration.ofSeconds(8),
        Duration.ofSeconds(15), Duration.ofSeconds(30));
    private static final Duration LIMIT = Duration.ofMinutes(10);
    private static final Logger log = LoggerFactory.getLogger(DiscordMessageRetry.class);

    private final LongSupplier nanoTimeSupplier;
    private final Sleeper sleeper;

    public DiscordMessageRetry() {
        this(System::nanoTime, Thread::sleep);
    }

    @SuppressFBWarnings("EI")
    DiscordMessageRetry(LongSupplier nanoTimeSupplier, Sleeper sleeper) {
        this.nanoTimeSupplier = nanoTimeSupplier;
        this.sleeper = sleeper;
    }

    long getNanoTime() {
        return nanoTimeSupplier.getAsLong();
    }

    void run(Runnable attempt, long startNanoTime) {
        for (int failures = 0;; failures++) {
            try {
                attempt.run();

                return;
            } catch (RuntimeException exception) {
                Duration delay = getDelay(failures, exception);

                long elapsedNanos = nanoTimeSupplier.getAsLong() - startNanoTime;

                if (elapsedNanos + delay.toNanos() > LIMIT.toNanos()) {
                    throw exception;
                }

                if (failures == 0) {
                    log.warn(
                        "Unable to start a workflow for a Discord message, so it is tried again: {}",
                        DiscordRestException.describe(exception));
                }

                sleep(delay, exception);
            }
        }
    }

    private static Duration getDelay(int failures, RuntimeException exception) {
        Duration delay = DELAYS.get(Math.min(failures, DELAYS.size() - 1));

        if (exception instanceof DiscordRestException discordRestException) {
            Duration retryAfter = discordRestException.getRetryAfter();

            if (retryAfter != null && retryAfter.compareTo(delay) > 0) {
                return retryAfter;
            }
        }

        return delay;
    }

    private void sleep(Duration delay, RuntimeException attemptException) {
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException exception) {
            Thread thread = Thread.currentThread();

            thread.interrupt();

            throw attemptException;
        }
    }

    @FunctionalInterface
    interface Sleeper {

        void sleep(Duration duration) throws InterruptedException;
    }
}
