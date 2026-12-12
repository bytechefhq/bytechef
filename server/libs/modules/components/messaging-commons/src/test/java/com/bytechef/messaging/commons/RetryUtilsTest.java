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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bytechef.component.exception.ProviderException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class RetryUtilsTest {

    private final List<Duration> delays = new ArrayList<>();

    @Test
    void testRateLimitIsRetriedWithAGrowingDelay() {
        assertEquals("sent", execute(3, new ProviderException(429, "429: slow down")));
        assertEquals(List.of(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4)), delays);
    }

    @Test
    void testRetriesStopAfterFourAttempts() {
        ProviderException providerException = new ProviderException(429, "429: slow down");

        assertSame(
            providerException, assertThrows(ProviderException.class, () -> execute(4, providerException)));
        assertEquals(3, delays.size());
    }

    @Test
    void testProviderDelayIsUsed() {
        execute(1, ProviderException.getProviderException(429, "", Map.of("Retry-After", List.of("5"))));
        execute(
            1, new ProviderException(429, "429: {\"error_code\":429,\"parameters\":{\"retry_after\":7}}"));

        assertEquals(List.of(Duration.ofSeconds(5), Duration.ofSeconds(7)), delays);
    }

    @Test
    void testALongProviderDelayFailsInsteadOfBlocking() {
        ProviderException providerException = ProviderException.getProviderException(
            429, "", Map.of("Retry-After", List.of("120")));

        assertThrows(ProviderException.class, () -> execute(1, providerException));
        assertEquals(List.of(), delays);
    }

    @Test
    void testOnlyRateLimitsAreRetried() {
        assertThrows(ProviderException.class, () -> execute(1, new ProviderException(500, "500: failed")));
        assertThrows(ProviderException.class, () -> execute(1, new ProviderException(400, "400: code 100")));
        assertEquals(List.of(), delays);
        assertEquals("sent", execute(1, new ProviderException(400, "400: code 130429")));
    }

    private String execute(int failures, ProviderException providerException) {
        int[] attempts = {
            0
        };

        return RetryUtils.executeWithRetry(
            () -> {
                attempts[0]++;

                if (attempts[0] <= failures) {
                    throw providerException;
                }

                return "sent";
            },
            exception -> {
                String message = exception.getMessage();

                return message.contains("130429");
            },
            delays::add);
    }
}
