/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.platform.configuration.domain.Environment;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class AppFileUploadLimiterTest {

    private static final long START_MILLIS = 1_800_000_000_000L;

    private final Clock clock = mock(Clock.class);
    private final AppFileUploadLimiter appFileUploadLimiter = new AppFileUploadLimiter(clock);
    private final CountDownLatch finishLatch = new CountDownLatch(1);
    private final List<Thread> threads = new ArrayList<>();

    @BeforeEach
    void beforeEach() {
        when(clock.millis()).thenReturn(START_MILLIS);
    }

    @AfterEach
    void afterEach() throws InterruptedException {
        finish();
    }

    @Test
    void testThirdUploadOfAPersonIsRefusedWithoutWaiting() throws InterruptedException {
        AppPrincipal appPrincipal = newPrincipal("public", 1, 41);

        occupyPlaces(appPrincipal, 2);

        assertPlaceRefused(appPrincipal);
        assertPlaceFree(newPrincipal("public", 1, 42));
        assertPlaceFree(newPrincipal("public", 2, 41));
        assertPlaceFree(newPrincipal("other", 1, 41));

        finish();

        assertPlaceFree(appPrincipal);
    }

    @Test
    void testEleventhUploadOfTheNodeIsRefusedWithoutWaiting() throws InterruptedException {
        for (long userId = 1; userId <= 5; userId++) {
            occupyPlaces(newPrincipal("public", 1, userId), 2);
        }

        assertPlaceRefused(newPrincipal("public", 1, 41));
        assertPlaceRefused(newPrincipal("other", 2, 41));

        finish();

        assertPlaceFree(newPrincipal("public", 1, 41));
    }

    @Test
    void testAnErrorFreesThePlace() {
        AppPrincipal appPrincipal = newPrincipal("public", 1, 41);

        for (int index = 0; index < 11; index++) {
            assertThatThrownBy(() -> appFileUploadLimiter.runWithPlace(appPrincipal, () -> {
                throw new IllegalStateException("failed");
            })).isInstanceOf(IllegalStateException.class);
        }

        assertPlaceFree(appPrincipal);
    }

    @Test
    void testSixtyFirstUploadInAMinuteIsRefused() {
        AppPrincipal appPrincipal = newPrincipal("public", 1, 41);

        for (int index = 0; index < 60; index++) {
            appFileUploadLimiter.count(appPrincipal);
        }

        when(clock.millis()).thenReturn(START_MILLIS + 45_000);

        assertRefused(() -> appFileUploadLimiter.count(appPrincipal), 15);

        for (AppPrincipal otherPrincipal : List.of(
            newPrincipal("public", 1, 42), newPrincipal("public", 2, 41), newPrincipal("other", 1, 41))) {

            assertThatCode(() -> appFileUploadLimiter.count(otherPrincipal)).doesNotThrowAnyException();
        }

        when(clock.millis()).thenReturn(START_MILLIS + 60_000);

        assertThatCode(() -> appFileUploadLimiter.count(appPrincipal)).doesNotThrowAnyException();
    }

    private void assertPlaceFree(AppPrincipal appPrincipal) {
        assertThat(appFileUploadLimiter.<String>runWithPlace(appPrincipal, () -> "ran")).isEqualTo("ran");
    }

    private void assertPlaceRefused(AppPrincipal appPrincipal) {
        AtomicBoolean ran = new AtomicBoolean();

        assertRefused(
            () -> appFileUploadLimiter.runWithPlace(appPrincipal, () -> {
                ran.set(true);

                return "ran";
            }), 2);

        assertThat(ran).isFalse();
    }

    private static void assertRefused(ThrowingCallable throwingCallable, long retryAfterSeconds) {
        assertThatExceptionOfType(AppCallLimitExceededException.class)
            .isThrownBy(throwingCallable)
            .withMessage("Too many files are being uploaded. Try again in a moment.")
            .satisfies(exception -> {
                assertThat(exception.getErrorKey()).isEqualTo(AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey());
                assertThat(exception.getRetryAfterSeconds()).isEqualTo(retryAfterSeconds);
            });
    }

    private void finish() throws InterruptedException {
        finishLatch.countDown();

        for (Thread thread : threads) {
            thread.join();
        }
    }

    private static AppPrincipal newPrincipal(String tenantId, long appInstanceId, long userId) {
        return new AppPrincipal(
            tenantId, 9L, appInstanceId, 1L, Environment.PRODUCTION, new AppUser(userId, "user" + userId));
    }

    private void occupyPlaces(AppPrincipal appPrincipal, int count) throws InterruptedException {
        CountDownLatch runningLatch = new CountDownLatch(count);

        for (int index = 0; index < count; index++) {
            Thread thread = new Thread(() -> appFileUploadLimiter.runWithPlace(appPrincipal, () -> {
                runningLatch.countDown();

                try {
                    finishLatch.await();
                } catch (InterruptedException interruptedException) {
                    throw new IllegalStateException(interruptedException);
                }

                return "ran";
            }));

            threads.add(thread);

            thread.start();
        }

        runningLatch.await();
    }
}
