/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.ByteChefAppCallLimitExceededException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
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

    private final Cache<AppKey, Semaphore> appSemaphoreCache = Caffeine.newBuilder()
        .weakValues()
        .build();
    private final Duration maxWait;
    private final Semaphore serverSemaphore = new Semaphore(SERVER_PLACES, true);

    AppTableSummaryPlaces() {
        this(MAX_WAIT);
    }

    AppTableSummaryPlaces(Duration maxWait) {
        this.maxWait = maxWait;
    }

    <T> T runWithPlace(String tenantId, long appInstanceId, Supplier<T> supplier) {
        Semaphore appSemaphore = appSemaphoreCache.get(
            new AppKey(tenantId, appInstanceId), appKey -> new Semaphore(APP_PLACES, true));

        long deadline = System.nanoTime() + maxWait.toNanos();

        acquire(appSemaphore, deadline, appInstanceId, "app", APP_BUSY_MESSAGE);

        try {
            acquire(serverSemaphore, deadline, appInstanceId, "server", SERVER_BUSY_MESSAGE);

            try {
                return supplier.get();
            } finally {
                serverSemaphore.release();
            }
        } finally {
            appSemaphore.release();
        }
    }

    private static void acquire(
        Semaphore semaphore, long deadline, long appInstanceId, String limitName, String refusalMessage) {

        boolean acquired = false;

        try {
            acquired = semaphore.tryAcquire(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        }

        if (!acquired) {
            log.info(
                "A summary of app instance {} found no free place, the limit of the {} is full", appInstanceId,
                limitName);

            throw new ByteChefAppCallLimitExceededException(refusalMessage, RETRY_AFTER_SECONDS);
        }
    }

    private record AppKey(String tenantId, long appInstanceId) {
    }
}
