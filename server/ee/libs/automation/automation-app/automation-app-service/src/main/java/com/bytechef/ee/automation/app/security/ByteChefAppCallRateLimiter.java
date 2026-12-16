/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.exception.ByteChefAppCallLimitExceededException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppCallRateLimiter {

    private static final long MAX_TRACKED_CALLERS = 100_000;
    private static final long WINDOW_MILLIS = 60_000;

    private final ApplicationProperties applicationProperties;
    private final Cache<Caller, Window> callerWindowCache;
    private final Clock clock;

    @Autowired
    @SuppressFBWarnings("EI")
    public ByteChefAppCallRateLimiter(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC(), MAX_TRACKED_CALLERS);
    }

    @SuppressFBWarnings("EI")
    ByteChefAppCallRateLimiter(ApplicationProperties applicationProperties, Clock clock, long maxTrackedCallers) {
        this.applicationProperties = applicationProperties;
        this.callerWindowCache = Caffeine.newBuilder()
            .executor(Runnable::run)
            .expireAfterWrite(Duration.ofMillis(WINDOW_MILLIS))
            .maximumSize(maxTrackedCallers)
            .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
            .build();
        this.clock = clock;
    }

    public void countCall(AppPrincipal appPrincipal) {
        AppUser appUser = appPrincipal.user();

        if (appUser == null) {
            throw new IllegalArgumentException("A call is counted for a user");
        }

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        ConcurrentMap<Caller, Window> callerWindows = callerWindowCache.asMap();

        Window window = callerWindows.compute(
            new Caller(appPrincipal.tenantId(), appUser.id(), appPrincipal.appInstanceId()),
            (caller, currentWindow) -> nextWindow(currentWindow, clock.millis()));

        if (window.callCount() > bytechefHosting.getCallsPerMinute()) {
            long remainingMillis = window.startMillis() + WINDOW_MILLIS - clock.millis();

            throw new ByteChefAppCallLimitExceededException(Math.clamp(Math.ceilDiv(remainingMillis, 1000L), 1L, 60L));
        }
    }

    long getTrackedCallerCount() {
        callerWindowCache.cleanUp();

        return callerWindowCache.estimatedSize();
    }

    private static Window nextWindow(Window currentWindow, long nowMillis) {
        if (currentWindow == null) {
            return new Window(nowMillis, 1);
        }

        long elapsedMillis = nowMillis - currentWindow.startMillis();

        if (elapsedMillis < 0 || elapsedMillis >= WINDOW_MILLIS) {
            return new Window(nowMillis, 1);
        }

        return new Window(currentWindow.startMillis(), currentWindow.callCount() + 1);
    }

    private record Caller(String tenantId, long userId, long appInstanceId) {
    }

    private record Window(long startMillis, long callCount) {
    }
}
