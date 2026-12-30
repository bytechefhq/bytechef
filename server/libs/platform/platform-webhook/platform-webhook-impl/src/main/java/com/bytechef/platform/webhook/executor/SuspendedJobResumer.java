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

import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.SseStreamBridgeRegistry.Registration;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Resumes suspended jobs for the {@code /job/resume/{id}} endpoint and for callers in the same server. An answer can
 * arrive before the job has finished suspending (a chat client receives the question while the agent's task is still
 * completing), so while the job is not yet suspended the resume is retried, with a growing interval, for up to 10
 * seconds. A resume that loses a race with a concurrent one answers {@link JobResumeOutcome#GONE}.
 *
 * @author Ivica Cardic
 */
public class SuspendedJobResumer {

    private static final Logger log = LoggerFactory.getLogger(SuspendedJobResumer.class);

    private static final Duration NOT_YET_SUSPENDED_MAX_POLL_INTERVAL = Duration.ofSeconds(2);
    private static final Duration NOT_YET_SUSPENDED_POLL_INTERVAL = Duration.ofMillis(200);
    private static final Duration NOT_YET_SUSPENDED_WAIT = Duration.ofSeconds(10);

    private final JobResumeFacade jobResumeFacade;
    private final Duration notYetSuspendedPollInterval;
    private final Duration notYetSuspendedWait;
    private final SseStreamBridgeRegistry sseStreamBridgeRegistry;

    @SuppressFBWarnings("EI")
    public SuspendedJobResumer(JobResumeFacade jobResumeFacade, SseStreamBridgeRegistry sseStreamBridgeRegistry) {
        this(jobResumeFacade, sseStreamBridgeRegistry, NOT_YET_SUSPENDED_WAIT, NOT_YET_SUSPENDED_POLL_INTERVAL);
    }

    @SuppressFBWarnings("EI")
    public SuspendedJobResumer(
        JobResumeFacade jobResumeFacade, SseStreamBridgeRegistry sseStreamBridgeRegistry, Duration notYetSuspendedWait,
        Duration notYetSuspendedPollInterval) {

        this.jobResumeFacade = jobResumeFacade;
        this.notYetSuspendedPollInterval = notYetSuspendedPollInterval;
        this.notYetSuspendedWait = notYetSuspendedWait;
        this.sseStreamBridgeRegistry = sseStreamBridgeRegistry;
    }

    /**
     * Resumes a suspended job without streaming its events. An approval submitted without the form inputs it requires
     * throws {@code ApprovalInputException}.
     */
    public JobResumeOutcome resume(String resumeId, @Nullable Map<String, Object> data) {
        try {
            return retryWhileNotYetSuspended(() -> jobResumeFacade.resumeJob(resumeId, data));
        } catch (RuntimeException exception) {
            return goneOnOptimisticLockingFailure(exception);
        }
    }

    /**
     * Resumes a suspended job and registers {@code sseStreamBridge} for the resumed run's events. The registration is
     * closed when the resumed run finishes, suspends, stops or fails, and when the resume throws. An approval submitted
     * without the form inputs it requires throws {@code ApprovalInputException}.
     *
     * @param registrationConsumer receives the registration, so a caller whose connection ends earlier can close it
     */
    public JobResumeOutcome resumeStreaming(
        String resumeId, Map<String, Object> data, @Nullable Responder responder, SseStreamBridge sseStreamBridge,
        Consumer<Registration> registrationConsumer) {

        AtomicReference<Registration> registrationReference = new AtomicReference<>();

        LongConsumer jobIdConsumer = jobId -> {
            Registration registration = sseStreamBridgeRegistry.registerForResume(jobId, sseStreamBridge);

            registrationReference.set(registration);

            registrationConsumer.accept(registration);

            registration.completion()
                .whenComplete((unused, throwable) -> registration.close());
        };

        try {
            return retryWhileNotYetSuspended(
                () -> responder == null
                    ? jobResumeFacade.resumeJobStreaming(resumeId, data, jobIdConsumer)
                    : jobResumeFacade.resumeJobStreaming(resumeId, data, responder, jobIdConsumer));
        } catch (RuntimeException exception) {
            closeRegistrationIfPresent(registrationReference);

            return goneOnOptimisticLockingFailure(exception);
        }
    }

    private static JobResumeOutcome goneOnOptimisticLockingFailure(RuntimeException exception) {
        if (!isOptimisticLockingFailure(exception)) {
            throw exception;
        }

        log.debug("A concurrent request resumed the job first", exception);

        return JobResumeOutcome.GONE;
    }

    private static boolean isOptimisticLockingFailure(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof OptimisticLockingFailureException) {
                return true;
            }
        }

        return false;
    }

    private JobResumeOutcome retryWhileNotYetSuspended(Supplier<JobResumeOutcome> resumeSupplier) {
        Instant deadline = Instant.now()
            .plus(notYetSuspendedWait);

        Duration pollInterval = notYetSuspendedPollInterval;
        JobResumeOutcome outcome = resumeSupplier.get();

        while (outcome == JobResumeOutcome.NOT_YET_SUSPENDED && Instant.now()
            .isBefore(deadline)) {

            try {
                Thread.sleep(pollInterval);
            } catch (InterruptedException interruptedException) {
                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();

                return outcome;
            }

            outcome = resumeSupplier.get();

            pollInterval = min(pollInterval.multipliedBy(2), NOT_YET_SUSPENDED_MAX_POLL_INTERVAL);
        }

        return outcome;
    }

    private static Duration min(Duration duration, Duration otherDuration) {
        return duration.compareTo(otherDuration) <= 0 ? duration : otherDuration;
    }

    private static void closeRegistrationIfPresent(AtomicReference<Registration> registrationReference) {
        Registration registration = registrationReference.get();

        if (registration != null) {
            registration.close();
        }
    }
}
