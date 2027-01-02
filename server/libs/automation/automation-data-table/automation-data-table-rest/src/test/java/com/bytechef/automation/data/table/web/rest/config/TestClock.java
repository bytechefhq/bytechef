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

package com.bytechef.automation.data.table.web.rest.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * @author Ivica Cardic
 */
public class TestClock extends Clock {

    private volatile Duration durationPerReading = Duration.ZERO;
    private volatile Instant instant = Instant.parse("2026-12-26T10:00:00Z");

    public synchronized void advance(Duration duration) {
        instant = instant.plus(duration);
    }

    public void advanceWithEachReading(Duration duration) {
        durationPerReading = duration;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Instant instant() {
        advance(durationPerReading);

        return instant;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
