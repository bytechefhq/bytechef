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
    void testAttachAfterFirstEventReplaysHistoryThenReceivesLiveTail() {
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry = createRegistry();

        InFlightRun run = inFlightAiHubRunRegistry.tryStart("thread-1", "run-1")
            .orElseThrow();

        run.emit(new RunStartedEvent());
        run.emit(textContent("hel"));

        Flux<BaseEvent> attached = inFlightAiHubRunRegistry.attach("thread-1")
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

        inFlightAiHubRunRegistry.attach("thread-1")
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

        Optional<Flux<BaseEvent>> attached = inFlightAiHubRunRegistry.attach("ghost-thread");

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
            assertThat(inFlightAiHubRunRegistry.attach("thread-1")).isEmpty();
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

        inFlightAiHubRunRegistry.attach("thread-1")
            .orElseThrow()
            .take(Duration.ofMillis(100))
            .doOnNext(replayed::add)
            .blockLast(Duration.ofMillis(200));

        assertThat(replayed)
            .extracting(event -> ((TextMessageContentEvent) event).getDelta())
            .containsExactly("current");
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
}
