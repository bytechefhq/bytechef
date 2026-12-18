/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ToolSearchCatalogWarmup implements ApplicationListener<ApplicationReadyEvent> {

    static final Duration DEFAULT_RETRY_INTERVAL = Duration.ofMinutes(1);

    static final Duration MAX_RETRY_INTERVAL = Duration.ofHours(1);

    static final Duration SLOW_RUN_THRESHOLD = Duration.ofMinutes(15);

    private static final Logger log = LoggerFactory.getLogger(ToolSearchCatalogWarmup.class);

    private final Executor executor;
    private final List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private final Executor handOffExecutor;
    private final LongSupplier nanoClock;
    private final Duration retryInterval;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean slowRunLogged = new AtomicBoolean();
    private final @Nullable ToolSearchCatalogFeeder toolSearchCatalogFeeder;

    private volatile int failureCount;
    private volatile boolean populated;
    private volatile @Nullable Long retryAfterNanos;
    private volatile long runStartNanos;

    public ToolSearchCatalogWarmup(
        @Nullable ToolSearchCatalogFeeder toolSearchCatalogFeeder, List<AiHubGlobalToolCatalog> globalToolCatalogs,
        Executor executor) {

        this(
            toolSearchCatalogFeeder, globalToolCatalogs, executor, ToolSearchCatalogWarmup::startHandOffThread,
            DEFAULT_RETRY_INTERVAL, System::nanoTime);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    ToolSearchCatalogWarmup(
        @Nullable ToolSearchCatalogFeeder toolSearchCatalogFeeder, List<AiHubGlobalToolCatalog> globalToolCatalogs,
        Executor executor, Executor handOffExecutor, Duration retryInterval, LongSupplier nanoClock) {

        this.executor = executor;
        this.globalToolCatalogs = List.copyOf(globalToolCatalogs);
        this.handOffExecutor = handOffExecutor;
        this.nanoClock = nanoClock;
        this.retryInterval = retryInterval;
        this.toolSearchCatalogFeeder = toolSearchCatalogFeeder;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent applicationReadyEvent) {
        startInBackground();
    }

    public boolean isReady() {
        if (populated) {
            return true;
        }

        if (running.get()) {
            logSlowRun();

            return populated;
        }

        Long currentRetryAfterNanos = retryAfterNanos;

        if (currentRetryAfterNanos == null || nanoClock.getAsLong() - currentRetryAfterNanos >= 0) {
            startInBackground();
        }

        return populated;
    }

    static Duration retryDelay(Duration retryInterval, int failures) {
        Duration delay = retryInterval.multipliedBy(1L << Math.min(failures - 1, 10));

        return delay.compareTo(MAX_RETRY_INTERVAL) > 0 ? MAX_RETRY_INTERVAL : delay;
    }

    private void startInBackground() {
        if (populated || toolSearchCatalogFeeder == null || !running.compareAndSet(false, true)) {
            return;
        }

        runStartNanos = nanoClock.getAsLong();

        slowRunLogged.set(false);

        try {
            handOffExecutor.execute(() -> submit(toolSearchCatalogFeeder));
        } catch (RejectedExecutionException exception) {
            handleRejected(exception);
        }
    }

    private void submit(ToolSearchCatalogFeeder toolSearchCatalogFeeder) {
        try {
            executor.execute(() -> {
                try {
                    warmUp(toolSearchCatalogFeeder);
                } finally {
                    running.set(false);
                }
            });
        } catch (RejectedExecutionException exception) {
            handleRejected(exception);
        }
    }

    private void handleRejected(RejectedExecutionException exception) {
        Duration delay = scheduleRetry();

        running.set(false);

        log.warn("Tool search catalog indexing could not start; a turn retries it in {}", delay, exception);
    }

    private void warmUp(ToolSearchCatalogFeeder toolSearchCatalogFeeder) {
        long startNanos = nanoClock.getAsLong();

        log.info(
            "Tool search catalog indexing started; until it finishes, AI Hub turns get the catalog tools directly " +
                "and no component tools");

        try {
            for (AiHubGlobalToolCatalog aiHubGlobalToolCatalog : globalToolCatalogs) {
                toolSearchCatalogFeeder.populateGlobalTools(
                    aiHubGlobalToolCatalog.sessionId(), aiHubGlobalToolCatalog.toolCallbacks());
            }

            toolSearchCatalogFeeder.populateClusterElementTools();

            populated = true;

            Duration elapsed = Duration.ofNanos(nanoClock.getAsLong() - startNanos);

            log.info("Tool search catalog indexing finished in {} ms", elapsed.toMillis());
        } catch (RuntimeException exception) {
            Duration delay = scheduleRetry();

            log.warn(
                "Tool search catalog indexing failed; turns get the catalog tools directly, and a turn retries it " +
                    "in {}",
                delay, exception);
        } catch (Error error) {
            Duration delay = scheduleRetry();

            log.error("Tool search catalog indexing failed; a turn retries it in {}", delay, error);

            throw error;
        }
    }

    private void logSlowRun() {
        Duration elapsed = Duration.ofNanos(nanoClock.getAsLong() - runStartNanos);

        if (elapsed.compareTo(SLOW_RUN_THRESHOLD) > 0 && slowRunLogged.compareAndSet(false, true)) {
            log.warn("Tool search catalog indexing is still running after {}", elapsed);
        }
    }

    private Duration scheduleRetry() {
        int failures = failureCount + 1;

        failureCount = failures;

        Duration delay = retryDelay(retryInterval, failures);

        retryAfterNanos = nanoClock.getAsLong() + delay.toNanos();

        return delay;
    }

    private static void startHandOffThread(Runnable task) {
        Thread thread = Thread.ofVirtual()
            .name("tool-search-catalog-warm-up")
            .unstarted(task);

        thread.start();
    }
}
