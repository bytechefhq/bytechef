/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.commons.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.KeyedPlaces.Limit;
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
 * @author Ivica Cardic
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class KeyedPlacesTest {

    private static final Duration LONG_WAIT = Duration.ofSeconds(50);
    private static final Duration SHORT_WAIT = Duration.ofMillis(200);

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
    void testFifthCallOfAKeyWaitsWhileAnotherKeyGoesOn() throws InterruptedException {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, LONG_WAIT);

        occupyPlaces(keyedPlaces, "ana", 4);

        Call fifthCall = startCall(keyedPlaces, "ana");

        awaitWaiting(fifthCall.thread);

        assertThat(keyedPlaces.<String>run("ivo", () -> "ran", RefusedException::new)).isEqualTo("ran");
        assertThat(fifthCall.ran).isFalse();

        finishLatch.countDown();
        fifthCall.thread.join();

        assertThat(fifthCall.ran).isTrue();
    }

    @Test
    void testFifthCallOfAKeyIsRefusedAfterTheWait() throws InterruptedException {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, SHORT_WAIT);

        occupyPlaces(keyedPlaces, "ana", 4);

        long start = System.nanoTime();

        assertRefused(keyedPlaces, "ana", Limit.KEY);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(SHORT_WAIT);
    }

    @Test
    void testEleventhCallIsRefusedByTheServer() throws InterruptedException {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, SHORT_WAIT);

        occupyPlaces(keyedPlaces, "ana", 4);
        occupyPlaces(keyedPlaces, "ivo", 4);
        occupyPlaces(keyedPlaces, "eva", 2);

        for (int index = 0; index < 5; index++) {
            assertRefused(keyedPlaces, "jan", Limit.SERVER);
        }

        assertThat(keyedPlaces.keyCount()).isEqualTo(3);
    }

    @Test
    void testExceptionFreesThePlaces() {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, SHORT_WAIT);

        for (int index = 0; index < 15; index++) {
            assertThatThrownBy(
                () -> keyedPlaces.run(
                    "ana",
                    () -> {
                        throw new IllegalStateException("failed");
                    },
                    RefusedException::new))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage("failed");
        }

        assertThat(keyedPlaces.keyCount()).isZero();
    }

    @Test
    void testInterruptEndsTheWait() throws InterruptedException {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, LONG_WAIT);

        occupyPlaces(keyedPlaces, "ana", 4);

        Call fifthCall = startCall(keyedPlaces, "ana");

        awaitWaiting(fifthCall.thread);

        fifthCall.thread.interrupt();
        fifthCall.thread.join();

        assertThat(fifthCall.ran).isFalse();
        assertThat(fifthCall.interrupted).isTrue();
        assertThat(fifthCall.exceptionReference.get())
            .isInstanceOfSatisfying(
                RefusedException.class, exception -> assertThat(exception.limit).isEqualTo(Limit.KEY));
    }

    @Test
    void testKeyIsForgottenWithItsLastCall() throws InterruptedException {
        KeyedPlaces<String> keyedPlaces = new KeyedPlaces<>(4, 10, LONG_WAIT);

        occupyPlaces(keyedPlaces, "ana", 4);

        Call fifthCall = startCall(keyedPlaces, "ana");

        awaitWaiting(fifthCall.thread);

        occupyPlaces(keyedPlaces, "ivo", 1);

        assertThat(keyedPlaces.keyCount()).isEqualTo(2);

        finishLatch.countDown();

        for (Thread thread : threads) {
            thread.join();
        }

        assertThat(fifthCall.ran).isTrue();
        assertThat(keyedPlaces.keyCount()).isZero();
    }

    private static void assertRefused(KeyedPlaces<String> keyedPlaces, String key, Limit limit) {
        AtomicBoolean ran = new AtomicBoolean();

        assertThatThrownBy(
            () -> keyedPlaces.run(
                key,
                () -> {
                    ran.set(true);

                    return "ran";
                },
                RefusedException::new))
                    .isInstanceOfSatisfying(
                        RefusedException.class, exception -> assertThat(exception.limit).isEqualTo(limit));

        assertThat(ran).isFalse();
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            countDownLatch.await();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private static void awaitWaiting(Thread thread) {
        while (thread.getState() != Thread.State.TIMED_WAITING) {
            assertThat(thread.getState()).isNotEqualTo(Thread.State.TERMINATED);

            Thread.onSpinWait();
        }
    }

    private void occupyPlaces(KeyedPlaces<String> keyedPlaces, String key, int count) throws InterruptedException {
        CountDownLatch runningLatch = new CountDownLatch(count);

        for (int index = 0; index < count; index++) {
            startCall(keyedPlaces, key, () -> {
                runningLatch.countDown();

                await(finishLatch);
            });
        }

        runningLatch.await();
    }

    private Call startCall(KeyedPlaces<String> keyedPlaces, String key) {
        return startCall(keyedPlaces, key, () -> {});
    }

    private Call startCall(KeyedPlaces<String> keyedPlaces, String key, Runnable runnable) {
        Call call = new Call();

        call.thread = new Thread(() -> {
            try {
                keyedPlaces.run(
                    key,
                    () -> {
                        call.ran.set(true);

                        runnable.run();

                        return "ran";
                    },
                    RefusedException::new);
            } catch (RuntimeException runtimeException) {
                call.exceptionReference.set(runtimeException);
            }

            Thread currentThread = Thread.currentThread();

            call.interrupted.set(currentThread.isInterrupted());
        });

        threads.add(call.thread);

        call.thread.start();

        return call;
    }

    private static final class Call {

        private final AtomicReference<RuntimeException> exceptionReference = new AtomicReference<>();
        private final AtomicBoolean interrupted = new AtomicBoolean();
        private final AtomicBoolean ran = new AtomicBoolean();
        private Thread thread;
    }

    private static final class RefusedException extends RuntimeException {

        private final Limit limit;

        private RefusedException(Limit limit) {
            this.limit = limit;
        }
    }
}
