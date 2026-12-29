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

package com.bytechef.platform.workflow.test.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.workflow.test.facade.PausedTestRuns.PausedTestRun;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Scheduler;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PausedTestRunsTest {

    private static final Duration EXPIRE_AFTER_ACCESS = Duration.ofMinutes(10);
    private static final int MAXIMUM_SIZE = 2;

    private final List<PausedTestRun> deletedPausedTestRuns = new CopyOnWriteArrayList<>();
    private final AtomicLong tickerNanos = new AtomicLong();

    private PausedTestRuns pausedTestRuns;

    @BeforeEach
    void beforeEach() {
        pausedTestRuns = new PausedTestRuns(
            MAXIMUM_SIZE, EXPIRE_AFTER_ACCESS, Scheduler.disabledScheduler(), tickerNanos::get,
            deletedPausedTestRuns::add);
    }

    @Test
    void testExpiredRunIsDeleted() {
        PausedTestRun pausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));

        pausedTestRuns.put(pausedTestRun);

        tickerNanos.addAndGet(EXPIRE_AFTER_ACCESS.toNanos());

        pausedTestRuns.cleanUp();

        assertThat(deletedPausedTestRuns).containsExactly(pausedTestRun);
        assertThat(pausedTestRuns.peek(1L)).isEmpty();
    }

    @Test
    void testExpiredRunIsDeletedByTheSchedulerWithoutACacheAccess() {
        AtomicReference<Runnable> scheduledCleanUpReference = new AtomicReference<>();

        Scheduler scheduler = (executor, command, delay, timeUnit) -> {
            scheduledCleanUpReference.set(command);

            return new CompletableFuture<>();
        };

        pausedTestRuns = new PausedTestRuns(
            MAXIMUM_SIZE, EXPIRE_AFTER_ACCESS, scheduler, tickerNanos::get, deletedPausedTestRuns::add);

        PausedTestRun pausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));

        pausedTestRuns.put(pausedTestRun);

        tickerNanos.addAndGet(EXPIRE_AFTER_ACCESS.toNanos());

        assertThat(deletedPausedTestRuns).isEmpty();

        Runnable scheduledCleanUp = scheduledCleanUpReference.get();

        scheduledCleanUp.run();

        assertThat(deletedPausedTestRuns).containsExactly(pausedTestRun);
    }

    @Test
    void testCapRemovesTheOldestPause() {
        PausedTestRun oldestPausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));
        PausedTestRun middlePausedTestRun = createPausedTestRun(2L, Instant.parse("2026-12-21T10:01:00Z"));
        PausedTestRun newestPausedTestRun = createPausedTestRun(3L, Instant.parse("2026-12-21T10:02:00Z"));

        pausedTestRuns.put(middlePausedTestRun);
        pausedTestRuns.put(oldestPausedTestRun);
        pausedTestRuns.put(newestPausedTestRun);

        assertThat(deletedPausedTestRuns).containsExactly(oldestPausedTestRun);
        assertThat(pausedTestRuns.peek(1L)).isEmpty();
        assertThat(pausedTestRuns.peek(2L)).contains(middlePausedTestRun);
        assertThat(pausedTestRuns.peek(3L)).contains(newestPausedTestRun);
    }

    @Test
    void testRemoveDoesNotDelete() {
        PausedTestRun pausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));

        pausedTestRuns.put(pausedTestRun);

        assertThat(pausedTestRuns.remove(pausedTestRun)).isTrue();
        assertThat(pausedTestRuns.remove(pausedTestRun)).isFalse();
        assertThat(pausedTestRuns.peek(1L)).isEmpty();

        pausedTestRuns.cleanUp();

        assertThat(deletedPausedTestRuns).isEmpty();
    }

    @Test
    void testDiscardDeletes() {
        PausedTestRun pausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));

        pausedTestRuns.put(pausedTestRun);

        assertThat(pausedTestRuns.discard(1L)).isTrue();
        assertThat(deletedPausedTestRuns).containsExactly(pausedTestRun);
        assertThat(pausedTestRuns.peek(1L)).isEmpty();

        assertThat(pausedTestRuns.discard(1L)).isFalse();
        assertThat(deletedPausedTestRuns).hasSize(1);
    }

    @Test
    void testConcurrentRemoveSucceedsOnce() throws Exception {
        PausedTestRun pausedTestRun = createPausedTestRun(1L, Instant.parse("2026-12-21T10:00:00Z"));

        pausedTestRuns.put(pausedTestRun);

        CountDownLatch startLatch = new CountDownLatch(1);

        CompletableFuture<Boolean> firstRemove = CompletableFuture.supplyAsync(
            () -> awaitAndRemove(startLatch, pausedTestRun));
        CompletableFuture<Boolean> secondRemove = CompletableFuture.supplyAsync(
            () -> awaitAndRemove(startLatch, pausedTestRun));

        startLatch.countDown();

        List<Boolean> removeResults = List.of(
            firstRemove.get(5, TimeUnit.SECONDS), secondRemove.get(5, TimeUnit.SECONDS));

        assertThat(removeResults).containsExactlyInAnyOrder(true, false);
        assertThat(deletedPausedTestRuns).isEmpty();
    }

    private boolean awaitAndRemove(CountDownLatch startLatch, PausedTestRun pausedTestRun) {
        try {
            if (!startLatch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The start latch was not released");
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }

        return pausedTestRuns.remove(pausedTestRun);
    }

    private static PausedTestRun createPausedTestRun(long jobId, Instant pausedAt) {
        return new PausedTestRun(jobId, jobId, TenantContext.getCurrentTenantId(), "workflow1", "user", pausedAt);
    }
}
