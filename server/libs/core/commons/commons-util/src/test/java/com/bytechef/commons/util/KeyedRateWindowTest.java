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

package com.bytechef.commons.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class KeyedRateWindowTest {

    private static final long LIMIT = 600;
    private static final int MAX_KEYS = 50;

    private final MutableClock clock = new MutableClock();
    private final KeyedRateWindow<String> keyedRateWindow = new KeyedRateWindow<>(clock, MAX_KEYS);

    @Test
    void testCallOverTheLimitIsRefusedWithTheSecondsToWait() {
        exhaust("ana");

        clock.advance(Duration.ofMillis(20_500));

        assertThat(keyedRateWindow.count("ana", LIMIT)).isEqualTo(40);
        assertThat(keyedRateWindow.count("ivo", LIMIT)).isZero();
    }

    @Test
    void testNewWindowStartsAfterAMinuteAlthoughRefusedCallsWentOn() {
        exhaust("ana");

        assertThat(keyedRateWindow.count("ana", LIMIT)).isEqualTo(60);

        clock.advance(Duration.ofMillis(59_999));

        assertThat(keyedRateWindow.count("ana", LIMIT)).isEqualTo(1);

        clock.advance(Duration.ofMillis(1));

        exhaust("ana");

        assertThat(keyedRateWindow.count("ana", LIMIT)).isEqualTo(60);
    }

    @Test
    void testNewWindowStartsWhenTheClockWasSetBack() {
        exhaust("ana");

        clock.advance(Duration.ofHours(-1));

        assertThat(keyedRateWindow.count("ana", LIMIT)).isZero();
    }

    @Test
    void testNumberOfKeysIsBounded() {
        for (int index = 0; index < MAX_KEYS * 20; index++) {
            keyedRateWindow.count("user" + index, LIMIT);
        }

        assertThat(keyedRateWindow.keyCount()).isBetween(1L, (long) MAX_KEYS);
    }

    @Test
    void testIdleKeysAreForgotten() {
        keyedRateWindow.count("ana", LIMIT);

        assertThat(keyedRateWindow.keyCount()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(2));

        assertThat(keyedRateWindow.keyCount()).isZero();
    }

    private void exhaust(String key) {
        for (int index = 0; index < LIMIT; index++) {
            assertThat(keyedRateWindow.count(key, LIMIT)).isZero();
        }
    }

    private static final class MutableClock extends Clock {

        private volatile Instant instant = Instant.parse("2026-12-26T10:00:00Z");

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
