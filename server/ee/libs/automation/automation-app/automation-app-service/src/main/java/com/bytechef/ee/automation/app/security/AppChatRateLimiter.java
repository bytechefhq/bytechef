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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatRateLimiter {

    private static final long MAX_TRACKED_PEOPLE = 100_000;

    private final ApplicationProperties applicationProperties;
    private final KeyedRateWindow<Sender> keyedRateWindow;

    @Autowired
    @SuppressFBWarnings("EI")
    public AppChatRateLimiter(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    AppChatRateLimiter(ApplicationProperties applicationProperties, Clock clock) {
        this.applicationProperties = applicationProperties;
        this.keyedRateWindow = new KeyedRateWindow<>(clock, MAX_TRACKED_PEOPLE);
    }

    public void countMessage(String tenantId, long userId, long appInstanceId) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        long retryAfterSeconds = keyedRateWindow.count(
            new Sender(tenantId, userId, appInstanceId), chat.getMessagesPerMinute());

        if (retryAfterSeconds > 0) {
            throw new AppCallLimitExceededException("Too many messages, try again later", retryAfterSeconds);
        }
    }

    private record Sender(String tenantId, long userId, long appInstanceId) {
    }
}
