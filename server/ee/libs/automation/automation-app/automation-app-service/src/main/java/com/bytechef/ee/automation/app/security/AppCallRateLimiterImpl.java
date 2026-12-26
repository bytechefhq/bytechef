/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import com.bytechef.commons.util.KeyedRateWindow;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppCallRateLimiterImpl implements AppCallRateLimiter {

    private static final long MAX_TRACKED_CALLERS = 100_000;

    private final ApplicationProperties applicationProperties;
    private final KeyedRateWindow<Caller> keyedRateWindow;

    @Autowired
    @SuppressFBWarnings("EI")
    public AppCallRateLimiterImpl(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC(), MAX_TRACKED_CALLERS);
    }

    @SuppressFBWarnings("EI")
    AppCallRateLimiterImpl(ApplicationProperties applicationProperties, Clock clock, long maxTrackedCallers) {
        this.applicationProperties = applicationProperties;
        this.keyedRateWindow = new KeyedRateWindow<>(clock, maxTrackedCallers);
    }

    @Override
    public void countCall(AppPrincipal appPrincipal) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        long retryAfterSeconds = keyedRateWindow.count(
            new Caller(appPrincipal.tenantId(), appPrincipal.userId(), appPrincipal.appInstanceId()),
            bytechefHosting.getCallsPerMinute());

        if (retryAfterSeconds > 0) {
            throw new AppCallLimitExceededException(retryAfterSeconds);
        }
    }

    long getTrackedCallerCount() {
        return keyedRateWindow.keyCount();
    }

    private record Caller(String tenantId, @Nullable Long userId, long appInstanceId) {
    }
}
