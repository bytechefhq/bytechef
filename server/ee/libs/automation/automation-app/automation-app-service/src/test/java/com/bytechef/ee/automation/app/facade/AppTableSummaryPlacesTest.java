/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class AppTableSummaryPlacesTest {

    private static final Duration LONG_WAIT = Duration.ofSeconds(50);
    private static final Duration SHORT_WAIT = Duration.ofMillis(200);
    private static final String TENANT_ID = "public";

    private final CountDownLatch finishLatch = new CountDownLatch(1);
    private final List<Thread> threads = new ArrayList<>();

    @AfterEach
    void afterEach() throws InterruptedException {
        finishLatch.countDown();

        for (Thread thread : threads) {
            thread.interrupt();
            thread.join();
        }
    }

    @Test
    void testFifthCallOfAnAppWaitsWhileAnotherAppRuns() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(LONG_WAIT);

        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 1, 4);

        WaitingCall fifthCall = startWaitingCall(appTableSummaryPlaces, 1);

        assertThat(appTableSummaryPlaces.<String>runWithPlace(TENANT_ID, 2, () -> "other app")).isEqualTo("other app");
        assertThat(fifthCall.ran).isFalse();

        finishLatch.countDown();
        fifthCall.thread.join();

        assertThat(fifthCall.ran).isTrue();
    }

    @Test
    void testEleventhCallOnTheServerWaits() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(LONG_WAIT);

        occupyServer(appTableSummaryPlaces);

        WaitingCall eleventhCall = startWaitingCall(appTableSummaryPlaces, 1);

        assertThat(eleventhCall.ran).isFalse();

        finishLatch.countDown();
        eleventhCall.thread.join();

        assertThat(eleventhCall.ran).isTrue();
    }

    @Test
    void testCallIsRefusedAfterTheWait() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(SHORT_WAIT);

        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 1, 4);

        long start = System.nanoTime();

        assertRefused(appTableSummaryPlaces, 1);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(SHORT_WAIT);
    }

    @Test
    void testErrorFreesBothPlaces() {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(SHORT_WAIT);

        for (int index = 0; index < 15; index++) {
            long appInstanceId = index % 3;

            assertThatThrownBy(
                () -> appTableSummaryPlaces.runWithPlace(
                    TENANT_ID, appInstanceId,
                    () -> {
                        throw new IllegalStateException("failed");
                    }))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage("failed");
        }
    }

    @Test
    void testInterruptWhileWaitingForThePlaceOfTheApp() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(LONG_WAIT);

        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 1, 4);

        assertInterruptRefuses(appTableSummaryPlaces);
    }

    @Test
    void testEndedWaitForTheServerFreesThePlaceOfTheApp() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(SHORT_WAIT);

        occupyServer(appTableSummaryPlaces);

        for (int index = 0; index < 4; index++) {
            assertRefused(appTableSummaryPlaces, 1);
        }

        assertAppHasFourPlacesAfterFinish(appTableSummaryPlaces);
    }

    @Test
    void testBothWaitsShareOneDeadline() throws InterruptedException {
        Duration maxWait = Duration.ofSeconds(4);

        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(maxWait);

        CountDownLatch releaseLatch = new CountDownLatch(1);

        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 1, 3);
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 1, 1, releaseLatch);
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 2, 4);
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 3, 2);

        WaitingCall nextOnServerCall = startWaitingCall(appTableSummaryPlaces, 4, () -> await(finishLatch));
        WaitingCall waitingCall = startWaitingCall(appTableSummaryPlaces, 1);

        Thread.sleep(maxWait.dividedBy(2));

        long release = System.nanoTime();

        releaseLatch.countDown();
        waitingCall.thread.join();

        assertThat(Duration.ofNanos(System.nanoTime() - release)).isLessThan(maxWait);
        assertThat(nextOnServerCall.ran).isTrue();
        assertThat(waitingCall.ran).isFalse();
        assertThat(waitingCall.throwableReference.get()).isInstanceOf(AppCallLimitExceededException.class);
    }

    @Test
    void testInterruptWhileWaitingForTheServerFreesThePlaceOfTheApp() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(LONG_WAIT);

        occupyServer(appTableSummaryPlaces);

        for (int index = 0; index < 4; index++) {
            assertInterruptRefuses(appTableSummaryPlaces);
        }

        assertAppHasFourPlacesAfterFinish(appTableSummaryPlaces);
    }

    @Test
    void testTenantsDoNotSharePlaces() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(SHORT_WAIT);

        occupyPlaces(appTableSummaryPlaces, "tenant1", 1, 4);

        assertThat(appTableSummaryPlaces.<String>runWithPlace("tenant2", 1, () -> "ran")).isEqualTo("ran");
    }

    @Test
    void testTenantsShareThePlacesOfTheServer() throws InterruptedException {
        AppTableSummaryPlaces appTableSummaryPlaces = new AppTableSummaryPlaces(LONG_WAIT);

        occupyPlaces(appTableSummaryPlaces, "tenant1", 1, 4);
        occupyPlaces(appTableSummaryPlaces, "tenant2", 1, 4);
        occupyPlaces(appTableSummaryPlaces, "tenant3", 1, 2);

        WaitingCall eleventhCall = startWaitingCall(appTableSummaryPlaces, 1);

        assertThat(eleventhCall.ran).isFalse();

        finishLatch.countDown();
        eleventhCall.thread.join();

        assertThat(eleventhCall.ran).isTrue();
    }

    private void assertAppHasFourPlacesAfterFinish(AppTableSummaryPlaces appTableSummaryPlaces)
        throws InterruptedException {

        finishLatch.countDown();

        for (Thread thread : threads) {
            thread.join();
        }

        CountDownLatch runningLatch = new CountDownLatch(4);
        AtomicReference<Throwable> throwableReference = new AtomicReference<>();
        List<Thread> callThreads = new ArrayList<>();

        for (int index = 0; index < 4; index++) {
            callThreads.add(
                startThread(
                    () -> appTableSummaryPlaces.runWithPlace(
                        TENANT_ID, 1,
                        () -> {
                            runningLatch.countDown();
                            await(runningLatch);

                            return "ran";
                        }),
                    throwableReference));
        }

        for (Thread callThread : callThreads) {
            callThread.join();
        }

        assertThat(throwableReference).hasValue(null);
        assertThat(runningLatch.getCount()).isZero();
    }

    private void assertInterruptRefuses(AppTableSummaryPlaces appTableSummaryPlaces) throws InterruptedException {
        WaitingCall waitingCall = startWaitingCall(appTableSummaryPlaces, 1);

        waitingCall.thread.interrupt();
        waitingCall.thread.join();

        assertThat(waitingCall.ran).isFalse();
        assertThat(waitingCall.interrupted).isTrue();
        assertThat(waitingCall.throwableReference.get())
            .isInstanceOfSatisfying(
                AppCallLimitExceededException.class,
                exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(2));
    }

    private static void assertRefused(AppTableSummaryPlaces appTableSummaryPlaces, long appInstanceId) {
        AtomicBoolean ran = new AtomicBoolean();

        assertThatExceptionOfType(AppCallLimitExceededException.class)
            .isThrownBy(
                () -> appTableSummaryPlaces.runWithPlace(
                    TENANT_ID, appInstanceId,
                    () -> {
                        ran.set(true);

                        return "ran";
                    }))
            .satisfies(exception -> {
                assertThat(exception.getRetryAfterSeconds()).isEqualTo(2);
                assertThat(exception.getErrorKey()).isEqualTo(AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey());
            });

        assertThat(ran).isFalse();
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            countDownLatch.await();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private void occupyPlaces(
        AppTableSummaryPlaces appTableSummaryPlaces, String tenantId, long appInstanceId, int count)
        throws InterruptedException {

        occupyPlaces(appTableSummaryPlaces, tenantId, appInstanceId, count, finishLatch);
    }

    private void occupyPlaces(
        AppTableSummaryPlaces appTableSummaryPlaces, String tenantId, long appInstanceId, int count,
        CountDownLatch releaseLatch) throws InterruptedException {

        CountDownLatch runningLatch = new CountDownLatch(count);

        for (int index = 0; index < count; index++) {
            startThread(
                () -> appTableSummaryPlaces.runWithPlace(
                    tenantId, appInstanceId,
                    () -> {
                        runningLatch.countDown();
                        await(releaseLatch);

                        return "ran";
                    }),
                new AtomicReference<>());
        }

        runningLatch.await();
    }

    private void occupyServer(AppTableSummaryPlaces appTableSummaryPlaces) throws InterruptedException {
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 2, 4);
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 3, 4);
        occupyPlaces(appTableSummaryPlaces, TENANT_ID, 4, 2);
    }

    private Thread startThread(Runnable runnable, AtomicReference<Throwable> throwableReference) {
        Thread thread = new Thread(() -> {
            try {
                runnable.run();
            } catch (RuntimeException runtimeException) {
                throwableReference.set(runtimeException);
            }
        });

        threads.add(thread);

        thread.start();

        return thread;
    }

    private WaitingCall startWaitingCall(AppTableSummaryPlaces appTableSummaryPlaces, long appInstanceId) {
        return startWaitingCall(appTableSummaryPlaces, appInstanceId, () -> {});
    }

    private WaitingCall startWaitingCall(
        AppTableSummaryPlaces appTableSummaryPlaces, long appInstanceId, Runnable runnable) {

        WaitingCall waitingCall = new WaitingCall();

        waitingCall.thread = startThread(
            () -> {
                try {
                    appTableSummaryPlaces.runWithPlace(
                        TENANT_ID, appInstanceId,
                        () -> {
                            waitingCall.ran.set(true);

                            runnable.run();

                            return "ran";
                        });
                } finally {
                    Thread currentThread = Thread.currentThread();

                    waitingCall.interrupted.set(currentThread.isInterrupted());
                }
            },
            waitingCall.throwableReference);

        while (waitingCall.thread.getState() != Thread.State.TIMED_WAITING) {
            assertThat(waitingCall.thread.getState()).isNotEqualTo(Thread.State.TERMINATED);

            Thread.onSpinWait();
        }

        return waitingCall;
    }

    private static final class WaitingCall {

        private final AtomicBoolean interrupted = new AtomicBoolean();
        private final AtomicBoolean ran = new AtomicBoolean();
        private Thread thread;
        private final AtomicReference<Throwable> throwableReference = new AtomicReference<>();
    }
}
