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
 * The retry policy of the versioned writes to a job's suspend state and sub-workflow batch: a bounded number of
 * attempts with a short random pause between them, so concurrent writers that lost a write do not retry in step.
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
     * Runs {@code attempt} up to {@link #MAX_ATTEMPTS} times with a pause between attempts.
     *
     * @see #retry(int, Supplier, IntPredicate)
     */
    public static boolean retry(Supplier<String> context, IntPredicate attempt) {
        return retry(MAX_ATTEMPTS, context, attempt);
    }

    /**
     * Runs {@code attempt}, which gets the 1-based attempt number and returns true when it is done (whatever its
     * outcome) and false when it should be tried again, up to {@code maxAttempts} times with a pause between attempts.
     * The caller keeps the outcome of the attempt that finished, for example in a local holder.
     *
     * @param context describes the write for the logs, such as "recording request r1 of agent job 7"
     * @return true when an attempt finished; false when the attempts were used up or the thread was interrupted while
     *         it paused (the interrupt is kept)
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
