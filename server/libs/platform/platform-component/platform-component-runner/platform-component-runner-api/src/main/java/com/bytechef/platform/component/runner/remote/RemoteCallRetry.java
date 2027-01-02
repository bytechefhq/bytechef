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

package com.bytechef.platform.component.runner.remote;

import java.io.IOException;
import java.time.Duration;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Repeats the calls that follow a running job while the service does not answer. The job itself is not affected by
 * that, so a short outage must not end a task that may have run for hours.
 *
 * @author Ivica Cardic
 */
public final class RemoteCallRetry {

    private static final Logger log = LoggerFactory.getLogger(RemoteCallRetry.class);

    private static final Duration MAX_OUTAGE = Duration.ofMinutes(5);
    private static final int REQUEST_TIMEOUT = 408;
    private static final int TOO_MANY_REQUESTS = 429;

    private final Deadline completionDeadline;
    private final Duration maxOutage;
    private final Duration pollInterval;
    private final Predicate<Exception> transientFailure;

    /**
     * @param transientFailure whether the same call may succeed later
     */
    public RemoteCallRetry(
        Duration pollInterval, Deadline completionDeadline, Predicate<Exception> transientFailure) {

        this(pollInterval, completionDeadline, transientFailure, MAX_OUTAGE);
    }

    RemoteCallRetry(
        Duration pollInterval, Deadline completionDeadline, Predicate<Exception> transientFailure,
        Duration maxOutage) {

        this.completionDeadline = completionDeadline;
        this.maxOutage = maxOutage;
        this.pollInterval = pollInterval;
        this.transientFailure = transientFailure;
    }

    /**
     * Whether an HTTP status says that the service is busy or down, rather than that the request is wrong.
     */
    public static boolean isTransient(int statusCode) {
        return statusCode == REQUEST_TIMEOUT || statusCode == TOO_MANY_REQUESTS || statusCode / 100 == 5;
    }

    @Nullable
    public <T> T call(RemoteCall<T> remoteCall) throws IOException, InterruptedException {
        Deadline outageDeadline = null;

        while (true) {
            try {
                return remoteCall.execute();
            } catch (IOException | RuntimeException exception) {
                if (outageDeadline == null) {
                    outageDeadline = Deadline.after(maxOutage)
                        .earliest(completionDeadline);
                }

                if (!transientFailure.test(exception) || outageDeadline.isExpired()) {
                    throw exception;
                }

                log.warn("A running job could not be polled; trying again", exception);
            }

            Thread.sleep(pollInterval.toMillis());
        }
    }

    @FunctionalInterface
    public interface RemoteCall<T> {

        @Nullable
        T execute() throws IOException, InterruptedException;
    }
}
