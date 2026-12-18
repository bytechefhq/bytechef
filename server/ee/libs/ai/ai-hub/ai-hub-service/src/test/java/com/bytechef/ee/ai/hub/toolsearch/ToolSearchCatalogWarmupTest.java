/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.InOrder;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.context.event.ApplicationReadyEvent;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ToolSearchCatalogWarmupTest {

    private static final Duration RETRY_INTERVAL = Duration.ofMinutes(1);

    private final AiHubGlobalToolCatalog askCatalog = new AiHubGlobalToolCatalog(
        "ask-session", List.of(mock(ToolCallback.class)));
    private final AiHubGlobalToolCatalog buildCatalog = new AiHubGlobalToolCatalog(
        "build-session", List.of(mock(ToolCallback.class)));
    private final AtomicLong nanoClock = new AtomicLong(1);
    private final QueuingExecutor queuingExecutor = new QueuingExecutor();
    private final ToolSearchCatalogFeeder toolSearchCatalogFeeder = mock(ToolSearchCatalogFeeder.class);

    @Test
    void testWarmUpIsNoOpWhenFeederAbsent() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(null, queuingExecutor);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(queuingExecutor.tasks).isEmpty();
    }

    @Test
    void testApplicationReadyStartsTheWarmUpOnTheExecutor() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, queuingExecutor);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(queuingExecutor.tasks).hasSize(1);

        verifyNoInteractions(toolSearchCatalogFeeder);

        queuingExecutor.runAll();

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();

        InOrder inOrder = inOrder(toolSearchCatalogFeeder);

        inOrder.verify(toolSearchCatalogFeeder)
            .populateGlobalTools("ask-session", askCatalog.toolCallbacks());
        inOrder.verify(toolSearchCatalogFeeder)
            .populateGlobalTools("build-session", buildCatalog.toolCallbacks());
        inOrder.verify(toolSearchCatalogFeeder)
            .populateClusterElementTools();
    }

    @Test
    @Timeout(5)
    void testIsReadyDoesNotWaitForTheWarmUp() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, queuingExecutor);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(queuingExecutor.tasks).hasSize(1);

        verifyNoInteractions(toolSearchCatalogFeeder);
    }

    @Test
    @Timeout(5)
    void testIsReadyDoesNotWaitForAPermitOfABusyExecutor() throws InterruptedException {
        CountDownLatch permitLatch = new CountDownLatch(1);
        CountDownLatch submittedLatch = new CountDownLatch(1);

        Executor busyExecutor = task -> {
            submittedLatch.countDown();

            try {
                permitLatch.await();
            } catch (InterruptedException exception) {
                Thread.currentThread()
                    .interrupt();

                throw new RejectedExecutionException(exception);
            }

            task.run();
        };

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = new ToolSearchCatalogWarmup(
            toolSearchCatalogFeeder, List.of(askCatalog), busyExecutor);

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(submittedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        permitLatch.countDown();

        while (!toolSearchCatalogWarmup.isReady()) {
            assertThat(submittedLatch.await(10, TimeUnit.MILLISECONDS)).isTrue();
        }

        verify(toolSearchCatalogFeeder).populateClusterElementTools();
    }

    @Test
    void testFirstTurnStartsTheWarmUpWhenTheApplicationReadyEventHasNotRun() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, queuingExecutor);

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(queuingExecutor.tasks).hasSize(1);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(queuingExecutor.tasks).hasSize(1);
    }

    @Test
    void testWarmUpPopulatesExactlyOnce() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, Runnable::run);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));
        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();

        verify(toolSearchCatalogFeeder, times(1)).populateGlobalTools("ask-session", askCatalog.toolCallbacks());
        verify(toolSearchCatalogFeeder, times(1)).populateClusterElementTools();
    }

    @Test
    void testTurnRetriesAFailedWarmUpOnlyAfterTheRetryInterval() {
        doThrow(new IllegalStateException("embedding unavailable")).doNothing()
            .when(toolSearchCatalogFeeder)
            .populateGlobalTools("ask-session", askCatalog.toolCallbacks());

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, Runnable::run);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos() - 1);

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        verify(toolSearchCatalogFeeder, times(1)).populateGlobalTools("ask-session", askCatalog.toolCallbacks());

        nanoClock.incrementAndGet();

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();

        verify(toolSearchCatalogFeeder, times(2)).populateGlobalTools("ask-session", askCatalog.toolCallbacks());
    }

    @Test
    void testRetryDelayDoublesAfterEachFailedWarmUp() {
        doThrow(new IllegalStateException("embedding unavailable"))
            .doThrow(new IllegalStateException("embedding unavailable"))
            .doNothing()
            .when(toolSearchCatalogFeeder)
            .populateClusterElementTools();

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, Runnable::run);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        verify(toolSearchCatalogFeeder, times(2)).populateClusterElementTools();

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();

        verify(toolSearchCatalogFeeder, times(3)).populateClusterElementTools();
    }

    @Test
    void testFailedClusterElementIndexingLeavesTheCatalogNotReady() {
        doThrow(new IllegalStateException("read timed out")).doNothing()
            .when(toolSearchCatalogFeeder)
            .populateClusterElementTools();

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, Runnable::run);

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();

        verify(toolSearchCatalogFeeder, times(2)).populateClusterElementTools();
    }

    @Test
    void testErrorDuringWarmUpIsRethrownAndRetriedAfterTheRetryInterval() {
        doThrow(new ServiceConfigurationError("component missing")).doNothing()
            .when(toolSearchCatalogFeeder)
            .populateClusterElementTools();

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, Runnable::run);

        assertThatThrownBy(() -> toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class)))
            .isInstanceOf(ServiceConfigurationError.class);

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();

        verify(toolSearchCatalogFeeder, times(1)).populateClusterElementTools();

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();
    }

    @Test
    void testRejectedWarmUpIsStartedAgainAfterTheRetryInterval() {
        List<Runnable> queuedTasks = new ArrayList<>();
        AtomicLong executeCount = new AtomicLong();

        ToolSearchCatalogWarmup toolSearchCatalogWarmup = warmup(toolSearchCatalogFeeder, task -> {
            if (executeCount.incrementAndGet() == 1) {
                throw new RejectedExecutionException("worker lane closed");
            }

            queuedTasks.add(task);
        });

        toolSearchCatalogWarmup.onApplicationEvent(mock(ApplicationReadyEvent.class));

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(queuedTasks).isEmpty();

        nanoClock.addAndGet(RETRY_INTERVAL.toNanos());

        assertThat(toolSearchCatalogWarmup.isReady()).isFalse();
        assertThat(queuedTasks).hasSize(1);

        queuedTasks.forEach(Runnable::run);

        assertThat(toolSearchCatalogWarmup.isReady()).isTrue();
    }

    @Test
    void testRetryDelayDoublesUpToOneHour() {
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 2)).isEqualTo(Duration.ofMinutes(2));
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 4)).isEqualTo(Duration.ofMinutes(8));
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 7)).isEqualTo(Duration.ofHours(1));
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 64)).isEqualTo(Duration.ofHours(1));
        assertThat(ToolSearchCatalogWarmup.retryDelay(RETRY_INTERVAL, 65)).isEqualTo(Duration.ofHours(1));
    }

    private ToolSearchCatalogWarmup warmup(ToolSearchCatalogFeeder toolSearchCatalogFeeder, Executor executor) {
        return new ToolSearchCatalogWarmup(
            toolSearchCatalogFeeder, List.of(askCatalog, buildCatalog), executor, Runnable::run, RETRY_INTERVAL,
            nanoClock::get);
    }

    private static final class QueuingExecutor implements Executor {

        private final List<Runnable> tasks = new ArrayList<>();

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }

        void runAll() {
            List<Runnable> queuedTasks = new ArrayList<>(tasks);

            tasks.clear();

            queuedTasks.forEach(Runnable::run);
        }
    }
}
