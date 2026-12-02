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

package com.bytechef.task.dispatcher.subflow.event.listener;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The retry policy of the versioned writes to an agent job's sub-workflow batch: a bounded number of attempts with a
 * short random pause between them, so concurrent writers that lost a write do not retry in step.
 *
 * @author Ivica Cardic
 */
final class VersionedWriteRetries {

    static final int MAX_ATTEMPTS = 5;

    private static final Logger log = LoggerFactory.getLogger(VersionedWriteRetries.class);

    private static final long MAX_RETRY_DELAY_MILLIS = 100;
    private static final long MIN_RETRY_DELAY_MILLIS = 20;

    private VersionedWriteRetries() {
    }

    /**
     * Pauses before the next attempt.
     *
     * @return false when the thread was interrupted; the interrupt is kept and the caller stops retrying
     */
    @SuppressFBWarnings(value = "PREDICTABLE_RANDOM", justification = "Retry jitter, not security sensitive")
    static boolean sleepBeforeRetry() {
        try {
            Thread.sleep(
                ThreadLocalRandom.current()
                    .nextLong(MIN_RETRY_DELAY_MILLIS, MAX_RETRY_DELAY_MILLIS + 1));

            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            log.warn("Interrupted while retrying a versioned write of an agent job", exception);

            return false;
        }
    }
}
