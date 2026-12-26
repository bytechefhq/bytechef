/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.commons.util.KeyedPlaces;
import com.bytechef.commons.util.KeyedPlaces.Limit;
import com.bytechef.commons.util.KeyedRateWindow;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppFileUploadLimiter {

    private static final long MAX_TRACKED_PERSONS = 100_000;
    private static final int PERSON_PLACES = 2;
    private static final long RETRY_AFTER_SECONDS = 2;
    private static final int SERVER_PLACES = 10;
    private static final String TOO_MANY_UPLOADS_MESSAGE =
        "Too many files are being uploaded. Try again in a moment.";
    private static final int UPLOADS_PER_MINUTE = 60;

    private static final Logger log = LoggerFactory.getLogger(AppFileUploadLimiter.class);

    private final KeyedPlaces<Person> keyedPlaces = new KeyedPlaces<>(PERSON_PLACES, SERVER_PLACES, Duration.ZERO);
    private final KeyedRateWindow<Person> keyedRateWindow;

    AppFileUploadLimiter() {
        this(Clock.systemUTC());
    }

    AppFileUploadLimiter(Clock clock) {
        this.keyedRateWindow = new KeyedRateWindow<>(clock, MAX_TRACKED_PERSONS);
    }

    void count(AppPrincipal appPrincipal) {
        long retryAfterSeconds = keyedRateWindow.count(toPerson(appPrincipal), UPLOADS_PER_MINUTE);

        if (retryAfterSeconds > 0) {
            throw new AppCallLimitExceededException(TOO_MANY_UPLOADS_MESSAGE, retryAfterSeconds);
        }
    }

    <T> T runWithPlace(AppPrincipal appPrincipal, Supplier<T> supplier) {
        return keyedPlaces.run(
            toPerson(appPrincipal), supplier, limit -> refuse(appPrincipal.appInstanceId(), limit));
    }

    private static AppCallLimitExceededException refuse(long appInstanceId, Limit limit) {
        log.info(
            "An upload to app instance {} found no free place, the limit of the {} is full", appInstanceId,
            limit == Limit.KEY ? "person" : "server");

        return new AppCallLimitExceededException(TOO_MANY_UPLOADS_MESSAGE, RETRY_AFTER_SECONDS);
    }

    private static Person toPerson(AppPrincipal appPrincipal) {
        return new Person(
            appPrincipal.tenantId(), appPrincipal.appInstanceId(), Objects.requireNonNull(appPrincipal.userId()));
    }

    private record Person(String tenantId, long appInstanceId, long userId) {
    }
}
