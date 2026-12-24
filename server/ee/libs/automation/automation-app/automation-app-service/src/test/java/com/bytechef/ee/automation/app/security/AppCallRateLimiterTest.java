/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.exception.ByteChefAppCallLimitExceededException;
import com.bytechef.platform.configuration.domain.Environment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppCallRateLimiterTest {

    private static final int CALLS_PER_MINUTE = 3;
    private static final int MAX_TRACKED_CALLERS = 50;

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-16T10:00:00Z"));

    private AppCallRateLimiterImpl appCallRateLimiter;

    @BeforeEach
    void beforeEach() {
        setCallsPerMinute(CALLS_PER_MINUTE);

        appCallRateLimiter = new AppCallRateLimiterImpl(applicationProperties, clock, MAX_TRACKED_CALLERS);
    }

    @Test
    void testRefusesTheCallOverTheLimit() {
        AppPrincipal appPrincipal = principal("public", 11L, 5L);

        for (int i = 0; i < CALLS_PER_MINUTE; i++) {
            assertAccepted(appPrincipal);
        }

        clock.advance(Duration.ofMillis(20_500));

        ByteChefAppCallLimitExceededException exception = assertRefused(appPrincipal);

        assertThat(exception.getErrorKey()).isEqualTo(AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey());
        assertThat(exception.getRetryAfterSeconds()).isEqualTo(40);
    }

    @Test
    void testAcceptsCallsAgainAfterTheAnnouncedTimeAlthoughRefusedCallsWentOn() {
        AppPrincipal appPrincipal = principal("public", 11L, 5L);

        exhaust(appPrincipal);

        clock.advance(Duration.ofMillis(59_999));

        ByteChefAppCallLimitExceededException exception = assertRefused(appPrincipal);

        assertThat(exception.getRetryAfterSeconds()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(exception.getRetryAfterSeconds()));

        for (int i = 0; i < CALLS_PER_MINUTE; i++) {
            assertAccepted(appPrincipal);
        }

        assertRefused(appPrincipal);
    }

    @Test
    void testCountsEachUserInstanceAndTenantOnItsOwn() {
        exhaust(principal("public", 11L, 5L));

        assertRefused(principal("public", 11L, 5L));
        assertAccepted(principal("public", 11L, 6L));
        assertAccepted(principal("public", 12L, 5L));
        assertAccepted(principal("000001", 11L, 5L));
    }

    @Test
    void testCountsCallsWithoutAUserTogetherAndApartFromUsers() {
        assertAccepted(principalWithoutUser("public", 5L));
        assertAccepted(principalWithoutUser("public", 5L));
        assertAccepted(principalWithoutUser("public", 5L));

        clock.advance(Duration.ofMillis(20_500));

        ByteChefAppCallLimitExceededException exception = assertRefused(principalWithoutUser("public", 5L));

        assertThat(exception.getErrorKey()).isEqualTo(AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey());
        assertThat(exception.getRetryAfterSeconds()).isEqualTo(40);

        for (long userId : new long[] {
            -1L, 0L, 5L, 11L
        }) {
            assertAccepted(principal("public", 5L, userId));
        }

        assertAccepted(principalWithoutUser("public", 6L));
        assertAccepted(principalWithoutUser("000001", 5L));
    }

    @Test
    void testAUserNeverSharesTheLimitOfCallsWithoutAUser() {
        exhaust(principal("public", 5L, 0L));

        assertRefused(principal("public", 5L, 0L));
        assertAccepted(principalWithoutUser("public", 5L));
    }

    @Test
    void testStartsANewWindowWhenTheClockWasSetBack() {
        AppPrincipal appPrincipal = principal("public", 11L, 5L);

        exhaust(appPrincipal);

        clock.advance(Duration.ofHours(-1));

        assertAccepted(appPrincipal);
    }

    @Test
    void testKeepsABoundedNumberOfCallers() {
        for (long userId = 1; userId <= MAX_TRACKED_CALLERS * 20L; userId++) {
            appCallRateLimiter.countCall(principal("public", 11L, userId));
        }

        assertThat(appCallRateLimiter.getTrackedCallerCount()).isBetween(1L, (long) MAX_TRACKED_CALLERS);
    }

    @Test
    void testForgetsIdleCallers() {
        assertAccepted(principal("public", 11L, 5L));

        assertThat(appCallRateLimiter.getTrackedCallerCount()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(2));

        assertThat(appCallRateLimiter.getTrackedCallerCount()).isZero();
    }

    @Test
    void testAcceptsExactlyTheLimitUnderParallelCalls() throws Exception {
        int limit = 100;
        int threadCount = 8;

        setCallsPerMinute(limit);

        AppPrincipal appPrincipal = principal("public", 11L, 5L);
        AtomicInteger acceptedCallCount = new AtomicInteger();
        CountDownLatch startCountDownLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newFixedThreadPool(threadCount)) {
            List<Future<?>> futures = new ArrayList<>();

            for (int i = 0; i < threadCount; i++) {
                futures.add(executorService.submit(() -> {
                    startCountDownLatch.await();

                    for (int j = 0; j < limit; j++) {
                        try {
                            appCallRateLimiter.countCall(appPrincipal);

                            acceptedCallCount.incrementAndGet();
                        } catch (ByteChefAppCallLimitExceededException exception) {
                            assertThat(exception.getRetryAfterSeconds()).isPositive();
                        }
                    }

                    return null;
                }));
            }

            startCountDownLatch.countDown();

            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(acceptedCallCount).hasValue(limit);
    }

    private void assertAccepted(AppPrincipal appPrincipal) {
        assertThatCode(() -> appCallRateLimiter.countCall(appPrincipal)).doesNotThrowAnyException();
    }

    private ByteChefAppCallLimitExceededException assertRefused(AppPrincipal appPrincipal) {
        assertThatExceptionOfType(ByteChefAppCallLimitExceededException.class)
            .isThrownBy(() -> appCallRateLimiter.countCall(appPrincipal));

        return catchThrowableOfType(
            ByteChefAppCallLimitExceededException.class, () -> appCallRateLimiter.countCall(appPrincipal));
    }

    private void exhaust(AppPrincipal appPrincipal) {
        for (int i = 0; i < CALLS_PER_MINUTE; i++) {
            appCallRateLimiter.countCall(appPrincipal);
        }
    }

    private static AppPrincipal principal(String tenantId, long appInstanceId, long userId) {
        return new AppPrincipal(
            tenantId, 1L, appInstanceId, 7L, Environment.PRODUCTION, new AppUser(userId, "user" + userId));
    }

    private static AppPrincipal principalWithoutUser(String tenantId, long appInstanceId) {
        return new AppPrincipal(tenantId, 1L, appInstanceId, 7L, Environment.PRODUCTION);
    }

    private void setCallsPerMinute(int callsPerMinute) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setCallsPerMinute(callsPerMinute);
    }

    private static final class MutableClock extends Clock {

        private volatile Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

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
