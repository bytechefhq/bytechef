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
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class InFlightAiHubRunRegistryTest {

    @Test
    void testReleaseActionsRunOnTheReleaseExecutorNotOnTheReleasingThread() {
        List<Runnable> scheduledActions = new ArrayList<>();
        InFlightAiHubRunRegistry registry = new InFlightAiHubRunRegistry(scheduledActions::add);
        List<String> ranActions = new ArrayList<>();

        InFlightRun run = registry.tryStart("thread-held", "run-1")
            .orElseThrow();

        registry.runWhenReleased("thread-held", () -> ranActions.add("held"));

        run.complete();

        assertThat(ranActions).isEmpty();
        assertThat(scheduledActions).hasSize(1);

        scheduledActions.getFirst()
            .run();

        assertThat(ranActions).containsExactly("held");
    }

    @Test
    void testDiscardedReleaseActionsNeverRun() {
        InFlightAiHubRunRegistry registry = new InFlightAiHubRunRegistry();
        List<String> ranActions = new ArrayList<>();

        InFlightRun run = registry.tryStart("thread-held", "run-1")
            .orElseThrow();

        registry.runWhenReleased("thread-held", () -> ranActions.add("held"));
        registry.discardReleaseActions("thread-held");

        run.complete();

        assertThat(ranActions).isEmpty();
    }

    @Test
    void testRunWhenReleasedRunsAtOnceForAFreeThreadAndOtherwiseWhenTheHoldingRunEnds() {
        InFlightAiHubRunRegistry registry = new InFlightAiHubRunRegistry();
        List<String> ranActions = new ArrayList<>();

        registry.runWhenReleased("thread-free", () -> ranActions.add("free"));

        assertThat(ranActions).containsExactly("free");

        InFlightRun run = registry.tryStart("thread-held", "run-1")
            .orElseThrow();

        registry.runWhenReleased("thread-held", () -> ranActions.add("held"));

        assertThat(ranActions).containsExactly("free");

        run.complete();

        assertThat(ranActions).containsExactly("free", "held");
    }

    @Test
    void testAttachAfterFirstEventReplaysHistoryThenReceivesLiveTail() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.emit(new RunStartedEvent());
        run.emit(textContent("hel"));

        Flux<BaseEvent> attached = registry.attach("thread-1")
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
        InFlightAiHubRunRegistry registry = newRegistry();

        Optional<InFlightRun> first = registry.tryStart("thread-1", "run-1");
        Optional<InFlightRun> second = registry.tryStart("thread-1", "run-2");

        assertThat(first).isPresent();
        assertThat(second).isEmpty();
        assertThat(registry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testTryStartOnAnotherThreadIsIndependent() {
        InFlightAiHubRunRegistry registry = newRegistry();

        registry.tryStart("thread-1", "run-1");

        assertThat(registry.tryStart("thread-2", "run-2")).isPresent();
    }

    @Test
    void testTryStartReplacesATerminatedEntrySoTheNewBufferStartsEmpty() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun first = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        first.emit(textContent("stale"));
        first.complete();

        InFlightRun second = registry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(second).isNotSameAs(first);
        assertThat(second.getRunId()).isEqualTo("run-2");

        second.emit(textContent("fresh"));

        List<BaseEvent> replayed = new ArrayList<>();

        registry.attach("thread-1")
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
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(registry.isInFlight("thread-1")).isTrue();

        run.complete();

        assertThat(registry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testAttachReturnsEmptyWhenNoRunRegistered() {
        InFlightAiHubRunRegistry registry = newRegistry();

        Optional<Flux<BaseEvent>> attached = registry.attach("ghost-thread");

        assertThat(attached).isEmpty();
    }

    @Test
    void testCompletePropagatesTerminalSignalToActiveSubscribers() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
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
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        IllegalStateException failure = new IllegalStateException("boom");

        StepVerifier.create(run.asFlux())
            .then(() -> run.fail(failure))
            .verifyErrorMatches(throwable -> throwable == failure);

        assertThat(registry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testCancelMarksRunTerminatedAndCompletesSubscribers() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        StepVerifier.create(run.asFlux())
            .then(() -> {
                run.emit(textContent("partial"));

                assertThat(registry.cancel("thread-1")).isTrue();
            })
            .assertNext(event -> assertThat(((TextMessageContentEvent) event).getDelta()).isEqualTo("partial"))
            .verifyComplete();
    }

    @Test
    void testACancelledRunHoldsTheThreadUntilItsAgentStops() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        registry.cancel("thread-1");

        assertThat(registry.isInFlight("thread-1")).isTrue();
        assertThat(registry.tryStart("thread-1", "run-2")).isEmpty();

        run.complete();

        assertThat(registry.isInFlight("thread-1")).isFalse();
        assertThat(registry.tryStart("thread-1", "run-2")).isPresent();
    }

    @Test
    void testACancelledRunWhoseAgentNeverStopsReleasesTheThreadAfterTheDrainTimeout() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        registry.cancel("thread-1");

        assertThat(run.holdsThread(Instant.now()
            .plus(InFlightAiHubRunRegistry.DRAIN_TIMEOUT)
            .plusSeconds(1))).isFalse();
    }

    @Test
    void testCancelSignalsTheStopOfTheRunsAgent() {
        InFlightAiHubRunRegistry registry = newRegistry();

        registry.tryStart("thread-1", "run-1");

        StepVerifier.create(registry.stopRequested("thread-1"))
            .then(() -> registry.cancel("thread-1"))
            .verifyComplete();
    }

    @Test
    void testStopIsNeverRequestedForAThreadWithNoRun() {
        StepVerifier.create(newRegistry().stopRequested("ghost-thread"))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(50))
            .thenCancel()
            .verify();
    }

    @Test
    void testCancelBeforeTryStartTombstonesRunIdSoTheRaceLosingRunIsBornTerminated() {
        InFlightAiHubRunRegistry registry = newRegistry();

        assertThat(registry.cancel("thread-1", "run-1")).isFalse();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(run.isTerminated()).isTrue();
        assertThat(registry.isInFlight("thread-1")).isFalse();
    }

    @Test
    void testCancelTombstoneIsRunIdScopedSoADeliberateNewTurnStillStarts() {
        InFlightAiHubRunRegistry registry = newRegistry();

        registry.cancel("thread-1", "run-1");

        InFlightRun run = registry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(run.isTerminated()).isFalse();
        assertThat(registry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testCancelWithRunIdStillTerminatesAnAlreadyRegisteredRun() {
        InFlightAiHubRunRegistry registry = newRegistry();

        registry.tryStart("thread-1", "run-1");

        assertThat(registry.cancel("thread-1", "run-1")).isTrue();
        assertThat(registry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testAThreadIdOfAnotherTenantNeitherAttachesToNorBlocksItsRun() {
        InFlightAiHubRunRegistry registry = new InFlightAiHubRunRegistry();

        Optional<InFlightRun> tenantRun = TenantContext.callWithTenantId(
            "tenant_a", () -> registry.tryStart("thread-1", "run-1"));

        assertThat(tenantRun).isPresent();

        TenantContext.runWithTenantId("tenant_b", () -> {
            assertThat(registry.attach("thread-1")).isEmpty();
            assertThat(registry.isInFlight("thread-1")).isFalse();
            assertThat(registry.cancel("thread-1")).isFalse();
            assertThat(registry.tryStart("thread-1", "run-2")).isPresent();
        });

        assertThat(tenantRun.get()
            .isTerminated()).isFalse();
        assertThat(TenantContext.callWithTenantId("tenant_a", () -> registry.isInFlight("thread-1"))).isTrue();
    }

    @Test
    void testADelayedCancelOfAFinishedRunDoesNotCancelTheThreadsNextRun() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun firstRun = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        firstRun.complete();

        InFlightRun nextRun = registry.tryStart("thread-1", "run-2")
            .orElseThrow();

        assertThat(registry.cancel("thread-1", "run-1")).isFalse();
        assertThat(nextRun.isTerminated()).isFalse();
        assertThat(registry.isInFlight("thread-1")).isTrue();
    }

    @Test
    void testCancelWithoutRunIdCancelsTheRegisteredRunWhateverItsId() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        assertThat(registry.cancel("thread-1", null)).isTrue();
        assertThat(run.isTerminated()).isTrue();
    }

    @Test
    void testCancelReturnsFalseForUnknownOrAlreadyTerminatedRun() {
        InFlightAiHubRunRegistry registry = newRegistry();

        assertThat(registry.cancel("unknown-thread")).isFalse();

        InFlightRun run = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.complete();

        assertThat(registry.cancel("thread-1")).isFalse();
    }

    @Test
    void testEventsOfACancelledRunDoNotReachTheNextRunOnTheSameThread() {
        InFlightAiHubRunRegistry registry = newRegistry();

        InFlightRun cancelledRun = registry.tryStart("thread-1", "run-1")
            .orElseThrow();

        registry.cancel("thread-1");

        cancelledRun.complete();

        InFlightRun nextRun = registry.tryStart("thread-1", "run-2")
            .orElseThrow();

        cancelledRun.emit(textContent("late"));
        nextRun.emit(textContent("current"));

        List<BaseEvent> replayed = new ArrayList<>();

        registry.attach("thread-1")
            .orElseThrow()
            .take(Duration.ofMillis(100))
            .doOnNext(replayed::add)
            .blockLast(Duration.ofMillis(200));

        assertThat(replayed)
            .extracting(event -> ((TextMessageContentEvent) event).getDelta())
            .containsExactly("current");
    }

    private static InFlightAiHubRunRegistry newRegistry() {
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
}
