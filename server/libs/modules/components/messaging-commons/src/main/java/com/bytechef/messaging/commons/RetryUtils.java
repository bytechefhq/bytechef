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

package com.bytechef.messaging.commons;

import com.bytechef.component.exception.ProviderException;
import java.time.Duration;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class RetryUtils {

    private static final Duration INITIAL_DELAY = Duration.ofSeconds(1);
    private static final int MAX_ATTEMPTS = 4;
    private static final Duration MAX_DELAY = Duration.ofSeconds(8);
    private static final Duration MAX_REQUESTED_DELAY = Duration.ofSeconds(30);
    private static final Pattern RETRY_AFTER_PATTERN = Pattern.compile("retry_after\"?\\s*[:=]\\s*(\\d{1,6})");
    private static final Pattern SECONDS_PATTERN = Pattern.compile("\\d{1,6}");
    private static final int TOO_MANY_REQUESTS = 429;

    private RetryUtils() {
    }

    public static <T> T executeWithRetry(Supplier<T> supplier) {
        return executeWithRetry(supplier, providerException -> false);
    }

    public static <T> T executeWithRetry(Supplier<T> supplier, Predicate<ProviderException> rateLimitPredicate) {
        return executeWithRetry(supplier, rateLimitPredicate, Thread::sleep);
    }

    static <T> T executeWithRetry(
        Supplier<T> supplier, Predicate<ProviderException> rateLimitPredicate, Sleeper sleeper) {

        Duration delay = INITIAL_DELAY;

        for (int attempt = 1;; attempt++) {
            try {
                return supplier.get();
            } catch (ProviderException providerException) {
                if (attempt == MAX_ATTEMPTS || !isRateLimited(providerException, rateLimitPredicate)) {
                    throw providerException;
                }

                Duration requestedDelay = getRequestedDelay(providerException);

                if (requestedDelay != null && requestedDelay.compareTo(MAX_REQUESTED_DELAY) > 0) {
                    throw providerException;
                }

                sleep(requestedDelay == null ? delay : requestedDelay, providerException, sleeper);

                Duration nextDelay = delay.multipliedBy(2);

                delay = nextDelay.compareTo(MAX_DELAY) > 0 ? MAX_DELAY : nextDelay;
            }
        }
    }

    private static @Nullable Duration getRequestedDelay(ProviderException providerException) {
        String retryAfter = providerException.getRetryAfter();

        if (retryAfter != null) {
            Matcher matcher = SECONDS_PATTERN.matcher(retryAfter.trim());

            if (matcher.matches()) {
                return Duration.ofSeconds(Long.parseLong(matcher.group()));
            }
        }

        String message = providerException.getMessage();

        if (message != null) {
            Matcher matcher = RETRY_AFTER_PATTERN.matcher(message);

            if (matcher.find()) {
                return Duration.ofSeconds(Long.parseLong(matcher.group(1)));
            }
        }

        return null;
    }

    private static boolean isRateLimited(
        ProviderException providerException, Predicate<ProviderException> rateLimitPredicate) {

        Integer statusCode = providerException.getStatusCode();

        return (statusCode != null && statusCode == TOO_MANY_REQUESTS) || rateLimitPredicate.test(providerException);
    }

    private static void sleep(Duration delay, ProviderException providerException, Sleeper sleeper) {
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException interruptedException) {
            Thread thread = Thread.currentThread();

            thread.interrupt();

            throw providerException;
        }
    }

    @FunctionalInterface
    interface Sleeper {

        void sleep(Duration delay) throws InterruptedException;
    }
}
