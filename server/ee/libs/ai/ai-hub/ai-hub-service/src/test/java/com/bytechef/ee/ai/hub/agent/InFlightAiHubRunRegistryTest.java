/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.agui.core.event.BaseEvent;
import com.agui.core.event.RunStartedEvent;
import com.agui.core.event.TextMessageContentEvent;
import com.agui.core.type.EventType;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.Attachment;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class InFlightAiHubRunRegistryTest {

    @Test
    void testRetireThreadCancelsTheRunATryStartInstallsWhileTheRetireRaces() throws Exception {
        CountDownLatch insideComputeLatch = new CountDownLatch(1);
        CountDownLatch releaseComputeLatch = new CountDownLatch(1);

        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(
            blockingFirstComputeCache(insideComputeLatch, releaseComputeLatch));

        AtomicReference<Optional<InFlightRun>> startedRunReference = new AtomicReference<>();

        Thread tryStartThread = new Thread(
            () -> startedRunReference.set(inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")), "try-start");
        Thread retireThread = new Thread(() -> inFlightAiHubRunRegistry.retireThread("thread-1"), "retire");

        tryStartThread.start();

        assertThat(insideComputeLatch.await(5, TimeUnit.SECONDS)).isTrue();

        retireThread.start();

        assertThat(awaitBlocked(retireThread))
            .as("the retire thread must block on the entry tryStart holds before the race is released")
            .isTrue();

        releaseComputeLatch.countDown();

        tryStartThread.join(5_000);
        retireThread.join(5_000);

        Optional<InFlightRun> startedRun = startedRunReference.get();

        assertThat(startedRun).isPresent();
        assertThat(startedRun.get()
            .isTerminated()).isTrue();
        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isEmpty();
    }

    @Test
    void testReleaseActionsRunOnTheReleaseExecutorNotOnTheReleasingThread() {
        List<Runnable> scheduledActions = new ArrayList<>();
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(scheduledActions::add);
        List<String> ranActions = new ArrayList<>();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-held", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.runWhenReleased("thread-held", () -> ranActions.add("held"));

        run.complete();

        assertThat(ranActions).isEmpty();
        assertThat(scheduledActions).hasSize(1);

        scheduledActions.getFirst()
            .run();

        assertThat(ranActions).containsExactly("held");
    }

    @Test
    void testAReleaseActionQueuedAfterTheThreadRetiredIsRefused() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        List<String> ranActions = new ArrayList<>();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-held", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.retireThread("thread-held");
        inFlightAiHubRunRegistry.runWhenReleased("thread-held", () -> ranActions.add("held"));

        run.complete();

        inFlightAiHubRunRegistry.runWhenReleased("thread-held", () -> ranActions.add("after-release"));
        inFlightAiHubRunRegistry.runWhenReleased("thread-free", () -> ranActions.add("free"));

        assertThat(ranActions).containsExactly("free");
    }

    @Test
    void testTryStartOnARetiredThreadFailsUntilItIsReinstated() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        inFlightAiHubRunRegistry.retireThread("thread-1");

        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")).isEmpty();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();

        inFlightAiHubRunRegistry.reinstateThread("thread-1");

        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isPresent();
    }

    @Test
    void testDiscardedReleaseActionsNeverRun() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        List<String> ranActions = new ArrayList<>();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-held", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.runWhenReleased("thread-held", () -> ranActions.add("held"));
        inFlightAiHubRunRegistry.retireThread("thread-held");

        run.complete();

        assertThat(ranActions).isEmpty();
    }

    @Test
    void testRunWhenReleasedRunsAtOnceForAFreeThreadAndOtherwiseWhenTheHoldingRunEnds() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();
        List<String> ranActions = new ArrayList<>();

        inFlightAiHubRunRegistry.runWhenReleased("thread-free", () -> ranActions.add("free"));

        assertThat(ranActions).containsExactly("free");

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-held", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.runWhenReleased("thread-held", () -> ranActions.add("held"));

        assertThat(ranActions).containsExactly("free");

        run.complete();

        assertThat(ranActions).containsExactly("free", "held");
    }

    @Test
    void testAttachAfterFirstEventReplaysHistoryThenReceivesLiveTail() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.emit(new RunStartedEvent());
        run.emit(textContent("hel"));

        Flux<BaseEvent> attached = attachEvents(inFlightAiHubRunRegistry, "thread-1", "run-1")
            .orElseThrow();

        StepVerifier.create(attached)
            .then(() -> {
                run.emit(textContent("lo"));
                run.complete();
            })
            .assertNext(event -> assertThat(event.getType()).isEqualTo(EventType.RUN_STARTED))
            .assertNext(event -> assertThat(((TextMessageContentEvent) event).getDelta()).isEqualTo("hel"))
            .assertNext(event -> assertThat(((TextMessageContentEvent) event).getDelta()).isEqualTo("lo"))
            .verifyComplete();
    }

    @Test
    void testSecondTryStartForTheSameThreadIsRefusedWhileTheFirstIsInFlight() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        Optional<InFlightRun> first = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1");
        Optional<InFlightRun> second = inFlightAiHubRunRegistry.tryStart("thread-1", "run-2");

        assertThat(first).isPresent();
        assertThat(second).isEmpty();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testTryStartOnAnotherThreadIsIndependent() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.tryStart("thread-1", "run-1");

        assertThat(inFlightAiHubRunRegistry.tryStart("thread-2", "run-2")).isPresent();
    }

    @Test
    void testTryStartReplacesATerminatedEntrySoTheNewBufferStartsEmpty() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun first = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        first.emit(textContent("stale"));
        first.complete();

        InFlightRun second = inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(second).isNotSameAs(first);
        assertThat(second.getRunId()).isEqualTo("run-2");

        second.emit(textContent("fresh"));

        List<BaseEvent> replayed = new ArrayList<>();

        attachEvents(inFlightAiHubRunRegistry, "thread-1", "run-2")
            .orElseThrow()
            .take(Duration.ofMillis(100))
            .doOnNext(replayed::add)
            .blockLast(Duration.ofMillis(200));

        assertThat(replayed)
            .extracting(event -> ((TextMessageContentEvent) event).getDelta())
            .containsExactly("fresh");
    }

    @Test
    void testIsInFlightFalseAfterCompletion() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();

        run.complete();

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testAttachReturnsEmptyWhenNoRunRegistered() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        Optional<Flux<BaseEvent>> attached = attachEvents(inFlightAiHubRunRegistry, "ghost-thread", "run-1");

        assertThat(attached).isEmpty();
    }

    @Test
    void testCompletePropagatesTerminalSignalToActiveSubscribers() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        StepVerifier.create(run.asFlux())
            .then(() -> {
                run.emit(textContent("partial"));
                run.complete();
            })
            .assertNext(event -> assertThat(((TextMessageContentEvent) event).getDelta()).isEqualTo("partial"))
            .verifyComplete();
    }

    @Test
    void testFailPropagatesErrorToActiveSubscribers() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        IllegalStateException failure = new IllegalStateException("boom");

        StepVerifier.create(run.asFlux())
            .then(() -> run.fail(failure))
            .verifyErrorMatches(throwable -> throwable == failure);

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testCancelMarksRunTerminatedAndCompletesSubscribers() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        StepVerifier.create(run.asFlux())
            .then(() -> {
                run.emit(textContent("partial"));

                assertThat(inFlightAiHubRunRegistry.cancel("thread-1", null)).isTrue();
            })
            .assertNext(event -> assertThat(((TextMessageContentEvent) event).getDelta()).isEqualTo("partial"))
            .verifyComplete();
    }

    @Test
    void testACancelledRunHoldsTheThreadUntilItsAgentStops() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.cancel("thread-1", null);

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isEmpty();

        run.complete();

        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isPresent();
    }

    @Test
    void testACancelledRunWhoseAgentNeverStopsReleasesTheThreadAfterTheDrainTimeout() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.cancel("thread-1", null);

        assertThat(run.holdsThread(Instant.now()
            .plus(InFlightAiHubRunRegistry.DRAIN_TIMEOUT)
            .plusSeconds(1))).isFalse();
    }

    @Test
    void testCancelSignalsTheStopOfTheRunsAgent() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.tryStart("thread-1", "run-1");

        StepVerifier.create(inFlightAiHubRunRegistry.stopRequested("thread-1"))
            .then(() -> inFlightAiHubRunRegistry.cancel("thread-1", null))
            .verifyComplete();
    }

    @Test
    void testStopIsNeverRequestedForAThreadWithNoRun() {
        StepVerifier.create(createRegistry().stopRequested("ghost-thread"))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(50))
            .thenCancel()
            .verify();
    }

    @Test
    void testCancelBeforeTryStartTombstonesRunIdSoTheRaceLosingRunIsBornTerminated() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        assertThat(inFlightAiHubRunRegistry.cancel("thread-1", "run-1")).isFalse();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(run.isTerminated()).isTrue();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testCancelTombstoneIsRunIdScopedSoADeliberateNewTurnStillStarts() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.cancel("thread-1", "run-1");

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(run.isTerminated()).isFalse();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testCancelWithRunIdStillTerminatesAnAlreadyRegisteredRun() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.tryStart("thread-1", "run-1");

        assertThat(inFlightAiHubRunRegistry.cancel("thread-1", "run-1")).isTrue();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testAThreadIdOfAnotherTenantNeitherAttachesToNorBlocksItsRun() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry();

        Optional<InFlightRun> tenantRun = TenantContext.callWithTenantId(
            "tenant_a", () -> inFlightAiHubRunRegistry.tryStart("thread-1", "run-1"));

        assertThat(tenantRun).isPresent();

        TenantContext.runWithTenantId("tenant_b", () -> {
            assertThat(attachEvents(inFlightAiHubRunRegistry, "thread-1", "run-1")).isEmpty();
            assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isFalse();
            assertThat(inFlightAiHubRunRegistry.cancel("thread-1", null)).isFalse();
            assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isPresent();
        });

        assertThat(tenantRun.get()
            .isTerminated()).isFalse();
        assertThat(TenantContext.callWithTenantId("tenant_a", () -> inFlightAiHubRunRegistry.isInFlight("thread-1")))
            .isTrue();
    }

    @Test
    void testADelayedCancelOfAFinishedRunDoesNotCancelTheThreadsNextRun() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun firstRun = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        firstRun.complete();

        InFlightRun nextRun = inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(inFlightAiHubRunRegistry.cancel("thread-1", "run-1")).isFalse();
        assertThat(nextRun.isTerminated()).isFalse();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testCancelWithoutRunIdCancelsTheRegisteredRunWhateverItsId() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(inFlightAiHubRunRegistry.cancel("thread-1", null)).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    void testCancelReturnsFalseForUnknownOrAlreadyTerminatedRun() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        assertThat(inFlightAiHubRunRegistry.cancel("unknown-thread", null)).isFalse();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.complete();

        assertThat(inFlightAiHubRunRegistry.cancel("thread-1", null)).isFalse();
    }

    @Test
    void testEventsOfACancelledRunDoNotReachTheNextRunOnTheSameThread() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun cancelledRun = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        inFlightAiHubRunRegistry.cancel("thread-1", null);

        cancelledRun.complete();

        InFlightRun nextRun = inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")
            .orElseThrow();

        cancelledRun.emit(textContent("late"));
        nextRun.emit(textContent("current"));

        List<BaseEvent> replayed = new ArrayList<>();

        attachEvents(inFlightAiHubRunRegistry, "thread-1", "run-2")
            .orElseThrow()
            .take(Duration.ofMillis(100))
            .doOnNext(replayed::add)
            .blockLast(Duration.ofMillis(200));

        assertThat(replayed)
            .extracting(event -> ((TextMessageContentEvent) event).getDelta())
            .containsExactly("current");
    }

    @Test
    void testFetchActiveRunIdReportsTheRunOnEveryServerUntilItEnds() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        assertThat(firstServer.fetchActiveRunId("thread-1")).isEmpty();

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(firstServer.fetchActiveRunId("thread-1")).contains("run-1");
        assertThat(secondServer.fetchActiveRunId("thread-1")).contains("run-1");

        run.complete();

        assertThat(firstServer.fetchActiveRunId("thread-1")).isEmpty();
        assertThat(secondServer.fetchActiveRunId("thread-1")).isEmpty();
    }

    @Test
    void testFetchActiveRunIdSkipsARunStoppedFromAnotherServer() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(secondServer.cancel("thread-1", "run-1")).isTrue();

        assertThat(secondServer.fetchActiveRunId("thread-1")).isEmpty();
    }

    @Test
    void testAttachToARunHeldByAnotherServerReportsItHeldElsewhere() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(secondServer.attach("thread-1", "run-1")).containsInstanceOf(Attachment.HeldElsewhere.class);

        run.complete();

        assertThat(secondServer.attach("thread-1", "run-1")).isEmpty();
        assertThat(firstServer.attach("thread-1", "run-1")).containsInstanceOf(Attachment.Events.class);
    }

    @Test
    void testAttachDoesNotReplayThePreviousLocalRunWhileAnotherServerHoldsTheThread() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun previousRun = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        previousRun.complete();

        secondServer.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(firstServer.attach("thread-1", "run-2")).containsInstanceOf(Attachment.HeldElsewhere.class);
    }

    @Test
    void testAttachToAPendingRunReportsItHeldElsewhereUntilItStarts() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.markPending("run-1");

        assertThat(inFlightAiHubRunRegistry.attach("thread-1", "run-1"))
            .containsInstanceOf(Attachment.HeldElsewhere.class);

        inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow()
            .complete();

        assertThat(inFlightAiHubRunRegistry.attach("thread-1", "run-1")).containsInstanceOf(Attachment.Events.class);
    }

    @Test
    void testCancellingAPendingRunEndsItsAttachment() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        inFlightAiHubRunRegistry.markPending("run-1");

        inFlightAiHubRunRegistry.cancel("thread-1", "run-1");

        assertThat(inFlightAiHubRunRegistry.attach("thread-1", "run-1")).isEmpty();
    }

    @Test
    void testAttachToARunThatFailedOnAnotherServerReturnsItsError() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        firstServer.recordRunError(run, "MODEL_UNAVAILABLE", "The model is unavailable");

        run.complete();

        assertThat(secondServer.attach("thread-1", "run-1"))
            .contains(new Attachment.Failed("MODEL_UNAVAILABLE", "The model is unavailable"));
        assertThat(secondServer.attach("thread-1", "run-2")).isEmpty();
    }

    @Test
    void testAnotherServerCannotStartATurnWhileTheThreadIsHeld() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(secondServer.tryStart("thread-1", "run-2")).isEmpty();
        assertThat(secondServer.isInFlight("thread-1")).isTrue();
        assertThat(secondServer.attach("thread-1", "run-1")).containsInstanceOf(Attachment.HeldElsewhere.class);

        run.complete();

        assertThat(secondServer.isInFlight("thread-1")).isFalse();
        assertThat(secondServer.tryStart("thread-1", "run-2")).isPresent();
        assertThat(firstServer.tryStart("thread-1", "run-3")).isEmpty();
    }

    @Test
    void testAwaitHoldReleaseWaitsForAHoldOfAnyServerButNotForATurn() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        for (InFlightAiHubRunRegistry waitingServer : List.of(firstServer, secondServer)) {
            InFlightRun hold = firstServer.tryStart("thread-1", null)
                .orElseThrow();

            CompletableFuture.delayedExecutor(200, TimeUnit.MILLISECONDS)
                .execute(hold::complete);

            waitingServer.awaitHoldRelease("thread-1");

            assertThat(waitingServer.isInFlight("thread-1")).isFalse();
        }

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        firstServer.awaitHoldRelease("thread-1");
        secondServer.awaitHoldRelease("thread-1");

        assertThat(run.isTerminated()).isFalse();
        assertThat(secondServer.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testAStopOnAnotherServerStopsTheRunAtTheHoldingServersNextTick() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        StepVerifier.create(firstServer.stopRequested("thread-1"))
            .then(() -> {
                assertThat(secondServer.cancel("thread-1", "run-1")).isTrue();
                assertThat(run.isTerminated()).isFalse();

                firstServer.tick();
            })
            .verifyComplete();

        assertThat(run.isTerminated()).isTrue();
        assertThat(secondServer.isInFlight("thread-1")).isTrue();

        run.complete();

        assertThat(secondServer.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testARemoteStopNamingAnotherRunIsIgnored() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(secondServer.cancel("thread-1", "run-0")).isFalse();

        firstServer.tick();

        assertThat(run.isTerminated()).isFalse();
    }

    @Test
    void testRetiringOnAnotherServerStopsTheRunAndRefusesNewTurnsEverywhere() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(secondServer.retireThread("thread-1")).isTrue();

        firstServer.tick();

        assertThat(run.isTerminated()).isTrue();
        assertThat(firstServer.isRetired("thread-1")).isTrue();

        run.complete();

        assertThat(firstServer.tryStart("thread-1", "run-2")).isEmpty();
        assertThat(secondServer.tryStart("thread-1", "run-2")).isEmpty();

        secondServer.reinstateThread("thread-1");

        assertThat(firstServer.tryStart("thread-1", "run-2")).isPresent();
    }

    @Test
    void testADeferredActionOnAnotherServerRunsOnceTheHoldingServerReleasesTheThread() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();
        AtomicBoolean actionRan = new AtomicBoolean();

        secondServer.runWhenReleased("thread-1", () -> actionRan.set(true));

        secondServer.tick();

        assertThat(actionRan).isFalse();

        run.complete();

        secondServer.tick();

        assertThat(actionRan).isTrue();
    }

    @Test
    void testAHeartbeatThatFindsAnotherServersLeaseStopsTheLocalRun() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        putLease(cacheManager, "thread-1", "another-server");

        run.heartbeatAt(Instant.EPOCH);

        inFlightAiHubRunRegistry.tick();

        assertThat(run.isTerminated()).isTrue();
        assertThat(inFlightAiHubRunRegistry.isInFlight("thread-1")).isTrue();
        assertThat(inFlightAiHubRunRegistry.tryStart("thread-1", "run-2")).isEmpty();
    }

    @Test
    void testAHeartbeatRestoresAnExpiredLeaseOfARunningTurn() {
        CacheManager cacheManager = new ConcurrentMapCacheManager();

        InFlightAiHubRunRegistry firstServer = new InFlightAiHubRunRegistry(cacheManager);
        InFlightAiHubRunRegistry secondServer = new InFlightAiHubRunRegistry(cacheManager);

        InFlightRun run = firstServer.tryStart("thread-1", "run-1")
            .orElseThrow();

        org.springframework.cache.Cache leases = cacheManager.getCache(InFlightAiHubRunRegistry.LEASES_CACHE_NAME);

        assertThat(leases).isNotNull();

        leases.evict(TenantCacheKeyUtils.getKey("thread-1"));

        run.heartbeatAt(Instant.EPOCH);

        firstServer.tick();

        assertThat(run.isTerminated()).isFalse();
        assertThat(secondServer.tryStart("thread-1", "run-2")).isEmpty();
    }

    @Test
    void testAHeartbeatNeverOverwritesALeaseAnotherServerTookWhileItRenewed() {
        InterleavingCache leases = new InterleavingCache(InFlightAiHubRunRegistry.LEASES_CACHE_NAME);

        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(cacheManagerWith(leases));

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        String key = TenantCacheKeyUtils.getKey("thread-1");

        leases.afterNextRead(() -> leases.put(key, Map.of("leaseId", "another-server")));

        run.heartbeatAt(Instant.EPOCH);

        inFlightAiHubRunRegistry.tick();

        assertThat(leases.get(key, Map.class)).isEqualTo(Map.of("leaseId", "another-server"));
        assertThat(run.isTerminated()).isFalse();

        inFlightAiHubRunRegistry.tick();

        assertThat(run.isTerminated()).isTrue();
        assertThat(leases.get(key, Map.class)).isEqualTo(Map.of("leaseId", "another-server"));
    }

    @Test
    void testReleasingALeaseNeverEvictsTheLeaseAnotherServerTookMeanwhile() {
        InterleavingCache leases = new InterleavingCache(InFlightAiHubRunRegistry.LEASES_CACHE_NAME);

        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(cacheManagerWith(leases));

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        String key = TenantCacheKeyUtils.getKey("thread-1");

        leases.afterNextRead(() -> leases.put(key, Map.of("leaseId", "another-server")));

        run.complete();

        assertThat(leases.get(key, Map.class)).isEqualTo(Map.of("leaseId", "another-server"));
    }

    @Test
    void testReleasingItsOwnLeaseEvictsIt() {
        InterleavingCache leases = new InterleavingCache(InFlightAiHubRunRegistry.LEASES_CACHE_NAME);

        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = new InFlightAiHubRunRegistry(cacheManagerWith(leases));

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.complete();

        assertThat(leases.get(TenantCacheKeyUtils.getKey("thread-1"))).isNull();
    }

    private static void putLease(CacheManager cacheManager, String threadId, String leaseId) {
        org.springframework.cache.Cache leases = cacheManager.getCache(InFlightAiHubRunRegistry.LEASES_CACHE_NAME);

        assertThat(leases).isNotNull();

        leases.put(TenantCacheKeyUtils.getKey(threadId), Map.of("leaseId", leaseId));
    }

    private static CacheManager cacheManagerWith(InterleavingCache leases) {
        return new ConcurrentMapCacheManager() {

            @Override
            protected org.springframework.cache.Cache createConcurrentMapCache(String name) {
                return leases.getName()
                    .equals(name) ? leases : super.createConcurrentMapCache(name);
            }
        };
    }

    private static InFlightAiHubRunRegistry createRegistry() {
        Cache<String, InFlightRun> caffeineCache = Caffeine.newBuilder()
            .expireAfterWrite(30, TimeUnit.MINUTES)
            .build();

        return new InFlightAiHubRunRegistry(caffeineCache);
    }

    private static TextMessageContentEvent textContent(String delta) {
        TextMessageContentEvent event = new TextMessageContentEvent();

        event.setMessageId("m-1");
        event.setDelta(delta);

        return event;
    }

    @SuppressWarnings("unchecked")
    private static Cache<String, InFlightRun> blockingFirstComputeCache(
        CountDownLatch insideComputeLatch, CountDownLatch releaseComputeLatch) {

        Cache<String, InFlightRun> cache = Caffeine.newBuilder()
            .build();
        ConcurrentMap<String, InFlightRun> map = cache.asMap();
        AtomicBoolean blocked = new AtomicBoolean();

        ConcurrentMap<String, InFlightRun> blockingMap = (ConcurrentMap<String, InFlightRun>) Proxy.newProxyInstance(
            InFlightAiHubRunRegistryTest.class.getClassLoader(), new Class<?>[] {
                ConcurrentMap.class
            }, (proxy, method, arguments) -> {
                if ("compute".equals(method.getName())) {
                    BiFunction<String, InFlightRun, InFlightRun> remapping =
                        (BiFunction<String, InFlightRun, InFlightRun>) arguments[1];

                    return map.compute((String) arguments[0], (key, value) -> {
                        InFlightRun result = remapping.apply(key, value);

                        if (blocked.compareAndSet(false, true)) {
                            insideComputeLatch.countDown();

                            awaitLatch(releaseComputeLatch);
                        }

                        return result;
                    });
                }

                return method.invoke(map, arguments);
            });

        return (Cache<String, InFlightRun>) Proxy.newProxyInstance(
            InFlightAiHubRunRegistryTest.class.getClassLoader(), new Class<?>[] {
                Cache.class
            }, (proxy, method, arguments) -> "asMap".equals(method.getName())
                ? blockingMap : method.invoke(cache, arguments));
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException exception) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(exception);
        }
    }

    private static boolean awaitBlocked(Thread thread) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);

        while (thread.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }

        return thread.getState() == Thread.State.BLOCKED;
    }

    private static Optional<Flux<BaseEvent>> attachEvents(
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, String threadId, String runId) {

        return inFlightAiHubRunRegistry.attach(threadId, runId)
            .filter(Attachment.Events.class::isInstance)
            .map(attachment -> ((Attachment.Events) attachment).events());
    }

    private static final class InterleavingCache extends ConcurrentMapCache {

        private final AtomicReference<Runnable> afterNextRead = new AtomicReference<>();

        private InterleavingCache(String name) {
            super(name, false);
        }

        @Override
        public org.springframework.cache.Cache.@Nullable ValueWrapper get(Object key) {
            org.springframework.cache.Cache.ValueWrapper valueWrapper = super.get(key);

            runAfterRead();

            return valueWrapper;
        }

        @Override
        public org.springframework.cache.Cache.@Nullable ValueWrapper putIfAbsent(Object key, @Nullable Object value) {
            org.springframework.cache.Cache.ValueWrapper valueWrapper = super.putIfAbsent(key, value);

            runAfterRead();

            return valueWrapper;
        }

        private void afterNextRead(Runnable action) {
            afterNextRead.set(action);
        }

        private void runAfterRead() {
            Runnable action = afterNextRead.getAndSet(null);

            if (action != null) {
                action.run();
            }
        }
    }
}
