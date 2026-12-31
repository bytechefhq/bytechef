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

package com.bytechef.platform.webhook.executor;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.ai.constant.AiAgentSseEventType;
import com.bytechef.platform.component.util.StreamJobUtils;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.event.SseStreamEvent;
import com.bytechef.platform.webhook.executor.StreamedRunWaitDetector.WaitState;
import com.bytechef.platform.webhook.message.route.SseStreamMessageRoute;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Scheduler;
import com.github.benmanes.caffeine.cache.Ticker;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Routes a job's SSE stream events to the SSE connections registered for the job. A registration made with
 * {@link #register(long, SseStreamBridge)} receives events right away and ends when the job completes, fails, stops
 * ({@code STOPPED}) or is refused ({@code PAYMENT_REQUIRED}, which reaches the bridge as
 * {@link SseStreamBridge#onError(Throwable)}, as a failure does, since the job never ran). A {@code STOPPED} status
 * reaches the bridge as {@link SseStreamBridge#onSuspend()} unless the event marks it as not suspended, in which case
 * it reaches the bridge as {@link SseStreamBridge#onComplete()}.
 *
 * <p>
 * A registration for a resumed job, made with {@link #registerForResume(long, SseStreamBridge)}, stays pending so it
 * does not receive events left over from the run before the suspend. It is activated right away when this registry has
 * already seen the job suspend (remembered for 30 minutes); otherwise when the resumed task starts, when the job
 * suspends, stops, completes or fails, or two minutes after the job's first pending registration, by which time any
 * leftover events have been delivered. When the resumed job is a called workflow of a streamed run, its events activate
 * the registration, which then receives the events of the streamed run. Such a registration also ends, with
 * {@link SseStreamBridge#onSuspend()}, when two checks in a row find that the streamed run and the workflows it called
 * only wait for people: a request that was sent before the registration brings no event of its own.
 *
 * <p>
 * Job ids are only unique within a tenant, so registrations are keyed by the tenant current at registration time and
 * events are routed by the tenant carried in their metadata.
 *
 * @author Ivica Cardic
 */
public class SseStreamBridgeRegistry {

    private static final Logger log = LoggerFactory.getLogger(SseStreamBridgeRegistry.class);

    private static final Duration PENDING_REGISTRATION_TIMEOUT = Duration.ofMinutes(2);
    private static final int UNDELIVERED_QUESTION_MAX_ATTEMPTS = 30;
    private static final Duration UNDELIVERED_QUESTION_RETRY_DELAY = Duration.ofSeconds(2);
    private static final Duration WAIT_CHECK_DELAY = Duration.ofSeconds(2);
    private static final int WAIT_CHECKS_BEFORE_END = 2;

    private final Cache<JobKey, CopyOnWriteArrayList<SseStreamBridge>> bridges = Caffeine.newBuilder()
        .expireAfterAccess(30, TimeUnit.MINUTES)
        .build();

    private final Cache<JobKey, CompletableFuture<Void>> completionFutures = Caffeine.newBuilder()
        .expireAfterAccess(30, TimeUnit.MINUTES)
        .build();

    private final Cache<String, Boolean> deliveredQuestionJobResumeIds = Caffeine.newBuilder()
        .expireAfterWrite(30, TimeUnit.MINUTES)
        .maximumSize(10_000)
        .build();

    private final Executor executor;
    private final @Nullable JobResumeFacade jobResumeFacade;
    private final @Nullable JobService jobService;
    private final @Nullable MessageBroker messageBroker;
    private final Cache<JobKey, List<PendingRegistration>> pendingRegistrations;
    private final @Nullable StreamedRunWaitDetector streamedRunWaitDetector;
    private final Duration undeliveredQuestionRetryDelay;
    private final Duration waitCheckDelay;

    private final Cache<JobKey, Boolean> stoppedJobKeys = Caffeine.newBuilder()
        .expireAfterWrite(30, TimeUnit.MINUTES)
        .maximumSize(10_000)
        .build();

    public SseStreamBridgeRegistry() {
        this(null, null, null, null);
    }

    @SuppressFBWarnings("EI")
    public SseStreamBridgeRegistry(
        @Nullable JobResumeFacade jobResumeFacade, @Nullable JobService jobService,
        @Nullable MessageBroker messageBroker, @Nullable TaskExecutionService taskExecutionService) {

        this(jobResumeFacade, jobService, messageBroker, taskExecutionService, WAIT_CHECK_DELAY);
    }

    SseStreamBridgeRegistry(
        @Nullable JobResumeFacade jobResumeFacade, @Nullable JobService jobService,
        @Nullable MessageBroker messageBroker, @Nullable TaskExecutionService taskExecutionService,
        Duration waitCheckDelay) {

        this(
            PENDING_REGISTRATION_TIMEOUT, Ticker.systemTicker(), ForkJoinPool.commonPool(), jobResumeFacade,
            jobService, messageBroker, UNDELIVERED_QUESTION_RETRY_DELAY, taskExecutionService, waitCheckDelay);
    }

    SseStreamBridgeRegistry(Duration pendingRegistrationTimeout, Ticker ticker, Executor executor) {
        this(pendingRegistrationTimeout, ticker, executor, null, null, null, UNDELIVERED_QUESTION_RETRY_DELAY);
    }

    SseStreamBridgeRegistry(
        Duration pendingRegistrationTimeout, Ticker ticker, Executor executor,
        @Nullable JobResumeFacade jobResumeFacade, @Nullable JobService jobService,
        @Nullable MessageBroker messageBroker, Duration undeliveredQuestionRetryDelay) {

        this(
            pendingRegistrationTimeout, ticker, executor, jobResumeFacade, jobService, messageBroker,
            undeliveredQuestionRetryDelay, null, WAIT_CHECK_DELAY);
    }

    private SseStreamBridgeRegistry(
        Duration pendingRegistrationTimeout, Ticker ticker, Executor executor,
        @Nullable JobResumeFacade jobResumeFacade, @Nullable JobService jobService,
        @Nullable MessageBroker messageBroker, Duration undeliveredQuestionRetryDelay,
        @Nullable TaskExecutionService taskExecutionService, Duration waitCheckDelay) {

        this.executor = executor;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
        this.messageBroker = messageBroker;
        this.streamedRunWaitDetector = jobService == null || taskExecutionService == null
            ? null : new StreamedRunWaitDetector(jobService, taskExecutionService);
        this.undeliveredQuestionRetryDelay = undeliveredQuestionRetryDelay;
        this.waitCheckDelay = waitCheckDelay;

        pendingRegistrations = Caffeine.newBuilder()
            .expireAfterWrite(pendingRegistrationTimeout)
            .executor(executor)
            .scheduler(Scheduler.systemScheduler())
            .ticker(ticker)
            .<JobKey, List<PendingRegistration>>removalListener((jobKey, jobPendingRegistrations, removalCause) -> {
                if (removalCause.wasEvicted() && jobPendingRegistrations != null) {
                    for (PendingRegistration pendingRegistration : jobPendingRegistrations) {
                        pendingRegistration.activate();
                    }
                }
            })
            .build();
    }

    public void onSseStreamEvent(SseStreamEvent sseStreamEvent) {
        JobKey jobKey = JobKey.of(sseStreamEvent);
        long jobId = jobKey.jobId();

        String eventType = sseStreamEvent.getEventType();

        if (SseStreamEvent.EVENT_TYPE_TASK_STARTED.equals(eventType)) {
            activatePendingRegistrations(jobKey);

            return;
        }

        if (SseStreamEvent.EVENT_TYPE_JOB_STATUS.equals(eventType)) {
            handleJobStatus(jobKey, sseStreamEvent);

            return;
        }

        if (SseStreamEvent.EVENT_TYPE_QUESTION_DELIVERED.equals(eventType)) {
            if (sseStreamEvent.getPayload() instanceof String jobResumeId) {
                deliveredQuestionJobResumeIds.put(jobResumeId, Boolean.TRUE);
            }

            return;
        }

        CopyOnWriteArrayList<SseStreamBridge> sseStreamBridges = bridges.getIfPresent(jobKey);

        if (sseStreamBridges == null || sseStreamBridges.isEmpty()) {
            if (isAskUserQuestionEvent(sseStreamEvent.getPayload())) {
                log.warn(
                    "The '{}' event of job {} was dropped because no SSE connection is registered for the job",
                    AiAgentSseEventType.ASK_USER_QUESTION, jobId);

                resumeWithoutAnswer(jobKey, sseStreamEvent.getPayload());
            }

            return;
        }

        switch (eventType) {
            case SseStreamEvent.EVENT_TYPE_DATA -> {
                boolean delivered = false;

                for (SseStreamBridge sseStreamBridge : sseStreamBridges) {
                    try {
                        sseStreamBridge.onEvent(sseStreamEvent.getPayload());

                        delivered = true;
                    } catch (Exception exception) {
                        if (log.isTraceEnabled()) {
                            log.trace(exception.getMessage(), exception);
                        }
                    }
                }

                if (isAskUserQuestionEvent(sseStreamEvent.getPayload())) {
                    if (delivered) {
                        publishQuestionDelivered(jobKey, sseStreamEvent.getPayload());
                    } else {
                        log.warn(
                            "The '{}' event of job {} was not delivered to any SSE connection of the job",
                            AiAgentSseEventType.ASK_USER_QUESTION, jobId);

                        resumeWithoutAnswer(jobKey, sseStreamEvent.getPayload());
                    }
                }
            }

            case SseStreamEvent.EVENT_TYPE_COMPLETE -> {
                for (SseStreamBridge sseStreamBridge : sseStreamBridges) {
                    try {
                        sseStreamBridge.onComplete();
                    } catch (Exception exception) {
                        if (log.isTraceEnabled()) {
                            log.trace(exception.getMessage(), exception);
                        }
                    }
                }
            }

            case SseStreamEvent.EVENT_TYPE_ERROR -> {
                Object payload = sseStreamEvent.getPayload();

                String errorMessage = payload != null ? payload.toString() : "Unknown error";

                for (SseStreamBridge sseStreamBridge : sseStreamBridges) {
                    try {
                        sseStreamBridge.onError(new RuntimeException(errorMessage));
                    } catch (Exception exception) {
                        if (log.isTraceEnabled()) {
                            log.trace(exception.getMessage(), exception);
                        }
                    }
                }
            }

            default -> {
                if (log.isDebugEnabled()) {
                    log.debug("Unknown SSE stream event type: {}", eventType);
                }
            }
        }
    }

    public Registration register(long jobId, SseStreamBridge sseStreamBridge) {
        return register(JobKey.current(jobId), sseStreamBridge);
    }

    private Registration register(JobKey jobKey, SseStreamBridge sseStreamBridge) {
        CopyOnWriteArrayList<SseStreamBridge> sseStreamBridges = bridges.get(
            jobKey, key -> new CopyOnWriteArrayList<>());

        sseStreamBridges.add(sseStreamBridge);

        CompletableFuture<Void> completionFuture = completionFutures.get(jobKey, key -> new CompletableFuture<>());

        AutoCloseable handle = () -> {
            CopyOnWriteArrayList<SseStreamBridge> currentBridges = bridges.getIfPresent(jobKey);

            if (currentBridges != null) {
                currentBridges.remove(sseStreamBridge);
            }
        };

        return new Registration(handle, completionFuture);
    }

    public Registration registerForResume(long jobId, SseStreamBridge sseStreamBridge) {
        return registerForResume(
            JobKey.current(jobId), JobKey.current(getStreamJobId(jobId)), sseStreamBridge);
    }

    private synchronized Registration registerForResume(
        JobKey jobKey, JobKey streamJobKey, SseStreamBridge sseStreamBridge) {

        PendingRegistration pendingRegistration = new PendingRegistration(streamJobKey, sseStreamBridge);

        boolean stopped = stoppedJobKeys.getIfPresent(jobKey) != null;

        stoppedJobKeys.invalidate(streamJobKey);

        if (stopped) {
            stoppedJobKeys.invalidate(jobKey);

            pendingRegistration.activate();
        } else {
            List<PendingRegistration> jobPendingRegistrations = pendingRegistrations.get(
                jobKey, key -> new CopyOnWriteArrayList<>());

            jobPendingRegistrations.add(pendingRegistration);
        }

        endWhenOnlyWaitingForPeople(streamJobKey, pendingRegistration, 0);

        return new Registration(pendingRegistration::close, pendingRegistration.completion);
    }

    private void endWhenOnlyWaitingForPeople(
        JobKey streamJobKey, PendingRegistration pendingRegistration, int previousWaitChecks) {

        if (streamedRunWaitDetector == null) {
            return;
        }

        Executor delayedExecutor = CompletableFuture.delayedExecutor(
            waitCheckDelay.toMillis(), TimeUnit.MILLISECONDS, executor);

        delayedExecutor.execute(() -> TenantContext.runWithTenantId(streamJobKey.tenantId(), () -> {
            if (pendingRegistration.isEnded()) {
                return;
            }

            WaitState waitState = getWaitState(streamJobKey.jobId());

            if (waitState == WaitState.NOBODY) {
                return;
            }

            int waitChecks = waitState == WaitState.ONLY_PEOPLE ? previousWaitChecks + 1 : 0;

            if (waitChecks < WAIT_CHECKS_BEFORE_END) {
                endWhenOnlyWaitingForPeople(streamJobKey, pendingRegistration, waitChecks);
            } else {
                pendingRegistration.suspend();
            }
        }));
    }

    private WaitState getWaitState(long streamJobId) {
        try {
            return Objects.requireNonNull(streamedRunWaitDetector)
                .getWaitState(streamJobId);
        } catch (RuntimeException exception) {
            log.warn("Failed to check whether the streamed run {} only waits for people", streamJobId, exception);

            return WaitState.ALSO_PEOPLE;
        }
    }

    private long getStreamJobId(long jobId) {
        if (jobService == null) {
            return jobId;
        }

        try {
            return jobService.fetchJob(jobId)
                .flatMap(job -> StreamJobUtils.fetchStreamJobId(jobId, job.getMetadata()))
                .orElse(jobId);
        } catch (RuntimeException exception) {
            log.warn("Failed to look up the streamed run of job {}", jobId, exception);

            return jobId;
        }
    }

    void cleanUp() {
        pendingRegistrations.cleanUp();
    }

    private synchronized void activatePendingRegistrations(JobKey jobKey) {
        stoppedJobKeys.invalidate(jobKey);

        List<PendingRegistration> jobPendingRegistrations = pendingRegistrations.getIfPresent(jobKey);

        if (jobPendingRegistrations == null) {
            return;
        }

        pendingRegistrations.invalidate(jobKey);

        for (PendingRegistration pendingRegistration : jobPendingRegistrations) {
            pendingRegistration.activate();
        }
    }

    private void handleJobStatus(JobKey jobKey, SseStreamEvent sseStreamEvent) {
        Object payload = sseStreamEvent.getPayload();
        String status = payload != null ? payload.toString() : "";

        boolean suspended = "WAITING".equals(status);

        if (suspended && Boolean.TRUE.equals(sseStreamEvent.getMetadata(SseStreamEvent.METADATA_AWAITING_SUBFLOW))) {
            return;
        }

        boolean paymentRequired = "PAYMENT_REQUIRED".equals(status);

        if ("COMPLETED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status) ||
            "STOPPED".equals(status) || paymentRequired) {

            activatePendingRegistrations(jobKey);
        }

        if ("COMPLETED".equals(status) || "FAILED".equals(status) || "STOPPED".equals(status) ||
            "CANCELLED".equals(status) || suspended || paymentRequired) {

            CopyOnWriteArrayList<SseStreamBridge> sseStreamBridges = bridges.getIfPresent(jobKey);

            if (sseStreamBridges != null) {
                for (SseStreamBridge sseStreamBridge : sseStreamBridges) {
                    try {
                        if ("FAILED".equals(status)) {
                            sseStreamBridge.onError(new RuntimeException(getJobFailedMessage(sseStreamEvent)));
                        } else if (paymentRequired) {
                            sseStreamBridge.onError(
                                new RuntimeException("Job was not started: payment is required."));
                        } else if (suspended) {
                            sseStreamBridge.onSuspend();
                        } else {
                            sseStreamBridge.onComplete();
                        }
                    } catch (Exception exception) {
                        if (log.isTraceEnabled()) {
                            log.trace(exception.getMessage(), exception);
                        }
                    }
                }
            }

            CompletableFuture<Void> completionFuture = completionFutures.getIfPresent(jobKey);

            if (completionFuture != null) {
                completionFuture.complete(null);
            }

            bridges.invalidate(jobKey);
            completionFutures.invalidate(jobKey);
        }

        if (suspended) {
            onJobStopped(jobKey);
        }
    }

    private static String getJobFailedMessage(SseStreamEvent sseStreamEvent) {
        if (sseStreamEvent.getMetadata(SseStreamEvent.METADATA_ERROR_MESSAGE) instanceof String errorMessage &&
            !errorMessage.isBlank()) {

            return errorMessage;
        }

        return "Job failed";
    }

    private static boolean isAskUserQuestionEvent(@Nullable Object payload) {
        return payload instanceof Map<?, ?> map &&
            AiAgentSseEventType.ASK_USER_QUESTION.equals(map.get(AiAgentSseEventType.EVENT_TYPE));
    }

    private static @Nullable String getJobResumeId(@Nullable Object payload) {
        if (!(payload instanceof Map<?, ?> map) || !(map.get("resumeUrl") instanceof String resumeUrl) ||
            resumeUrl.isBlank()) {

            return null;
        }

        return resumeUrl.substring(resumeUrl.lastIndexOf('/') + 1);
    }

    private void publishQuestionDelivered(JobKey jobKey, @Nullable Object payload) {
        String jobResumeId = getJobResumeId(payload);

        if (messageBroker == null || jobResumeId == null) {
            return;
        }

        long jobId = jobKey.jobId();

        SseStreamEvent sseStreamEvent = new SseStreamEvent(
            jobId, SseStreamEvent.EVENT_TYPE_QUESTION_DELIVERED, jobResumeId);

        sseStreamEvent.putMetadata(TenantContext.CURRENT_TENANT_ID, jobKey.tenantId());

        try {
            messageBroker.send(SseStreamMessageRoute.SSE_STREAM_EVENTS, sseStreamEvent);
        } catch (RuntimeException exception) {
            log.warn("Unable to report the delivered question of job {} to the other nodes", jobId, exception);
        }
    }

    private void resumeWithoutAnswer(JobKey jobKey, @Nullable Object payload) {
        String jobResumeId = getJobResumeId(payload);

        if (jobResumeFacade == null || jobResumeId == null) {
            return;
        }

        resumeWithoutAnswer(jobKey, jobResumeId, 1);
    }

    private void resumeWithoutAnswer(JobKey jobKey, String jobResumeId, int attempt) {
        long jobId = jobKey.jobId();

        Executor delayedExecutor = CompletableFuture.delayedExecutor(
            undeliveredQuestionRetryDelay.toMillis(), TimeUnit.MILLISECONDS, executor);

        delayedExecutor.execute(() -> TenantContext.runWithTenantId(jobKey.tenantId(), () -> {
            if (deliveredQuestionJobResumeIds.getIfPresent(jobResumeId) != null) {
                if (log.isDebugEnabled()) {
                    log.debug("The question of job {} was delivered by another node", jobId);
                }

                return;
            }

            JobResumeOutcome jobResumeOutcome;

            try {
                jobResumeOutcome = Objects.requireNonNull(jobResumeFacade)
                    .resumeExpiredJob(jobResumeId);
            } catch (RuntimeException exception) {
                log.warn("Unable to resume job {} after its question was not delivered", jobId, exception);

                return;
            }

            if (jobResumeOutcome == JobResumeOutcome.INVALID_ID) {
                log.warn("Unable to resume job {} after its question was not delivered: its resume id is invalid",
                    jobId);

                return;
            }

            if (jobResumeOutcome != JobResumeOutcome.NOT_YET_SUSPENDED) {
                if (log.isDebugEnabled()) {
                    log.debug(
                        "Resumed job {} without an answer to its undelivered question: {}", jobId, jobResumeOutcome);
                }

                return;
            }

            if (attempt < UNDELIVERED_QUESTION_MAX_ATTEMPTS) {
                resumeWithoutAnswer(jobKey, jobResumeId, attempt + 1);
            } else {
                log.warn(
                    "Job {} did not suspend on its undelivered question after {} attempts; it waits until the " +
                        "question expires",
                    jobId, attempt);
            }
        }));
    }

    private synchronized void onJobStopped(JobKey jobKey) {
        if (pendingRegistrations.getIfPresent(jobKey) == null) {
            stoppedJobKeys.put(jobKey, Boolean.TRUE);
        } else {
            activatePendingRegistrations(jobKey);
        }
    }

    private record JobKey(String tenantId, long jobId) {

        private static JobKey current(long jobId) {
            return new JobKey(TenantContext.getCurrentTenantId(), jobId);
        }

        private static JobKey of(SseStreamEvent sseStreamEvent) {
            String tenantId =
                sseStreamEvent.getMetadata(TenantContext.CURRENT_TENANT_ID) instanceof String eventTenantId
                    ? eventTenantId : TenantContext.getCurrentTenantId();

            return new JobKey(tenantId, sseStreamEvent.getJobId());
        }
    }

    private final class PendingRegistration {

        private final CompletableFuture<Void> completion = new CompletableFuture<>();
        private final JobKey jobKey;
        private final SseStreamBridge sseStreamBridge;
        private @Nullable AutoCloseable activeHandle;
        private boolean closed;

        private PendingRegistration(JobKey jobKey, SseStreamBridge sseStreamBridge) {
            this.jobKey = jobKey;
            this.sseStreamBridge = sseStreamBridge;
        }

        private void activate() {
            synchronized (this) {
                if (closed || activeHandle != null) {
                    return;
                }

                Registration registration = register(jobKey, sseStreamBridge);

                activeHandle = registration;

                registration.completion()
                    .whenComplete((unused, throwable) -> completion.complete(null));
            }
        }

        private synchronized boolean isEnded() {
            return closed || completion.isDone();
        }

        private void suspend() {
            if (isEnded()) {
                return;
            }

            try {
                close();

                sseStreamBridge.onSuspend();
            } catch (Exception exception) {
                if (log.isTraceEnabled()) {
                    log.trace(exception.getMessage(), exception);
                }
            } finally {
                completion.complete(null);
            }
        }

        private void close() throws Exception {
            AutoCloseable handle;

            synchronized (this) {
                closed = true;
                handle = activeHandle;
            }

            if (handle == null) {
                List<PendingRegistration> jobPendingRegistrations = pendingRegistrations.getIfPresent(jobKey);

                if (jobPendingRegistrations != null) {
                    jobPendingRegistrations.remove(this);
                }
            } else {
                handle.close();
            }
        }
    }

    /**
     * A bridge's registration for a job's stream events. {@link #completion()} completes when the job finishes,
     * suspends, stops or fails; {@link #close()} unregisters the bridge, at most once, and never throws.
     */
    public static final class Registration implements AutoCloseable {

        private final AtomicBoolean closed = new AtomicBoolean();
        private final CompletionStage<Void> completion;
        private final AutoCloseable handle;

        public Registration(AutoCloseable handle, CompletableFuture<Void> completion) {
            this.handle = Objects.requireNonNull(handle, "handle");
            this.completion = completion.minimalCompletionStage();
        }

        public CompletionStage<Void> completion() {
            return completion;
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }

            try {
                handle.close();
            } catch (Exception exception) {
                log.warn("Failed to close the stream bridge registration", exception);
            }
        }
    }
}
