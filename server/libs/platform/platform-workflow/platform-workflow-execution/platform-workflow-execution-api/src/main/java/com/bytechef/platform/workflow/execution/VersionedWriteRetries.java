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

package com.bytechef.platform.workflow.execution;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bounded retries with a short random pause, for versioned writes.
 *
 * @author Ivica Cardic
 */
public final class VersionedWriteRetries {

    public static final int MAX_ATTEMPTS = 5;

    private static final Logger log = LoggerFactory.getLogger(VersionedWriteRetries.class);

    private static final long MAX_RETRY_DELAY_MILLIS = 100;
    private static final long MIN_RETRY_DELAY_MILLIS = 20;

    private VersionedWriteRetries() {
    }

    /**
     * Uses {@link #MAX_ATTEMPTS}.
     */
    public static boolean retry(Supplier<String> context, IntPredicate attempt) {
        return retry(MAX_ATTEMPTS, context, attempt);
    }

    /**
     * {@code attempt} gets the 1-based attempt number and returns true when done, false to retry.
     *
     * @return true when an attempt finished; false when the attempts ran out or the thread was interrupted (the
     *         interrupt is kept)
     */
    public static boolean retry(int maxAttempts, Supplier<String> context, IntPredicate attempt) {
        for (int attemptNumber = 1; attemptNumber <= maxAttempts; attemptNumber++) {
            if (attempt.test(attemptNumber)) {
                return true;
            }

            if (attemptNumber == maxAttempts) {
                break;
            }

            if (log.isDebugEnabled()) {
                log.debug("Retrying {} after attempt {} of {}", context.get(), attemptNumber, maxAttempts);
            }

            if (!sleepBeforeRetry(context)) {
                return false;
            }
        }

        return false;
    }

    @SuppressFBWarnings(value = "PREDICTABLE_RANDOM", justification = "Retry jitter, not security sensitive")
    private static boolean sleepBeforeRetry(Supplier<String> context) {
        try {
            Thread.sleep(
                ThreadLocalRandom.current()
                    .nextLong(MIN_RETRY_DELAY_MILLIS, MAX_RETRY_DELAY_MILLIS + 1));

            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            log.warn("Interrupted while retrying {}", context.get(), exception);

            return false;
        }
    }
}
