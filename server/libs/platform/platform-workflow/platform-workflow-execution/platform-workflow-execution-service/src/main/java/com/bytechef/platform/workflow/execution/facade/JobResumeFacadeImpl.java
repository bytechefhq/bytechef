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

package com.bytechef.platform.workflow.execution.facade;

import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ApprovalFormInputs;
import com.bytechef.platform.component.definition.QuestionFormInputs;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.ApprovalId;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.VersionedWriteRetries;
import com.bytechef.platform.workflow.execution.audit.JobApprovalAuditEvents;
import com.bytechef.platform.workflow.execution.audit.JobApprovalAuditMapper;
import com.bytechef.platform.workflow.execution.event.JobApprovalClosedEvent;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException;
import com.bytechef.platform.workflow.execution.facade.ResponderAccessResolver.ResponderAccess;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongConsumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@Service
public class JobResumeFacadeImpl implements JobResumeFacade {

    private static final Logger log = LoggerFactory.getLogger(JobResumeFacadeImpl.class);

    private static final String APPROVAL_RESOLUTION_METRIC_NAME = "bytechef_approval_resolution";

    private static final String APPROVED = "approved";

    private static final String APPROVED_BY = "approvedBy";

    private final ApplicationEventPublisher applicationEventPublisher;
    private final ObjectProvider<ApprovalTokens> approvalTokensProvider;
    private final JobFacade jobFacade;
    private final JobService jobService;
    private final ObjectProvider<MeterRegistry> meterRegistryObjectProvider;
    private final ResponderAccessResolver responderAccessResolver;
    private final TaskExecutionService taskExecutionService;
    private final TaskStateFacade taskStateFacade;
    private final TempFileStorage tempFileStorage;
    private final TransactionOperations transactionOperations;

    @Autowired
    @SuppressFBWarnings("EI")
    public JobResumeFacadeImpl(
        ApplicationEventPublisher applicationEventPublisher, ObjectProvider<ApprovalTokens> approvalTokensProvider,
        JobFacade jobFacade, JobService jobService, ObjectProvider<MeterRegistry> meterRegistryObjectProvider,
        PlatformTransactionManager platformTransactionManager, TaskExecutionService taskExecutionService,
        TaskStateFacade taskStateFacade, TempFileStorage tempFileStorage) {

        this(
            applicationEventPublisher, approvalTokensProvider, jobFacade, jobService, meterRegistryObjectProvider,
            new TransactionTemplate(platformTransactionManager), taskExecutionService, taskStateFacade,
            tempFileStorage);
    }

    @SuppressFBWarnings("EI")
    public JobResumeFacadeImpl(
        ApplicationEventPublisher applicationEventPublisher, ObjectProvider<ApprovalTokens> approvalTokensProvider,
        JobFacade jobFacade, JobService jobService, ObjectProvider<MeterRegistry> meterRegistryObjectProvider,
        TransactionOperations transactionOperations, TaskExecutionService taskExecutionService,
        TaskStateFacade taskStateFacade, TempFileStorage tempFileStorage) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.approvalTokensProvider = approvalTokensProvider;
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.meterRegistryObjectProvider = meterRegistryObjectProvider;
        this.responderAccessResolver = new ResponderAccessResolver(taskStateFacade);
        this.taskExecutionService = taskExecutionService;
        this.taskStateFacade = taskStateFacade;
        this.tempFileStorage = tempFileStorage;
        this.transactionOperations = transactionOperations;
    }

    @Override
    @Audited(
        event = JobApprovalAuditEvents.JOB_APPROVAL_CANCELLED, mapper = JobApprovalAuditMapper.class,
        data = @AuditData(key = "jobId", value = "#jobId"))
    @PreAuthorize("hasPermission(#jobId, 'Job', 'DEPLOYMENT_EDIT')")
    public boolean cancelApproval(long jobId) {
        return cancelSuspendedJob(jobId, JobSuspends::isAwaitingApproval);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'Job', 'DEPLOYMENT_EDIT')")
    public boolean cancelSubflowWait(long jobId) {
        return cancelSuspendedJob(jobId, JobSuspends::isAwaitingSubflow);
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'Job', 'DEPLOYMENT_EDIT')")
    public boolean cancelSuspendedJob(long jobId) {
        return cancelSuspendedJob(jobId, SuspendedJobs::isSuspended);
    }

    private boolean cancelSuspendedJob(long jobId, Predicate<Job> cancellable) {
        CancelledSuspend cancelledSuspend = transactionOperations.execute(transactionStatus -> {
            Job job = jobService.getJob(jobId);

            if (!cancellable.test(job)) {
                return null;
            }

            String jobResumeIdString = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);
            boolean approval = JobSuspends.hasOpenApproval(job);
            List<Long> subflowJobIds = JobSuspends.fetchRunningSubflowJobIds(job);
            boolean question = JobSuspends.isSuspendedForQuestion(job);

            SuspendedJobs.closeCancelledWait(job);

            job.setEndDate(Instant.now());
            job.setStatus(Job.Status.STOPPED);

            jobService.update(job);

            if (jobResumeIdString != null) {
                taskStateFacade.delete(JobResumeId.parse(jobResumeIdString));
            }

            applicationEventPublisher.publishEvent(new JobStatusApplicationEvent(jobId, Job.Status.STOPPED));

            if (approval) {
                applicationEventPublisher.publishEvent(JobApprovalClosedEvent.of(job));

                log.info("Stopped job {} while it waited on an approval", jobId);
            } else if (question) {
                applicationEventPublisher.publishEvent(JobApprovalClosedEvent.of(job));

                log.info("Stopped job {} while it waited on a question", jobId);
            } else if (!subflowJobIds.isEmpty()) {
                log.info("Stopped job {} while it waited on sub-workflow jobs {}", jobId, subflowJobIds);
            } else {
                log.info("Stopped job {} while it waited", jobId);
            }

            return new CancelledSuspend(subflowJobIds);
        });

        if (cancelledSuspend == null) {
            return false;
        }

        for (long subflowJobId : cancelledSuspend.subflowJobIds()) {
            stopSubflowJob(jobId, subflowJobId);
        }

        return true;
    }

    private void stopSubflowJob(long jobId, long subflowJobId) {
        AtomicInteger attemptCount = new AtomicInteger();
        AtomicReference<OptimisticLockingFailureException> lastExceptionReference = new AtomicReference<>();

        try {
            boolean stopped = VersionedWriteRetries.retry(
                () -> "stopping sub-workflow job " + subflowJobId + " of stopped job " + jobId, attempt -> {
                    attemptCount.set(attempt);

                    try {
                        cancelOrStopSubflowJob(subflowJobId);

                        return true;
                    } catch (OptimisticLockingFailureException exception) {
                        lastExceptionReference.set(exception);

                        return false;
                    }
                });

            if (!stopped && attemptCount.get() == VersionedWriteRetries.MAX_ATTEMPTS) {
                log.warn(
                    "Stopped job {} but its sub-workflow job {} kept changing; gave up after {} attempts", jobId,
                    subflowJobId, attemptCount.get(), lastExceptionReference.get());
            }
        } catch (RuntimeException exception) {
            log.error("Stopped job {} but failed to stop its sub-workflow job {}", jobId, subflowJobId, exception);
        }
    }

    private void cancelOrStopSubflowJob(long subflowJobId) {
        if (cancelSuspendedJob(subflowJobId)) {
            return;
        }

        Job.Status subflowJobStatus = jobService.getJob(subflowJobId)
            .getStatus();

        if (subflowJobStatus == Job.Status.CREATED || subflowJobStatus == Job.Status.STARTED ||
            subflowJobStatus == Job.Status.WAITING) {

            SecurityUtils.runAsSystem(() -> {
                jobFacade.stopJob(subflowJobId);

                return null;
            });
        }
    }

    @Override
    public JobResumeOutcome checkResponder(String id, Responder responder) {
        JobResumeId jobResumeId = parseSignedJobResumeId(id);

        if (jobResumeId == null) {
            return JobResumeOutcome.INVALID_ID;
        }

        return callInTenantTransaction(jobResumeId, transactionStatus -> {
            Job job = jobService.fetchJob(jobResumeId.getJobId())
                .orElse(null);

            if (job == null || !JobSuspends.isSuspendedForApproval(job) && !JobSuspends.isSuspendedForQuestion(job)) {
                return JobResumeOutcome.INVALID_ID;
            }

            return getResponderOutcome(job, jobResumeId, responder);
        });
    }

    @Override
    public QuestionTextFields fetchQuestionTextFields(String id, Responder responder) {
        JobResumeId jobResumeId = parseSignedJobResumeId(id);

        if (jobResumeId == null) {
            return new QuestionTextFields(JobResumeOutcome.INVALID_ID, List.of());
        }

        return callInTenantTransaction(
            jobResumeId, transactionStatus -> fetchQuestionTextFields(jobResumeId, responder));
    }

    @Override
    public boolean isHumanResponseResumeId(String id) {
        Optional<String> innerTokenOptional = resolveInnerToken(id);

        if (innerTokenOptional.isEmpty()) {
            return false;
        }

        JobResumeId jobResumeId = parseJobResumeId(innerTokenOptional.get());

        if (jobResumeId == null) {
            return false;
        }

        return callInTenantTransaction(
            jobResumeId, transactionStatus -> jobService.fetchJob(jobResumeId.getJobId())
                .map(job -> JobSuspends.isSuspendedForApproval(job) || JobSuspends.isSuspendedForQuestion(job))
                .orElse(false));
    }

    // Propagation.NEVER is set because every attempt needs a transaction of its own: a lost versioned save marks its
    // transaction for rollback, and the next attempt must read the job again.
    @Override
    @PreAuthorize("hasPermission(#jobId, 'Job', 'DEPLOYMENT_EDIT')")
    @Transactional(propagation = Propagation.NEVER)
    public void restartFailedJob(long jobId, @Nullable Instant failedStartDate) {
        AtomicReference<OptimisticLockingFailureException> lastExceptionReference = new AtomicReference<>();

        boolean restarted = VersionedWriteRetries.retry(() -> "restarting failed job " + jobId, attempt -> {
            try {
                transactionOperations.executeWithoutResult(
                    transactionStatus -> restartFailedJobInTransaction(jobId, failedStartDate));

                return true;
            } catch (OptimisticLockingFailureException exception) {
                lastExceptionReference.set(exception);

                return false;
            }
        });

        if (!restarted) {
            throw lastExceptionReference.get();
        }
    }

    private void restartFailedJobInTransaction(long jobId, @Nullable Instant failedStartDate) {
        Job job = jobService.getJob(jobId);

        if (job.getStatus() != Job.Status.FAILED || !Objects.equals(job.getStartDate(), failedStartDate)) {
            throw new JobRestartRejectedException(jobId, JobRestartRejectedException.Reason.NOT_FAILED);
        }

        if (job.getParentTaskExecutionId() != null) {
            throw new JobRestartRejectedException(jobId, JobRestartRejectedException.Reason.SUBFLOW);
        }

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.remove(MetadataConstants.RESTARTED_BY);

        job.setMetadata(jobMetadata);

        // Always saved, even when the metadata did not change: restartJob reads the job again and also accepts a
        // stopped
        // one, so only this versioned save fails when the job changed after the checks above.
        jobService.update(job);

        jobFacade.restartJob(jobId);

        Job restartedJob = jobService.getJob(jobId);

        if (restartedJob.getStatus() == Job.Status.PAYMENT_REQUIRED) {
            throw new JobRestartRejectedException(jobId, JobRestartRejectedException.Reason.PAYMENT_REQUIRED);
        }
    }

    @Override
    @PreAuthorize("hasPermission(#jobId, 'Job', 'DEPLOYMENT_EDIT')")
    public void restartJob(long jobId, @Nullable String restartedBy) {
        transactionOperations.executeWithoutResult(transactionStatus -> {
            Job job = jobService.getJob(jobId);

            Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

            if (restartedBy == null) {
                jobMetadata.remove(MetadataConstants.RESTARTED_BY);
            } else {
                jobMetadata.put(MetadataConstants.RESTARTED_BY, restartedBy);
            }

            job.setMetadata(jobMetadata);

            jobService.update(job);

            jobFacade.restartJob(jobId);
        });
    }

    @Override
    public JobResumeOutcome resumeExpiredJob(String id) {
        String innerToken = unwrapSignedToken(id);

        JobResumeId jobResumeId = parseJobResumeId(innerToken);

        if (jobResumeId == null) {
            return JobResumeOutcome.INVALID_ID;
        }

        return callInTenantTransaction(jobResumeId, transactionStatus -> {
            Job job = jobService.getJob(jobResumeId.getJobId());

            JobResumeOutcome rejectedOutcome = getRejectedOutcome(job, jobResumeId);

            if (rejectedOutcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
                return rejectedOutcome;
            }

            if (rejectedOutcome != null) {
                log.info(
                    "Ignoring the expired suspend of job {}; the job no longer waits on it ({})",
                    jobResumeId.getJobId(), rejectedOutcome);

                return rejectedOutcome;
            }

            if (JobSuspends.isSuspendedForApproval(job)) {
                failExpiredApproval(job, jobResumeId, "timer");

                return JobResumeOutcome.JOB_FAILED;
            }

            consumeJobResumeId(job);

            if (!jobService.tryClaimResume(job)) {
                log.info(
                    "Ignoring the expired suspend of job {}; a concurrent resolution already resumed it",
                    jobResumeId.getJobId());

                return JobResumeOutcome.GONE;
            }

            jobFacade.resumeClaimedJob(
                jobResumeId.getJobId(), MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID),
                null);

            applicationEventPublisher.publishEvent(new JobResumedEvent(innerToken));

            return JobResumeOutcome.OK;
        });
    }

    @Override
    public JobResumeOutcome resumeApproval(String token) {
        Optional<ApprovalId> approvalIdOptional = parseSignedApprovalId(token);

        if (approvalIdOptional.isEmpty()) {
            log.warn("Rejected an approval link: an approval needs a valid signed token");

            return JobResumeOutcome.INVALID_ID;
        }

        ApprovalId approvalId = approvalIdOptional.get();

        AtomicReference<List<String>> approvalInputErrorsReference = new AtomicReference<>();

        JobResumeOutcome outcome = TenantContext.callWithTenantId(approvalId.getTenantId(), () -> {
            Optional<JobResumeOutcome> outcomeOptional = Objects.requireNonNull(
                transactionOperations.execute(
                    transactionStatus -> resumeSuspendedApproval(approvalId, approvalInputErrorsReference)));

            return outcomeOptional.orElseGet(() -> resumeWaitingApproval(approvalId));
        });

        throwIfApprovalInputsInvalid(approvalInputErrorsReference);

        return outcome;
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data) {
        return resumeJob(id, data, null, null, null, ResumeMode.DEFAULT, jobId -> {});
    }

    @Override
    public JobResumeOutcome resumeJob(String id, Map<String, Object> data, Responder responder) {
        return resumeJob(id, data, null, responder.displayName(), responder, ResumeMode.DEFAULT, jobId -> {});
    }

    @Override
    public JobResumeOutcome resumeJobWithChoices(
        String id, Map<Integer, List<Integer>> choices, Responder responder) {

        return resumeJob(
            id, Map.of(), new IndexedAnswers(choices, Map.of()), responder.displayName(), responder, ResumeMode.DEFAULT,
            jobId -> {});
    }

    @Override
    public JobResumeOutcome resumeJobWithAnswers(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder) {

        return resumeJob(
            id, Map.of(), new IndexedAnswers(choices, texts), responder.displayName(), responder, ResumeMode.DEFAULT,
            jobId -> {});
    }

    @Override
    public JobResumeOutcome resumeJobWithReply(String id, String reply, Responder responder) {
        return resumeJob(
            id, Map.of(), new TypedReply(Objects.requireNonNull(reply, "reply")), responder.displayName(), responder,
            ResumeMode.DEFAULT, jobId -> {});
    }

    @Override
    public JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, LongConsumer jobIdConsumer) {

        return resumeJob(id, data, null, null, null, ResumeMode.STREAMING, jobIdConsumer);
    }

    @Override
    public JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, Responder responder, LongConsumer jobIdConsumer) {

        return resumeJob(
            id, data, null, responder.displayName(), responder, ResumeMode.STREAMING, jobIdConsumer);
    }

    @Override
    public JobResumeOutcome resumeRestrictedJob(String id, Map<String, Object> data, Responder responder) {
        return resumeJob(
            id, data, null, responder.displayName(), responder, ResumeMode.RESTRICTED, jobId -> {});
    }

    @SuppressFBWarnings("CRLF_INJECTION_LOGS")
    private JobResumeOutcome resumeJob(
        String id, Map<String, Object> data, @Nullable ChannelAnswer channelAnswer, @Nullable String approvedBy,
        @Nullable Responder responder, ResumeMode resumeMode, LongConsumer jobIdConsumer) {

        boolean signedToken = isVerifiedSignedToken(id);

        Optional<String> innerTokenOptional = resolveInnerToken(id);

        if (innerTokenOptional.isEmpty()) {
            log.warn("Invalid resume token: {}", id.replaceAll("[\\r\\n]", ""));

            return JobResumeOutcome.INVALID_ID;
        }

        JobResumeId jobResumeId = parseJobResumeId(innerTokenOptional.get());

        if (jobResumeId == null) {
            return JobResumeOutcome.INVALID_ID;
        }

        boolean otherTenant = resumeMode != ResumeMode.DEFAULT && !isCurrentTenant(jobResumeId);

        String tenantApprovedBy = otherTenant ? null : approvedBy;
        Responder tenantResponder = otherTenant ? null : responder;

        AtomicReference<List<String>> approvalInputErrorsReference = new AtomicReference<>();

        JobResumeOutcome outcome = callInTenantTransaction(jobResumeId, transactionStatus -> {
            Job job = jobService.fetchJob(jobResumeId.getJobId())
                .orElse(null);

            if (job == null) {
                log.warn("Rejected a resume of job {}: the job does not exist any more", jobResumeId.getJobId());

                return JobResumeOutcome.GONE;
            }

            JobResumeOutcome rejectedOutcome = getRejectedOutcome(job, jobResumeId);

            if (rejectedOutcome != null) {
                return rejectedOutcome;
            }

            if ((channelAnswer != null || isCardAnswer(responder, data)) && !JobSuspends.isSuspendedForQuestion(job)) {
                log.warn("Rejected the answers sent to job {}: it does not wait on a question or form",
                    jobResumeId.getJobId());

                return JobResumeOutcome.INVALID_ID;
            }

            if (!signedToken && isSignedTokenRequired(job, jobResumeId)) {
                return JobResumeOutcome.INVALID_ID;
            }

            if (JobSuspends.isSuspendedForApproval(job) && !isDecision(data)) {
                log.warn("Rejected a resume of job {}: an approval needs an explicit boolean 'approved' decision",
                    jobResumeId.getJobId());

                return JobResumeOutcome.INVALID_ID;
            }

            if (JobSuspends.isSuspendedForSubflow(job)) {
                log.warn("Job {} waits on a sub-workflow and resumes itself when it finishes", jobResumeId.getJobId());

                return JobResumeOutcome.NOT_YET_SUSPENDED;
            }

            if (resumeMode == ResumeMode.STREAMING && !isStreamingResumeAllowed(job)) {
                log.warn("Job {} was not suspended for a streaming resume", jobResumeId.getJobId());

                return JobResumeOutcome.STREAMING_NOT_ALLOWED;
            }

            JobResumeOutcome refusedOutcome = getRefusedOutcome(job, jobResumeId, tenantResponder, resumeMode);

            if (refusedOutcome != null) {
                return refusedOutcome;
            }

            Map<String, Object> submittedData = toSubmittedData(job, jobResumeId, channelAnswer, data, responder);

            Map<String, Object> resumeData = normalizeResumeData(job, submittedData, tenantApprovedBy, resumeMode);

            if (isReviewerMissing(job, resumeData, resumeMode)) {
                return JobResumeOutcome.REVIEWER_REQUIRED;
            }

            Map<String, Object> resolvedResumeData = resumeData;

            if (JobSuspends.isSuspendedForApproval(job)) {
                ApprovalFormInputs.Resolution resolution = resolveApprovalInputs(job, jobResumeId, resumeData);

                if (!resolution.isValid()) {
                    approvalInputErrorsReference.set(resolution.errors());

                    return JobResumeOutcome.INVALID_ID;
                }

                resolvedResumeData = resolution.data();
            } else if (JobSuspends.isSuspendedForQuestion(job)) {
                ApprovalFormInputs.Resolution resolution = resolveQuestionAnswer(
                    job, jobResumeId, channelAnswer, submittedData, resumeData);

                if (resolution == null) {
                    return JobResumeOutcome.INVALID_ID;
                }

                if (!resolution.isValid()) {
                    approvalInputErrorsReference.set(resolution.errors());

                    return JobResumeOutcome.INVALID_ID;
                }

                resolvedResumeData = resolution.data();
            }

            consumeJobResumeId(job);

            if (!jobService.tryClaimResume(job)) {
                log.warn(
                    "Lost the resume claim for job {} to a concurrent resolution or the expiry sweep",
                    jobResumeId.getJobId());

                return JobResumeOutcome.GONE;
            }

            jobIdConsumer.accept(jobResumeId.getJobId());

            jobFacade.resumeClaimedJob(
                jobResumeId.getJobId(), MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID),
                resolvedResumeData);

            applicationEventPublisher.publishEvent(new JobResumedEvent(id));

            incrementApprovalResolutionCounter(resumeData);

            return JobResumeOutcome.OK;
        });

        throwIfApprovalInputsInvalid(approvalInputErrorsReference);

        return outcome;
    }

    private void failIfApprovalExpired(Job job, JobResumeId jobResumeId) {
        if (JobSuspends.isSuspendedForQuestion(job)) {
            return;
        }

        if (JobSuspends.isSuspendedForApproval(job) && fetchSuspendExpiresAt(job) != null) {
            failExpiredApproval(job, jobResumeId, "resume");
        } else {
            incrementApprovalExpiredCounter("resume");
        }
    }

    private void failExpiredApproval(Job job, JobResumeId jobResumeId, String source) {
        long jobId = jobResumeId.getJobId();

        Instant now = Instant.now();

        Instant expiresAt = fetchSuspendExpiresAt(job);

        JobSuspends.failExpiredApproval(job, expiresAt == null ? now : expiresAt, now);

        jobService.update(job);

        failSuspendedTaskExecution(job, now);

        taskStateFacade.delete(jobResumeId);

        incrementApprovalExpiredCounter(source);

        applicationEventPublisher.publishEvent(new JobStatusApplicationEvent(jobId, Job.Status.FAILED));
        applicationEventPublisher.publishEvent(JobApprovalClosedEvent.of(job));

        ExecutionError executionError = Objects.requireNonNull(job.getError());

        log.warn("Failed job {}: {}", jobId, executionError.getMessage());
    }

    private void failSuspendedTaskExecution(Job job, Instant now) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return;
        }

        Optional<TaskExecution> taskExecutionOptional = taskExecutionService.fetchTaskExecution(taskExecutionResumeId);

        if (taskExecutionOptional.isEmpty()) {
            return;
        }

        TaskExecution taskExecution = taskExecutionOptional.get();

        TaskExecution.Status status = taskExecution.getStatus();

        if (status != null && status.isTerminated()) {
            return;
        }

        taskExecution.setEndDate(now);
        taskExecution.setError(job.getError());
        taskExecution.setStatus(TaskExecution.Status.FAILED);

        taskExecutionService.update(taskExecution);
    }

    private @Nullable Instant fetchSuspendExpiresAt(Job job) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return null;
        }

        try {
            return taskExecutionService.fetchTaskExecution(taskExecutionResumeId)
                .map(taskExecution -> SuspendUtils.extractSuspendExpiresAt(taskExecution.getMetadata()))
                .orElse(null);
        } catch (RuntimeException exception) {
            log.warn("Could not read the suspend expiry of job {}", job.getId(), exception);

            return null;
        }
    }

    private Optional<JobResumeOutcome> resumeSuspendedApproval(
        ApprovalId approvalId, AtomicReference<List<String>> approvalInputErrorsReference) {

        long jobId = approvalId.getJobId();

        Job job = jobService.getJob(jobId);

        JobResumeOutcome statusOutcome = getStatusRejectedOutcome(job);

        if (statusOutcome != null) {
            return Optional.of(statusOutcome);
        }

        List<String> consumedApprovalIds = getConsumedApprovalIds(job);

        if (consumedApprovalIds.contains(approvalId.getUuidAsString())) {
            log.warn("Rejected a replayed approval link for job {}", jobId);

            return Optional.of(JobResumeOutcome.GONE);
        }

        if (JobSuspends.isAwaitingQuestion(job)) {
            log.warn("Rejected an approval link for job {}: it waits on a question", jobId);

            return Optional.of(JobResumeOutcome.INVALID_ID);
        }

        String storedJobResumeIdString = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (storedJobResumeIdString == null || taskExecutionResumeId == null) {
            return Optional.empty();
        }

        if (Objects.equals(storedJobResumeIdString, job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID))) {
            log.warn("Rejected an approval link for job {}: its suspend was already resolved", jobId);

            return Optional.of(JobResumeOutcome.GONE);
        }

        if (JobSuspends.isSuspendedForSubflow(job)) {
            log.warn("Job {} waits on a sub-workflow and resumes itself when it finishes", jobId);

            return Optional.of(JobResumeOutcome.NOT_YET_SUSPENDED);
        }

        if (!isIssuedForCurrentSuspend(approvalId, job, taskExecutionResumeId)) {
            log.warn("Rejected an approval link for job {}: it was issued for a different suspend", jobId);

            return Optional.of(JobResumeOutcome.INVALID_ID);
        }

        JobResumeId storedJobResumeId = JobResumeId.parse(storedJobResumeIdString);

        JobResumeOutcome refusedOutcome = getExpiredOrNotAllowedOutcome(job, storedJobResumeId, null);

        if (refusedOutcome != null) {
            if (refusedOutcome == JobResumeOutcome.GONE) {
                failIfApprovalExpired(job, storedJobResumeId);
            }

            return Optional.of(refusedOutcome);
        }

        Map<String, Object> approvalData = Map.of(APPROVED, approvalId.isApproved());

        if (isReviewerMissing(job, approvalData, ResumeMode.DEFAULT)) {
            return Optional.of(JobResumeOutcome.REVIEWER_REQUIRED);
        }

        Map<String, Object> resumeData = approvalData;

        if (JobSuspends.isSuspendedForApproval(job)) {
            ApprovalFormInputs.Resolution resolution = resolveApprovalInputs(
                job, JobResumeId.parse(storedJobResumeIdString), approvalData);

            if (!resolution.isValid()) {
                approvalInputErrorsReference.set(resolution.errors());

                return Optional.of(JobResumeOutcome.INVALID_ID);
            }

            resumeData = resolution.data();
        }

        List<String> updatedConsumedApprovalIds = new ArrayList<>(consumedApprovalIds);

        updatedConsumedApprovalIds.add(approvalId.getUuidAsString());

        consumeJobResumeId(job, Map.of(MetadataConstants.CONSUMED_APPROVAL_IDS, updatedConsumedApprovalIds));

        if (!jobService.tryClaimResume(job)) {
            log.warn("Lost the resume claim for job {} to a concurrent resolution or the expiry sweep", jobId);

            return Optional.of(JobResumeOutcome.GONE);
        }

        jobFacade.resumeClaimedJob(jobId, taskExecutionResumeId, resumeData);

        applicationEventPublisher.publishEvent(new JobResumedEvent(storedJobResumeIdString));

        incrementApprovalResolutionCounter(resumeData);

        return Optional.of(JobResumeOutcome.OK);
    }

    private @Nullable JobResumeOutcome getExpiredOrNotAllowedOutcome(
        Job job, JobResumeId jobResumeId, @Nullable Responder responder) {

        ResponderAccess responderAccess = getResponderAccess(job, jobResumeId, responder);

        if (responderAccess == ResponderAccess.UNREADABLE) {
            return JobResumeOutcome.NOT_ALLOWED;
        }

        if (isSuspendExpired(job)) {
            log.warn("Rejected a response to job {}: its suspend expired", job.getId());

            return JobResumeOutcome.GONE;
        }

        if (responderAccess == ResponderAccess.REFUSED) {
            log.info("Refused a response to job {}: it does not come from a person who can answer", job.getId());

            return JobResumeOutcome.NOT_ALLOWED;
        }

        return null;
    }

    private JobResumeOutcome getResponderOutcome(Job job, JobResumeId jobResumeId, Responder responder) {
        String currentJobResumeIdString = (String) job.getMetadata(
            job.getMetadata(MetadataConstants.JOB_RESUME_ID) == null
                ? MetadataConstants.CONSUMED_JOB_RESUME_ID : MetadataConstants.JOB_RESUME_ID);

        if (!jobResumeId.matches(currentJobResumeIdString)) {
            return JobResumeOutcome.INVALID_ID;
        }

        JobResumeOutcome rejectedOutcome = getRejectedOutcome(job, jobResumeId);

        if (rejectedOutcome != null) {
            return rejectedOutcome;
        }

        JobResumeOutcome refusedOutcome = getExpiredOrNotAllowedOutcome(job, jobResumeId, responder);

        return refusedOutcome == null ? JobResumeOutcome.OK : refusedOutcome;
    }

    private @Nullable JobResumeOutcome getRefusedOutcome(
        Job job, JobResumeId jobResumeId, @Nullable Responder responder, ResumeMode resumeMode) {

        if (resumeMode == ResumeMode.RESTRICTED &&
            getResponderAccess(job, jobResumeId, responder) == ResponderAccess.UNRESTRICTED) {

            log.warn(
                "Rejected a signed-in response to job {}: it has no list of people who can answer",
                jobResumeId.getJobId());

            return JobResumeOutcome.INVALID_ID;
        }

        JobResumeOutcome refusedOutcome = getExpiredOrNotAllowedOutcome(job, jobResumeId, responder);

        if (refusedOutcome == JobResumeOutcome.GONE) {
            failIfApprovalExpired(job, jobResumeId);
        }

        return refusedOutcome;
    }

    private ResponderAccess getResponderAccess(Job job, JobResumeId jobResumeId, @Nullable Responder responder) {
        TaskExecution taskExecution = fetchSuspendedTaskExecution(job).orElse(null);

        return responderAccessResolver.resolve(
            job, jobResumeId, taskExecution, readMetadata(job, taskExecution), responder);
    }

    private Optional<TaskExecution> fetchSuspendedTaskExecution(Job job) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        return taskExecutionResumeId == null
            ? Optional.empty() : taskExecutionService.fetchTaskExecution(taskExecutionResumeId);
    }

    private static Map<String, ?> readMetadata(Job job, @Nullable TaskExecution taskExecution) {
        if (taskExecution == null) {
            return Map.of();
        }

        try {
            return taskExecution.getMetadata();
        } catch (RuntimeException exception) {
            log.warn("Could not read the suspended task execution {} of job {}", taskExecution.getId(), job.getId());

            return Map.of();
        }
    }

    private boolean isApprovalSuspendUnreadable(Job job) {
        if (!JobSuspends.isSuspendedForApproval(job)) {
            return false;
        }

        TaskExecution taskExecution = fetchSuspendedTaskExecution(job).orElse(null);

        return SuspendUtils.extractContinueParameters(readMetadata(job, taskExecution)) == null;
    }

    private static boolean isCurrentTenant(JobResumeId jobResumeId) {
        return Objects.equals(jobResumeId.getTenantId(), TenantContext.getCurrentTenantId());
    }

    private static boolean isCardAnswer(@Nullable Responder responder, @Nullable Map<String, Object> data) {
        return responder != null && Objects.equals(responder.place(), Place.MICROSOFT_TEAMS_BOT.name()) &&
            !isDecision(data);
    }

    private static boolean isDecision(@Nullable Map<String, Object> data) {
        return data != null && data.get(APPROVED) instanceof Boolean;
    }

    private static boolean isSignedTokenRequired(Job job, JobResumeId jobResumeId) {
        if (JobSuspends.isSuspendedForApproval(job)) {
            log.warn("Rejected an unsigned resume id for job {}: an approval needs a signed token",
                jobResumeId.getJobId());

            return true;
        }

        if (JobSuspends.isSuspendedForQuestion(job)) {
            log.warn("Rejected an unsigned resume id for job {}: a question needs a signed token",
                jobResumeId.getJobId());

            return true;
        }

        return false;
    }

    private boolean isReviewerMissing(Job job, Map<String, Object> resumeData, ResumeMode resumeMode) {
        boolean reviewerNamed = resumeMode == ResumeMode.DEFAULT && resumeData.containsKey(APPROVED_BY);

        if (!Boolean.TRUE.equals(resumeData.get(APPROVED)) || reviewerNamed ||
            !JobSuspends.isSuspendedForApproval(job)) {

            return false;
        }

        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            log.warn("Could not check the approval of job {} for a required reviewer: no suspended task", job.getId());

            return false;
        }

        Optional<TaskExecution> taskExecutionOptional = taskExecutionService.fetchTaskExecution(taskExecutionResumeId);

        if (taskExecutionOptional.isEmpty()) {
            log.warn(
                "Could not check the approval of job {} for a required reviewer: task execution {} not found",
                job.getId(), taskExecutionResumeId);

            return false;
        }

        TaskExecution taskExecution = taskExecutionOptional.get();

        boolean reviewerMissing = SuspendUtils.isApprovalReviewerRequired(taskExecution.getMetadata());

        if (reviewerMissing) {
            log.info("Kept the approval of job {} open: it needs an identified reviewer", job.getId());
        }

        return reviewerMissing;
    }

    private ApprovalFormInputs.Resolution resolveApprovalInputs(
        Job job, JobResumeId jobResumeId, Map<String, Object> resumeData) {

        boolean approved = Boolean.TRUE.equals(resumeData.get(APPROVED));

        Map<String, ?> formParameters = fetchFormParameters(job, jobResumeId);

        ApprovalFormInputs.Resolution resolution = ApprovalFormInputs.resolve(
            formParameters.get(ApprovalFormInputs.INPUTS), resumeData, approved,
            this::storeFile);

        if (!resolution.isValid()) {
            log.warn(
                "Rejected an approval of job {}: its form inputs are invalid: {}", job.getId(), resolution.errors());
        }

        return resolution;
    }

    private ApprovalFormInputs.@Nullable Resolution resolveQuestionAnswer(
        Job job, JobResumeId jobResumeId, @Nullable ChannelAnswer channelAnswer,
        @Nullable Map<String, Object> submittedData, Map<String, Object> resumeData) {

        Map<String, ?> formParameters = fetchFormParameters(job, jobResumeId);
        Object inputs = formParameters.get(ApprovalFormInputs.INPUTS);

        boolean form = isForm(formParameters);
        String reply = channelAnswer instanceof TypedReply(String text) ? text : null;

        if (form && reply != null) {
            log.warn("Rejected a reply to job {}: a reply does not answer a form", jobResumeId.getJobId());

            return null;
        }

        ApprovalFormInputs.Resolution resolution = resolveQuestionInputs(job, inputs, resumeData, form, reply);

        if (!form || !resolution.isValid()) {
            return resolution;
        }

        if (submittedData != null && QuestionFormInputs.isDecision(inputs, submittedData)) {
            log.warn("Rejected a resume of job {}: a decision does not answer a form", jobResumeId.getJobId());

            return null;
        }

        return new ApprovalFormInputs.Resolution(markAnswered(resolution.data()), resolution.errors());
    }

    private ApprovalFormInputs.Resolution resolveQuestionInputs(
        Job job, @Nullable Object inputs, Map<String, Object> resumeData, boolean form, @Nullable String reply) {

        ApprovalFormInputs.Resolution resolution;

        if (reply != null) {
            resolution = QuestionFormInputs.resolveReply(inputs, reply, resumeData);
        } else if (form) {
            resolution = QuestionFormInputs.resolveForm(inputs, resumeData, this::storeFile);
        } else {
            resolution = QuestionFormInputs.resolve(inputs, resumeData);
        }

        if (!resolution.isValid()) {
            List<String> errors = resolution.errors();

            log.warn("Rejected an answer to the question of job {}: {} invalid inputs", job.getId(), errors.size());
        }

        return resolution;
    }

    private FileEntry storeFile(String name, byte[] content) {
        return tempFileStorage.storeFileContent(name, new ByteArrayInputStream(content));
    }

    private static Map<String, Object> markAnswered(Map<String, Object> data) {
        Map<String, Object> answeredData = new HashMap<>(data);

        answeredData.put(QuestionFormInputs.ANSWERED, true);

        return answeredData;
    }

    private Map<String, Object> toSubmittedData(
        Job job, JobResumeId jobResumeId, @Nullable ChannelAnswer channelAnswer, Map<String, Object> data,
        @Nullable Responder responder) {

        if (channelAnswer instanceof IndexedAnswers indexedAnswers) {
            return toAnswers(job, jobResumeId, indexedAnswers);
        }

        if (channelAnswer instanceof TypedReply) {
            return data;
        }

        return isCardAnswer(responder, data) ? splitCardValues(job, jobResumeId, data) : data;
    }

    private Map<String, Object> toAnswers(Job job, JobResumeId jobResumeId, IndexedAnswers indexedAnswers) {
        Map<String, ?> formParameters = fetchFormParameters(job, jobResumeId);

        return QuestionFormInputs.toAnswers(
            formParameters.get(ApprovalFormInputs.INPUTS), indexedAnswers.choices(), indexedAnswers.texts(),
            isForm(formParameters));
    }

    private Map<String, Object> splitCardValues(Job job, JobResumeId jobResumeId, Map<String, Object> cardValues) {
        Map<String, ?> formParameters = fetchFormParameters(job, jobResumeId);

        return QuestionFormInputs.splitCardValues(
            formParameters.get(ApprovalFormInputs.INPUTS), cardValues, isForm(formParameters));
    }

    private QuestionTextFields fetchQuestionTextFields(JobResumeId jobResumeId, Responder responder) {
        Optional<Job> jobOptional = jobService.fetchJob(jobResumeId.getJobId());

        if (jobOptional.isEmpty()) {
            return new QuestionTextFields(JobResumeOutcome.INVALID_ID, List.of());
        }

        Job job = jobOptional.get();

        if (!JobSuspends.isSuspendedForQuestion(job)) {
            return new QuestionTextFields(JobResumeOutcome.INVALID_ID, List.of());
        }

        JobResumeOutcome responderOutcome = getResponderOutcome(job, jobResumeId, responder);

        if (responderOutcome != JobResumeOutcome.OK) {
            return new QuestionTextFields(responderOutcome, List.of());
        }

        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        Optional<TaskExecution> taskExecutionOptional = taskExecutionResumeId == null
            ? Optional.empty() : taskExecutionService.fetchTaskExecution(taskExecutionResumeId);

        if (taskExecutionOptional.isEmpty()) {
            return new QuestionTextFields(JobResumeOutcome.INVALID_ID, List.of());
        }

        Map<String, ?> formParameters = ApprovalFormParameters.getUnlocked(
            taskStateFacade, jobResumeId, taskExecutionOptional.get());

        Map<Integer, String> textFieldLabels = QuestionFormInputs.getTextFieldLabels(
            formParameters.get(ApprovalFormInputs.INPUTS), isForm(formParameters));

        List<QuestionTextField> questionTextFields = new ArrayList<>();

        for (Map.Entry<Integer, String> entry : textFieldLabels.entrySet()) {
            questionTextFields.add(new QuestionTextField(entry.getKey(), entry.getValue()));
        }

        return new QuestionTextFields(JobResumeOutcome.OK, questionTextFields);
    }

    private static boolean isForm(Map<String, ?> formParameters) {
        return ApprovalChannelFunction.REQUEST_KIND_FORM.equals(
            formParameters.get(ApprovalChannelFunction.REQUEST_KIND));
    }

    private Map<String, ?> fetchFormParameters(Job job, JobResumeId jobResumeId) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        Optional<TaskExecution> taskExecutionOptional = taskExecutionResumeId == null
            ? Optional.empty() : taskExecutionService.fetchTaskExecution(taskExecutionResumeId);

        if (taskExecutionOptional.isEmpty()) {
            return Map.of();
        }

        return ApprovalFormParameters.get(taskStateFacade, jobResumeId, taskExecutionOptional.get());
    }

    private static void throwIfApprovalInputsInvalid(AtomicReference<List<String>> approvalInputErrorsReference) {
        List<String> approvalInputErrors = approvalInputErrorsReference.get();

        if (approvalInputErrors != null) {
            throw new ApprovalInputException(approvalInputErrors);
        }
    }

    private JobResumeOutcome resumeWaitingApproval(ApprovalId approvalId) {
        try {
            transactionOperations.executeWithoutResult(
                transactionStatus -> jobFacade.resumeApproval(
                    approvalId.getJobId(), approvalId.getUuidAsString(), approvalId.isApproved()));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log.warn("Rejected an approval link for job {}", approvalId.getJobId(), exception);

            return JobResumeOutcome.GONE;
        }

        return JobResumeOutcome.OK;
    }

    private static boolean isStreamingResumeAllowed(Job job) {
        Map<String, ?> metadata = job.getMetadata();

        return MapUtils.getBoolean(metadata, MetadataConstants.STREAMING_RESUME, false) ||
            MapUtils.getBoolean(metadata, MetadataConstants.STREAMED_EXECUTION, false);
    }

    private static boolean isIssuedForCurrentSuspend(ApprovalId approvalId, Job job, long taskExecutionResumeId) {
        Long issuingTaskExecutionId = approvalId.getIssuingTaskExecutionId();

        if (issuingTaskExecutionId == null || issuingTaskExecutionId == taskExecutionResumeId) {
            return true;
        }

        if (issuingTaskExecutionId > taskExecutionResumeId) {
            return false;
        }

        Long lastResumedTaskExecutionId = MapUtils.getLong(
            job.getMetadata(), MetadataConstants.LAST_RESUMED_TASK_EXECUTION_ID);

        return lastResumedTaskExecutionId == null || lastResumedTaskExecutionId < issuingTaskExecutionId;
    }

    private static List<String> getConsumedApprovalIds(Job job) {
        Object consumedApprovalIds = job.getMetadata(MetadataConstants.CONSUMED_APPROVAL_IDS);

        if (!(consumedApprovalIds instanceof Collection<?> consumedApprovalIdCollection)) {
            return List.of();
        }

        List<String> consumedApprovalIdStrings = new ArrayList<>();

        for (Object consumedApprovalId : consumedApprovalIdCollection) {
            consumedApprovalIdStrings.add(String.valueOf(consumedApprovalId));
        }

        return consumedApprovalIdStrings;
    }

    private <T> T callInTenantTransaction(JobResumeId jobResumeId, TransactionCallback<T> transactionCallback) {
        return TenantContext.callWithTenantId(
            jobResumeId.getTenantId(),
            () -> Objects.requireNonNull(transactionOperations.execute(transactionCallback)));
    }

    private @Nullable JobResumeId parseSignedJobResumeId(String id) {
        if (!isVerifiedSignedToken(id)) {
            return null;
        }

        Optional<String> innerTokenOptional = resolveInnerToken(id);

        return innerTokenOptional.isEmpty() ? null : parseJobResumeId(innerTokenOptional.get());
    }

    private Optional<ApprovalId> parseSignedApprovalId(String token) {
        ApprovalTokens approvalTokens = approvalTokensProvider.getIfAvailable();

        if (approvalTokens == null) {
            return Optional.empty();
        }

        Optional<String> innerTokenOptional = approvalTokens.parseSignedToken(token);

        if (innerTokenOptional.isEmpty()) {
            return Optional.empty();
        }

        try {
            return Optional.of(ApprovalId.parse(innerTokenOptional.get()));
        } catch (IllegalArgumentException | IndexOutOfBoundsException exception) {
            return Optional.empty();
        }
    }

    private boolean isVerifiedSignedToken(String id) {
        ApprovalTokens approvalTokens = approvalTokensProvider.getIfAvailable();

        if (approvalTokens == null) {
            return false;
        }

        Optional<String> innerTokenOptional = approvalTokens.parseSignedToken(id);

        return innerTokenOptional.isPresent();
    }

    private String unwrapSignedToken(String id) {
        ApprovalTokens approvalTokens = approvalTokensProvider.getIfAvailable();

        if (approvalTokens == null) {
            return id;
        }

        Optional<String> innerTokenOptional = approvalTokens.parseSignedToken(id);

        return innerTokenOptional.orElse(id);
    }

    private Optional<String> resolveInnerToken(String id) {
        ApprovalTokens approvalTokens = approvalTokensProvider.getIfAvailable();

        if (approvalTokens == null) {
            return Optional.of(id);
        }

        return approvalTokens.resolveInnerToken(id);
    }

    private Map<String, Object> normalizeResumeData(
        Job job, @Nullable Map<String, Object> data, @Nullable String approvedBy, ResumeMode resumeMode) {

        Map<String, Object> resumeData = data == null ? new HashMap<>() : new HashMap<>(data);
        boolean question = JobSuspends.isSuspendedForQuestion(job);

        if (question) {
            resumeData.remove(APPROVED);
            resumeData.remove(APPROVED_BY);
            resumeData.remove(QuestionFormInputs.ANSWERED_BY);
        } else if (JobSuspends.isSuspendedForApproval(job)) {
            resumeData.remove(APPROVED_BY);
        }

        if (resumeMode == ResumeMode.STREAMING && isApprovalSuspendUnreadable(job)) {
            return resumeData;
        }

        if (approvedBy != null && !approvedBy.isBlank()) {
            resumeData.put(question ? QuestionFormInputs.ANSWERED_BY : APPROVED_BY, approvedBy);
        }

        return resumeData;
    }

    private void incrementApprovalResolutionCounter(Map<String, Object> data) {
        if (!data.containsKey(APPROVED)) {
            return;
        }

        MeterRegistry meterRegistry = meterRegistryObjectProvider.getIfAvailable();

        if (meterRegistry == null) {
            return;
        }

        meterRegistry.counter(APPROVAL_RESOLUTION_METRIC_NAME, APPROVED, String.valueOf(data.get(APPROVED)))
            .increment();
    }

    private boolean isSuspendExpired(Job job) {
        Long taskExecutionResumeId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return false;
        }

        Optional<TaskExecution> taskExecutionOptional = taskExecutionService.fetchTaskExecution(taskExecutionResumeId);

        if (taskExecutionOptional.isEmpty()) {
            log.warn(
                "Rejected resume for job {}: its suspended task execution {} no longer exists", job.getId(),
                taskExecutionResumeId);

            return true;
        }

        TaskExecution taskExecution = taskExecutionOptional.get();

        try {
            Instant expiresAt = SuspendUtils.extractSuspendExpiresAt(taskExecution.getMetadata());

            return expiresAt != null && expiresAt.isBefore(Instant.now());
        } catch (RuntimeException exception) {
            log.warn(
                "Rejected resume for job {}: the suspend expiry of task execution {} is unreadable", job.getId(),
                taskExecutionResumeId, exception);

            return true;
        }
    }

    private void incrementApprovalExpiredCounter(String source) {
        MeterRegistry meterRegistry = meterRegistryObjectProvider.getIfAvailable();

        if (meterRegistry == null) {
            return;
        }

        meterRegistry.counter("bytechef_approval_expired", "source", source)
            .increment();
    }

    private void consumeJobResumeId(Job job) {
        consumeJobResumeId(job, Map.of());
    }

    private void consumeJobResumeId(Job job, Map<String, Object> additionalMetadata) {
        markJobResumeIdConsumed(job, additionalMetadata);

        jobService.update(job);
    }

    private static void markJobResumeIdConsumed(Job job, Map<String, Object> additionalMetadata) {
        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, job.getMetadata(MetadataConstants.JOB_RESUME_ID));

        Object taskExecutionResumeId = job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId != null) {
            jobMetadata.put(MetadataConstants.LAST_RESUMED_TASK_EXECUTION_ID, taskExecutionResumeId);
        }

        jobMetadata.putAll(additionalMetadata);

        job.setMetadata(jobMetadata);
    }

    private static @Nullable JobResumeOutcome getRejectedOutcome(Job job, JobResumeId jobResumeId) {
        String consumedJobResumeIdString = (String) job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID);

        if (jobResumeId.matches(consumedJobResumeIdString)) {
            log.debug("Job {} was already resumed with this resume id", jobResumeId.getJobId());

            return JobResumeOutcome.GONE;
        }

        JobResumeOutcome statusOutcome = getStatusRejectedOutcome(job);

        if (statusOutcome != null) {
            return statusOutcome;
        }

        String storedJobResumeIdString = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (!jobResumeId.matches(storedJobResumeIdString)) {
            log.warn("Resume token does not match stored value for job {}", jobResumeId.getJobId());

            return JobResumeOutcome.INVALID_ID;
        }

        return null;
    }

    private static @Nullable JobResumeOutcome getStatusRejectedOutcome(Job job) {
        Job.Status status = job.getStatus();

        if (status == Job.Status.CREATED || status == Job.Status.STARTED) {
            log.debug("Job {} has not been suspended yet; status is {}", job.getId(), status);

            return JobResumeOutcome.NOT_YET_SUSPENDED;
        }

        if (status == Job.Status.FAILED) {
            if (JobSuspends.isApprovalExpired(job)) {
                log.warn("Cannot resume job {}; its pending approval expired", job.getId());

                return JobResumeOutcome.GONE;
            }

            log.warn("Cannot resume job {}; it failed", job.getId());

            return JobResumeOutcome.JOB_FAILED;
        }

        if (status != Job.Status.WAITING) {
            log.warn("Cannot resume job {}; status is {}", job.getId(), status);

            return JobResumeOutcome.GONE;
        }

        return null;
    }

    @SuppressFBWarnings("CRLF_INJECTION_LOGS")
    private static @Nullable JobResumeId parseJobResumeId(String id) {
        try {
            return JobResumeId.parse(id);
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn("Invalid resume id: {}", id.replaceAll("[\\r\\n]", ""));

            return null;
        }
    }

    private enum ResumeMode {
        DEFAULT, RESTRICTED, STREAMING
    }

    private sealed interface ChannelAnswer permits IndexedAnswers, TypedReply {
    }

    private record CancelledSuspend(List<Long> subflowJobIds) {
    }

    @SuppressFBWarnings("EI")
    private record IndexedAnswers(Map<Integer, List<Integer>> choices, Map<Integer, String> texts)
        implements ChannelAnswer {
    }

    private record TypedReply(String text) implements ChannelAnswer {
    }
}
