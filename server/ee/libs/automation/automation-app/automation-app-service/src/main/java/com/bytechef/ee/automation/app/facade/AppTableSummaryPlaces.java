/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.commons.util.KeyedPlaces;
import com.bytechef.commons.util.KeyedPlaces.Limit;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.time.Duration;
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
class AppTableSummaryPlaces {

    private static final String APP_BUSY_MESSAGE =
        "Too many totals of this app are being computed, try again later";
    private static final int APP_PLACES = 4;
    private static final Duration MAX_WAIT = Duration.ofSeconds(5);
    private static final long RETRY_AFTER_SECONDS = 2;
    private static final String SERVER_BUSY_MESSAGE = "The server is busy, try again later";
    private static final int SERVER_PLACES = 10;

    private static final Logger log = LoggerFactory.getLogger(AppTableSummaryPlaces.class);

    private final KeyedPlaces<AppKey> keyedPlaces;

    AppTableSummaryPlaces() {
        this(MAX_WAIT);
    }

    AppTableSummaryPlaces(Duration maxWait) {
        this.keyedPlaces = new KeyedPlaces<>(APP_PLACES, SERVER_PLACES, maxWait);
    }

    <T> T runWithPlace(String tenantId, long appInstanceId, Supplier<T> supplier) {
        return keyedPlaces.run(
            new AppKey(tenantId, appInstanceId), supplier, limit -> refuse(appInstanceId, limit));
    }

    private static AppCallLimitExceededException refuse(long appInstanceId, Limit limit) {
        boolean appLimit = limit == Limit.KEY;

        log.info(
            "A summary of app instance {} found no free place, the limit of the {} is full", appInstanceId,
            appLimit ? "app" : "server");

        return new AppCallLimitExceededException(
            appLimit ? APP_BUSY_MESSAGE : SERVER_BUSY_MESSAGE, RETRY_AFTER_SECONDS);
    }

    private record AppKey(String tenantId, long appInstanceId) {
    }
}
