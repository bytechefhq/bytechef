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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class RemoteCallRetryTest {

    private int calls;

    @Test
    void testAnOutageIsWaitedOut() throws Exception {
        RemoteCallRetry remoteCallRetry = remoteCallRetry(Duration.ofMinutes(1), Duration.ofMinutes(1));

        assertThat(remoteCallRetry.call(() -> failUntil(4))).isEqualTo("answer");
        assertThat(calls).isEqualTo(4);
    }

    @Test
    void testALastingOutageEndsTheWait() {
        RemoteCallRetry remoteCallRetry = remoteCallRetry(Duration.ofMinutes(1), Duration.ofMillis(20));

        assertThatThrownBy(() -> remoteCallRetry.call(() -> failUntil(Integer.MAX_VALUE)))
            .isInstanceOf(IOException.class);
        assertThat(calls).isGreaterThan(1);
    }

    @Test
    void testAnOutageDoesNotOutliveTheTask() {
        RemoteCallRetry remoteCallRetry = remoteCallRetry(Duration.ofMillis(20), Duration.ofMinutes(5));

        assertThatThrownBy(() -> remoteCallRetry.call(() -> failUntil(Integer.MAX_VALUE)))
            .isInstanceOf(IOException.class);
    }

    @Test
    void testARefusalIsNotRepeated() {
        RemoteCallRetry remoteCallRetry = remoteCallRetry(Duration.ofMinutes(1), Duration.ofMinutes(1));

        assertThatThrownBy(() -> remoteCallRetry.call(() -> {
            calls++;

            throw new IllegalStateException("refused");
        })).hasMessage("refused");
        assertThat(calls).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
        "400,false", "403,false", "404,false", "408,true", "429,true", "500,true", "503,true"
    })
    void testIsTransient(int statusCode, boolean expected) {
        assertThat(RemoteCallRetry.isTransient(statusCode)).isEqualTo(expected);
    }

    private String failUntil(int successfulCall) throws IOException {
        if (++calls < successfulCall) {
            throw new IOException("no answer");
        }

        return "answer";
    }

    private static RemoteCallRetry remoteCallRetry(Duration completionBudget, Duration maxOutage) {
        return new RemoteCallRetry(
            Duration.ofMillis(1), Deadline.after(completionBudget), IOException.class::isInstance, maxOutage);
    }
}
