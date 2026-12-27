/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * @version ee
 *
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
