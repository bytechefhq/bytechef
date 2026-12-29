/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.event.BaseEvent;
import com.bytechef.cache.CompareAndSetCaches;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache.ValueWrapper;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class InFlightAiHubRunRegistry implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(InFlightAiHubRunRegistry.class);

    public static final String CANCELLED_RUN_IDS_CACHE_NAME =
        "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.cancelledRunIds";
    public static final String LEASES_CACHE_NAME = "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.leases";
    public static final String PENDING_RUN_IDS_CACHE_NAME =
        "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.pendingRunIds";
    public static final String RETIRED_THREAD_IDS_CACHE_NAME =
        "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.retiredThreadIds";
    public static final String RUN_ERRORS_CACHE_NAME =
        "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.runErrors";
    public static final String STOPS_CACHE_NAME = "com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.stops";

    public static final Duration CANCELLED_RUN_ID_TTL = Duration.ofMinutes(2);
    public static final Duration LEASE_TTL = Duration.ofSeconds(60);
    public static final Duration DRAIN_TIMEOUT = Duration.ofMinutes(2);
    public static final Duration ENTRY_TTL = Duration.ofMinutes(30);
    public static final Duration RUN_ERROR_TTL = Duration.ofMinutes(10);

    static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(20);
    static final int REPLAY_BUFFER_LIMIT = 1000;
    static final Duration TICK_INTERVAL = Duration.ofSeconds(1);

    private static final String LEASE_ID_KEY = "leaseId";
    private static final String ERROR_CODE_KEY = "code";
    private static final String ERROR_MESSAGE_KEY = "message";
    private static final String RUN_ID_KEY = "runId";
    private static final String USER_ID_KEY = "userId";

    private final CacheManager cacheManager;
    private final Queue<PendingAction> pendingActions = new ConcurrentLinkedQueue<>();
    private final Executor releaseActionExecutor;
    private final Cache<String, InFlightRun> runs;
    private final @Nullable Disposable ticker;

    public InFlightAiHubRunRegistry() {
        this(buildDefaultCache(), Runnable::run);
    }

    public InFlightAiHubRunRegistry(Executor releaseActionExecutor) {
        this(buildDefaultCache(), releaseActionExecutor);
    }

    @Autowired
    public InFlightAiHubRunRegistry(
        CacheManager cacheManager, @Qualifier("workerExecutor") Executor releaseActionExecutor) {

        this(buildDefaultCache(), cacheManager, releaseActionExecutor, true);
    }

    InFlightAiHubRunRegistry(CacheManager cacheManager) {
        this(buildDefaultCache(), cacheManager, Runnable::run, false);
    }

    InFlightAiHubRunRegistry(Cache<String, InFlightRun> runs) {
        this(runs, Runnable::run);
    }

    InFlightAiHubRunRegistry(Cache<String, InFlightRun> runs, Executor releaseActionExecutor) {
        this(runs, new ConcurrentMapCacheManager(), releaseActionExecutor, false);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    private InFlightAiHubRunRegistry(
        Cache<String, InFlightRun> runs, CacheManager cacheManager, Executor releaseActionExecutor,
        boolean ticking) {

        this.cacheManager = cacheManager;
        this.releaseActionExecutor = releaseActionExecutor;
        this.runs = runs;
        this.ticker = ticking ? Flux.interval(TICK_INTERVAL, Schedulers.boundedElastic())
            .subscribe(sequence -> tick()) : null;
    }

    @Override
    public void destroy() {
        if (ticker != null) {
            ticker.dispose();
        }
    }

    public Optional<InFlightRun> tryStart(String threadId, @Nullable String runId) {
        return tryStart(threadId, runId, null);
    }

    public Optional<InFlightRun> tryStart(String threadId, @Nullable String runId, @Nullable Long userId) {
        AtomicBoolean started = new AtomicBoolean();
        String cancelledRunKey = runId == null ? null : tenantKey(runId);

        InFlightRun run = runs.asMap()
            .compute(tenantKey(threadId), (key, existing) -> {
                if (isRetiredKey(key) || existing != null && existing.holdsThread(Instant.now())) {
                    return existing;
                }

                String leaseId = UUID.randomUUID()
                    .toString();

                if (!acquireLease(key, leaseId, runId, userId, existing)) {
                    log.debug("tryStart for threadId={} refused: another server holds the thread", threadId);

                    return existing;
                }

                if (existing != null) {
                    existing.completeSink();
                }

                InFlightRun newRun = new InFlightRun(
                    threadId, runId, userId, key, leaseId, releaseActionExecutor, this::releaseLease);

                if (cancelledRunKey != null && consumeCancelledRunId(cancelledRunKey)) {
                    log.debug("tryStart for threadId={} runId={} matched a cancel tombstone; born terminated",
                        threadId, runId);

                    newRun.complete();
                }

                if (runId != null) {
                    getCache(PENDING_RUN_IDS_CACHE_NAME).evict(tenantKey(runId));
                }

                started.set(true);

                return newRun;
            });

        return started.get() ? Optional.of(run) : Optional.empty();
    }

    public boolean cancel(String threadId, @Nullable String runId) {
        boolean runIdSupplied = runId != null && !runId.isBlank();

        if (runIdSupplied) {
            getCache(CANCELLED_RUN_IDS_CACHE_NAME).put(tenantKey(runId), Boolean.TRUE);
            getCache(PENDING_RUN_IDS_CACHE_NAME).evict(tenantKey(runId));
        }

        String key = tenantKey(threadId);

        InFlightRun run = runs.getIfPresent(key);

        if (run == null || run.isTerminated()) {
            return requestRemoteStop(key, run, runIdSupplied ? runId : null);
        }

        if (runIdSupplied && !runId.equals(run.getRunId())) {
            log.debug(
                "Ignoring cancel for threadId={} runId={}: the registered run is runId={}", threadId, runId,
                run.getRunId());

            return false;
        }

        run.cancel();

        return true;
    }

    public Mono<Void> stopRequested(String threadId) {
        InFlightRun run = runs.getIfPresent(tenantKey(threadId));

        return run == null ? Mono.never() : run.stopRequested();
    }

    public Optional<Attachment> attach(String threadId, String runId) {
        String key = tenantKey(threadId);

        InFlightRun run = runs.getIfPresent(key);

        if (run != null && runId.equals(run.getRunId())) {
            return Optional.of(new Attachment.Events(run.asFlux()));
        }

        if (isPending(runId) || isLeasedElsewhereBy(key, run, runId)) {
            return Optional.of(new Attachment.HeldElsewhere());
        }

        ValueWrapper runError = getCache(RUN_ERRORS_CACHE_NAME).get(tenantKey(runId));

        if (runError != null && runError.get() instanceof Map<?, ?> errorMap
            && errorMap.get(ERROR_MESSAGE_KEY) instanceof String message) {

            return Optional.of(new Attachment.Failed(
                errorMap.get(ERROR_CODE_KEY) instanceof String code ? code : null, message));
        }

        return Optional.empty();
    }

    public Optional<String> fetchActiveRunId(String threadId) {
        return fetchActiveRun(threadId).map(ActiveRun::runId);
    }

    public Optional<ActiveRun> fetchActiveRun(String threadId) {
        String key = tenantKey(threadId);

        InFlightRun run = runs.getIfPresent(key);

        if (run != null && !run.isTerminated()) {
            return toActiveRun(run.getRunId(), run.getUserId());
        }

        if (!isHeldElsewhere(key, run)) {
            return Optional.empty();
        }

        ValueWrapper leaseWrapper = getCache(LEASES_CACHE_NAME).get(key);

        if (leaseWrapper == null) {
            return Optional.empty();
        }

        Object lease = leaseWrapper.get();

        ValueWrapper stop = getCache(STOPS_CACHE_NAME).get(key);

        if (stop != null && Objects.equals(stop.get(), getLeaseId(lease))) {
            return Optional.empty();
        }

        return toActiveRun(getRunId(lease), getUserId(lease));
    }

    public void markPending(String runId) {
        getCache(PENDING_RUN_IDS_CACHE_NAME).put(tenantKey(runId), Boolean.TRUE);
    }

    public void unmarkPending(String runId) {
        getCache(PENDING_RUN_IDS_CACHE_NAME).evict(tenantKey(runId));
    }

    public void recordRunError(InFlightRun run, @Nullable String code, @Nullable String message) {
        String runId = run.getRunId();

        if (runId == null) {
            return;
        }

        Map<String, String> runError = new HashMap<>();

        if (code != null) {
            runError.put(ERROR_CODE_KEY, code);
        }

        runError.put(ERROR_MESSAGE_KEY, message == null ? "" : message);

        getCache(RUN_ERRORS_CACHE_NAME).put(tenantKey(runId), runError);
    }

    public void runWhenReleased(String threadId, Runnable action) {
        runWhenReleased(tenantKey(threadId), action, Runnable::run);
    }

    public boolean retireThread(String threadId) {
        String key = tenantKey(threadId);

        getCache(RETIRED_THREAD_IDS_CACHE_NAME).put(key, Boolean.TRUE);

        AtomicReference<@Nullable InFlightRun> runReference = new AtomicReference<>();

        runs.asMap()
            .compute(key, (cacheKey, run) -> {
                if (run != null) {
                    run.discardReleaseActions();

                    runReference.set(run);
                }

                return run;
            });

        InFlightRun run = runReference.get();

        if (run == null || run.isTerminated()) {
            return requestRemoteStop(key, run, null);
        }

        run.cancel();

        return true;
    }

    public void reinstateThread(String threadId) {
        getCache(RETIRED_THREAD_IDS_CACHE_NAME).evict(tenantKey(threadId));
    }

    public boolean isRetired(String threadId) {
        return isRetiredKey(tenantKey(threadId));
    }

    public boolean isInFlight(String threadId) {
        String key = tenantKey(threadId);

        InFlightRun run = runs.getIfPresent(key);

        return run != null && run.holdsThread(Instant.now()) || isHeldElsewhere(key, run);
    }

    void tick() {
        Instant now = Instant.now();

        Map<String, InFlightRun> runMap = runs.asMap();

        for (InFlightRun run : runMap.values()) {
            try {
                tickRun(run, now);
            } catch (RuntimeException exception) {
                log.warn("Could not refresh the lease of threadId={}", run.getThreadId(), exception);
            }
        }

        try {
            pendingActions.removeIf(pendingAction -> dispatchPendingAction(pendingAction, now));
        } catch (RuntimeException exception) {
            log.warn("Could not dispatch the deferred actions", exception);
        }
    }

    private boolean acquireLease(
        String key, String leaseId, @Nullable String runId, @Nullable Long userId, @Nullable InFlightRun existing) {

        Map<String, String> lease = toLease(leaseId, runId, userId);

        ValueWrapper previous = getCache(LEASES_CACHE_NAME).putIfAbsent(key, lease);

        if (previous == null) {
            return true;
        }

        Object previousLease = previous.get();

        String previousLeaseId = getLeaseId(previousLease);

        if (previousLeaseId != null && (existing == null || !previousLeaseId.equals(existing.getLeaseId()))) {
            return false;
        }

        org.springframework.cache.Cache leases = getCache(LEASES_CACHE_NAME);

        if (previousLease != null && CompareAndSetCaches.replace(leases, key, previousLease, lease)) {
            return true;
        }

        return leases.putIfAbsent(key, lease) == null;
    }

    private boolean consumeCancelledRunId(String cancelledRunKey) {
        if (getCache(CANCELLED_RUN_IDS_CACHE_NAME).get(cancelledRunKey) == null) {
            return false;
        }

        getCache(CANCELLED_RUN_IDS_CACHE_NAME).evict(cancelledRunKey);

        return true;
    }

    private boolean dispatchPendingAction(PendingAction pendingAction, Instant now) {
        if (isRetiredKey(pendingAction.key())) {
            log.debug("Dropped a deferred action of a retired thread");

            return true;
        }

        if (now.isAfter(pendingAction.deadline())) {
            log.warn("Dropped a deferred action: another server held the thread past {}", ENTRY_TTL);

            return true;
        }

        if (isHeldElsewhere(pendingAction.key(), runs.getIfPresent(pendingAction.key()))) {
            return false;
        }

        runWhenReleased(pendingAction.key(), pendingAction.action(), releaseActionExecutor);

        return true;
    }

    private org.springframework.cache.Cache getCache(String name) {
        return Objects.requireNonNull(cacheManager.getCache(name), name);
    }

    private boolean isHeldElsewhere(String key, @Nullable InFlightRun localRun) {
        ValueWrapper lease = getCache(LEASES_CACHE_NAME).get(key);

        if (lease == null) {
            return false;
        }

        String leaseId = getLeaseId(lease.get());

        return leaseId != null && (localRun == null || !leaseId.equals(localRun.getLeaseId()));
    }

    private boolean isLeasedElsewhereBy(String key, @Nullable InFlightRun localRun, String runId) {
        if (!isHeldElsewhere(key, localRun)) {
            return false;
        }

        ValueWrapper lease = getCache(LEASES_CACHE_NAME).get(key);

        return lease != null && runId.equals(getRunId(lease.get()));
    }

    private boolean isPending(String runId) {
        return getCache(PENDING_RUN_IDS_CACHE_NAME).get(tenantKey(runId)) != null;
    }

    private boolean isRetiredKey(String key) {
        return getCache(RETIRED_THREAD_IDS_CACHE_NAME).get(key) != null;
    }

    private void releaseLease(InFlightRun run) {
        if (!run.markLeaseReleased()) {
            return;
        }

        String leaseId = run.getLeaseId();
        String key = run.getKey();

        org.springframework.cache.Cache leases = getCache(LEASES_CACHE_NAME);

        ValueWrapper lease = leases.get(key);

        if (lease != null) {
            Object currentLease = lease.get();

            if (currentLease != null && leaseId.equals(getLeaseId(currentLease))) {
                CompareAndSetCaches.evict(leases, key, currentLease);
            }
        }

        CompareAndSetCaches.evict(getCache(STOPS_CACHE_NAME), key, leaseId);
    }

    private boolean requestRemoteStop(String key, @Nullable InFlightRun localRun, @Nullable String runId) {
        ValueWrapper leaseWrapper = getCache(LEASES_CACHE_NAME).get(key);

        if (leaseWrapper == null) {
            return false;
        }

        Object lease = leaseWrapper.get();

        String leaseId = getLeaseId(lease);

        if (leaseId == null || localRun != null && leaseId.equals(localRun.getLeaseId())) {
            return false;
        }

        if (runId != null && !runId.equals(getRunId(lease))) {
            log.debug("Ignoring a remote cancel for runId={}: another run holds the thread", runId);

            return false;
        }

        getCache(STOPS_CACHE_NAME).put(key, leaseId);

        return true;
    }

    private void runWhenReleased(String key, Runnable action, Executor immediateExecutor) {
        InFlightRun run = runs.getIfPresent(key);

        DeferResult deferResult = run == null
            ? DeferResult.NOT_HELD : run.deferUntilReleased(action, () -> isRetiredKey(key));

        if (deferResult == DeferResult.QUEUED) {
            return;
        }

        if (deferResult == DeferResult.REFUSED || isRetiredKey(key)) {
            log.debug("Refused a deferred action for a retired thread");

            return;
        }

        if (isHeldElsewhere(key, run)) {
            pendingActions.add(new PendingAction(key, action, Instant.now()
                .plus(ENTRY_TTL)));

            return;
        }

        immediateExecutor.execute(action);
    }

    private void tickRun(InFlightRun run, Instant now) {
        if (run.isLeaseReleased()) {
            return;
        }

        if (!run.holdsThread(now)) {
            releaseLease(run);

            return;
        }

        String leaseId = run.getLeaseId();
        String key = run.getKey();

        if (!run.isTerminated()) {
            org.springframework.cache.Cache stops = getCache(STOPS_CACHE_NAME);

            ValueWrapper stop = stops.get(key);

            if (stop != null && leaseId.equals(stop.get())) {
                CompareAndSetCaches.evict(stops, key, leaseId);

                run.cancel();
            }
        }

        if (!run.isHeartbeatDue(now)) {
            return;
        }

        LeaseRenewal leaseRenewal = renewLease(key, leaseId, run.getRunId(), run.getUserId());

        if (leaseRenewal == LeaseRenewal.LOST) {
            log.warn("threadId={} lost its lease to another server; stopping its run", run.getThreadId());

            run.cancel();

            run.markLeaseReleased();

            return;
        }

        if (leaseRenewal == LeaseRenewal.RENEWED) {
            run.heartbeatAt(now);
        }
    }

    private LeaseRenewal renewLease(
        String key, String leaseId, @Nullable String runId, @Nullable Long userId) {

        org.springframework.cache.Cache leases = getCache(LEASES_CACHE_NAME);

        Map<String, String> lease = toLease(leaseId, runId, userId);

        ValueWrapper previous = leases.putIfAbsent(key, lease);

        if (previous == null) {
            return LeaseRenewal.RENEWED;
        }

        Object previousLease = previous.get();

        String previousLeaseId = getLeaseId(previousLease);

        if (previousLeaseId != null && !previousLeaseId.equals(leaseId)) {
            return LeaseRenewal.LOST;
        }

        if (previousLease != null && CompareAndSetCaches.replace(leases, key, previousLease, lease)) {
            return LeaseRenewal.RENEWED;
        }

        return LeaseRenewal.RETRY;
    }

    private static Cache<String, InFlightRun> buildDefaultCache() {
        return Caffeine.newBuilder()
            .expireAfterWrite(ENTRY_TTL.toMinutes(), TimeUnit.MINUTES)
            .build();
    }

    private static @Nullable String getLeaseId(@Nullable Object lease) {
        return lease instanceof Map<?, ?> map && map.get(LEASE_ID_KEY) instanceof String leaseId ? leaseId : null;
    }

    private static @Nullable String getRunId(@Nullable Object lease) {
        return lease instanceof Map<?, ?> map && map.get(RUN_ID_KEY) instanceof String runId ? runId : null;
    }

    private static @Nullable Long getUserId(@Nullable Object lease) {
        return lease instanceof Map<?, ?> map && map.get(USER_ID_KEY) instanceof String userId
            ? Long.valueOf(userId) : null;
    }

    private static String tenantKey(String id) {
        return TenantCacheKeyUtils.getKey(id);
    }

    private static Optional<ActiveRun> toActiveRun(@Nullable String runId, @Nullable Long userId) {
        return runId == null ? Optional.empty() : Optional.of(new ActiveRun(runId, userId));
    }

    private static Map<String, String> toLease(String leaseId, @Nullable String runId, @Nullable Long userId) {
        Map<String, String> lease = new HashMap<>();

        lease.put(LEASE_ID_KEY, leaseId);

        if (runId != null) {
            lease.put(RUN_ID_KEY, runId);
        }

        if (userId != null) {
            lease.put(USER_ID_KEY, String.valueOf(userId));
        }

        return lease;
    }

    private enum LeaseRenewal {

        LOST, RENEWED, RETRY
    }

    public record ActiveRun(String runId, @Nullable Long userId) {
    }

    public sealed interface Attachment {

        record Events(Flux<BaseEvent> events) implements Attachment {
        }

        record Failed(@Nullable String code, String message) implements Attachment {
        }

        record HeldElsewhere() implements Attachment {
        }
    }

    enum DeferResult {

        NOT_HELD, QUEUED, REFUSED
    }

    private record PendingAction(String key, Runnable action, Instant deadline) {
    }

    public static final class InFlightRun {

        private final String threadId;
        private final @Nullable String runId;
        private final @Nullable Long userId;
        private final String key;
        private final String leaseId;
        private final Instant startedAt;
        private final Sinks.Many<BaseEvent> sink;
        private final Sinks.Empty<Void> stopSink = Sinks.empty();
        private final List<Runnable> releaseActions = new ArrayList<>();
        private final Executor releaseActionExecutor;
        private final Consumer<InFlightRun> releaseLease;
        private final AtomicBoolean leaseReleased = new AtomicBoolean();
        private volatile boolean agentStopped;
        private volatile @Nullable Instant cancelledAt;
        private volatile Instant heartbeatAt;
        private volatile boolean terminated;

        InFlightRun(
            String threadId, @Nullable String runId, @Nullable Long userId, String key, String leaseId,
            Executor releaseActionExecutor, Consumer<InFlightRun> releaseLease) {

            this.leaseId = leaseId;
            this.key = key;
            this.releaseActionExecutor = releaseActionExecutor;
            this.releaseLease = releaseLease;
            this.threadId = threadId;
            this.runId = runId;
            this.userId = userId;
            this.startedAt = Instant.now();
            this.heartbeatAt = startedAt;
            this.sink = Sinks.many()
                .replay()
                .limit(REPLAY_BUFFER_LIMIT);
        }

        public String getThreadId() {
            return threadId;
        }

        public @Nullable String getRunId() {
            return runId;
        }

        public @Nullable Long getUserId() {
            return userId;
        }

        public Instant getStartedAt() {
            return startedAt;
        }

        public boolean isTerminated() {
            return terminated;
        }

        void emit(BaseEvent event) {
            Sinks.EmitResult result = sink.tryEmitNext(event);

            if (result.isFailure()) {
                log.debug("Failed to emit event for threadId={} runId={}: {}", threadId, runId, result);
            }
        }

        boolean holdsThread(Instant now) {
            if (agentStopped || leaseReleased.get()) {
                return false;
            }

            Instant runCancelledAt = cancelledAt;

            return runCancelledAt == null || now.isBefore(runCancelledAt.plus(DRAIN_TIMEOUT));
        }

        public void complete() {
            agentStopped = true;
            terminated = true;

            completeSink();

            releaseLease.accept(this);

            runReleaseActions();
        }

        void fail(Throwable error) {
            agentStopped = true;
            terminated = true;

            sink.tryEmitError(error);

            releaseLease.accept(this);

            runReleaseActions();
        }

        String getLeaseId() {
            return leaseId;
        }

        String getKey() {
            return key;
        }

        boolean isLeaseReleased() {
            return leaseReleased.get();
        }

        boolean isHeartbeatDue(Instant now) {
            return !now.isBefore(heartbeatAt.plus(HEARTBEAT_INTERVAL));
        }

        void heartbeatAt(Instant now) {
            heartbeatAt = now;
        }

        boolean markLeaseReleased() {
            return leaseReleased.compareAndSet(false, true);
        }

        DeferResult deferUntilReleased(Runnable action, BooleanSupplier retired) {
            synchronized (releaseActions) {
                if (retired.getAsBoolean()) {
                    return DeferResult.REFUSED;
                }

                if (!holdsThread(Instant.now())) {
                    return DeferResult.NOT_HELD;
                }

                releaseActions.add(action);

                return DeferResult.QUEUED;
            }
        }

        private void runReleaseActions() {
            List<Runnable> actions;

            synchronized (releaseActions) {
                actions = List.copyOf(releaseActions);

                releaseActions.clear();
            }

            for (Runnable action : actions) {
                try {
                    releaseActionExecutor.execute(() -> runReleaseAction(action));
                } catch (RuntimeException exception) {
                    log.warn("A deferred action for threadId={} could not be scheduled", threadId, exception);
                }
            }
        }

        private void runReleaseAction(Runnable action) {
            try {
                action.run();
            } catch (RuntimeException exception) {
                log.warn("A deferred action for threadId={} failed", threadId, exception);
            }
        }

        void discardReleaseActions() {
            synchronized (releaseActions) {
                releaseActions.clear();
            }
        }

        void cancel() {
            cancelledAt = Instant.now();
            terminated = true;

            completeSink();

            stopSink.tryEmitEmpty();
        }

        Mono<Void> stopRequested() {
            return stopSink.asMono();
        }

        Flux<BaseEvent> asFlux() {
            return sink.asFlux();
        }

        private void completeSink() {
            sink.tryEmitComplete();
        }
    }
}
