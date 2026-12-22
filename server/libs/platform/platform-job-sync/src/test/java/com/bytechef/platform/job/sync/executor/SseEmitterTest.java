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

package com.bytechef.platform.job.sync.executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SseEmitterTest {

    @Test
    void testSendNotifiesEveryListenerAndRethrowsTheFirstFailure() {
        SseEmitter sseEmitter = new SseEmitter();

        IllegalStateException firstFailure = new IllegalStateException("first");
        IllegalStateException secondFailure = new IllegalStateException("second");
        List<Object> received = new ArrayList<>();

        sseEmitter.addEventListener(payload -> {
            throw firstFailure;
        });
        sseEmitter.addEventListener(received::add);
        sseEmitter.addEventListener(payload -> {
            throw secondFailure;
        });

        assertThatThrownBy(() -> sseEmitter.send("question"))
            .isSameAs(firstFailure)
            .hasSuppressedException(secondFailure);

        assertThat(received).containsExactly("question");
    }

    @Test
    void testSendDoesNotThrowWhenEveryListenerSucceeds() {
        SseEmitter sseEmitter = new SseEmitter();

        List<Object> received = new ArrayList<>();

        sseEmitter.addEventListener(received::add);

        sseEmitter.send("chunk");

        assertThat(received).containsExactly("chunk");
    }

    @Test
    void testTimeoutListenerAddedAfterTheTimeoutIsCalledOnce() {
        SseEmitter sseEmitter = new SseEmitter();

        AtomicInteger timeoutCount = new AtomicInteger();

        sseEmitter.triggerTimeout();
        sseEmitter.complete();

        sseEmitter.addTimeoutListener(timeoutCount::incrementAndGet);

        sseEmitter.triggerTimeout();

        assertThat(timeoutCount).hasValue(1);
    }

    @Test
    void testTimeoutListenerAddedDuringTheTimeoutIsCalledOnce() throws Exception {
        for (int round = 0; round < 5000; round++) {
            SseEmitter sseEmitter = new SseEmitter();

            AtomicInteger timeoutCount = new AtomicInteger();
            CyclicBarrier cyclicBarrier = new CyclicBarrier(2);

            CompletableFuture<Void> timeoutFuture = CompletableFuture.runAsync(() -> {
                awaitBarrier(cyclicBarrier);

                sseEmitter.triggerTimeout();
            });

            awaitBarrier(cyclicBarrier);

            sseEmitter.addTimeoutListener(timeoutCount::incrementAndGet);

            timeoutFuture.get(10, TimeUnit.SECONDS);

            assertThat(timeoutCount).hasValue(1);
        }
    }

    private static void awaitBarrier(CyclicBarrier cyclicBarrier) {
        try {
            cyclicBarrier.await(10, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
