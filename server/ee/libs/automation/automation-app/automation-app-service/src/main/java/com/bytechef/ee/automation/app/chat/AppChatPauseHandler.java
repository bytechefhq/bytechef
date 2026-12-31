/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatPauseHandler {

    private static final Logger log = LoggerFactory.getLogger(AppChatPauseHandler.class);

    private static final int MAX_DEPTH = 20;
    private static final Duration RESUME_TIME_LIMIT = Duration.ofMinutes(1);

    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatJobStopper appChatJobStopper;
    private final AppChatRequestReader appChatRequestReader;
    private final AppConversationRequestService appConversationRequestService;
    private final AppConversationService appConversationService;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public AppChatPauseHandler(
        AppChatAnswerRegistry appChatAnswerRegistry, AppChatJobStopper appChatJobStopper,
        AppChatRequestReader appChatRequestReader, AppConversationRequestService appConversationRequestService,
        AppConversationService appConversationService, JobService jobService) {

        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatJobStopper = appChatJobStopper;
        this.appChatRequestReader = appChatRequestReader;
        this.appConversationRequestService = appConversationRequestService;
        this.appConversationService = appConversationService;
        this.jobService = jobService;
    }

    public void handleWait(Job job) {
        if (isWaitingWithoutResumeId(job)) {
            fetchAnswerAbove(job).ifPresent(answer -> stopAnswer(answer, AppConversationEndReason.APPROVAL));

            return;
        }

        if (AppChatRequestReader.isWaitingForPerson(job)) {
            appConversationService.fetchAnswerByJobId(Objects.requireNonNull(job.getId()))
                .filter(answer -> answer.getState() == AppConversationMessageState.RUNNING)
                .filter(answer -> answer.getEndReason() == null)
                .ifPresent(answer -> openRequest(answer, job));
        }
    }

    public boolean handleWaitOfAnswer(AppConversationMessage answer, Job job) {
        Job waitingJob = findWaitingJob(job, MAX_DEPTH, new HashSet<>());

        if (waitingJob == null) {
            return false;
        }

        if (isWaitingWithoutResumeId(waitingJob)) {
            stopAnswer(answer, AppConversationEndReason.APPROVAL);
        } else if (Objects.equals(waitingJob.getId(), job.getId())) {
            openRequest(answer, job);

            if (!appConversationRequestService.hasRequest(answer.getId(), getFingerprint(job))) {
                stopAnswer(
                    answer,
                    JobSuspends.isAwaitingApproval(job)
                        ? AppConversationEndReason.APPROVAL : AppConversationEndReason.QUESTION);
            }
        } else {
            appConversationService.updateLastWaitedDate(answer.getId(), Instant.now());
        }

        return true;
    }

    private Optional<AppConversationMessage> fetchAnswerAbove(Job job) {
        Optional<Job> jobOptional = Optional.of(job);

        for (int depth = 0; depth <= MAX_DEPTH && jobOptional.isPresent(); depth++) {
            Job currentJob = jobOptional.get();

            Optional<AppConversationMessage> answerOptional = appConversationService.fetchAnswerByJobId(
                Objects.requireNonNull(currentJob.getId()));

            if (answerOptional.isPresent()) {
                return answerOptional.filter(answer -> answer.getState() == AppConversationMessageState.RUNNING);
            }

            jobOptional = fetchCallingJob(currentJob);
        }

        return Optional.empty();
    }

    private Optional<Job> fetchCallingJob(Job job) {
        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        if (agentSubflowLinkOptional.isPresent()) {
            AgentSubflowLink agentSubflowLink = agentSubflowLinkOptional.get();

            return jobService.fetchJob(agentSubflowLink.agentJobId());
        }

        Long parentTaskExecutionId = job.getParentTaskExecutionId();

        return parentTaskExecutionId == null
            ? Optional.empty() : jobService.fetchTaskExecutionJob(parentTaskExecutionId);
    }

    private @Nullable Job findWaitingJob(Job job, int remainingDepth, Set<Long> visitedJobIds) {
        if (remainingDepth < 0 || !visitedJobIds.add(job.getId())) {
            return null;
        }

        if (isWaitingWithoutResumeId(job) || AppChatRequestReader.isWaitingForPerson(job)) {
            return job;
        }

        if (job.getStatus() != Job.Status.STARTED && job.getStatus() != Job.Status.WAITING) {
            return null;
        }

        for (long calledJobId : getCalledJobIds(job)) {
            Job calledJob = jobService.fetchJob(calledJobId)
                .orElse(null);

            if (calledJob == null) {
                continue;
            }

            Job waitingJob = findWaitingJob(calledJob, remainingDepth - 1, visitedJobIds);

            if (waitingJob != null) {
                return waitingJob;
            }
        }

        return null;
    }

    private List<Long> getCalledJobIds(Job job) {
        List<Long> subflowJobIds = JobSuspends.fetchRunningSubflowJobIds(job);

        return subflowJobIds.isEmpty() ? jobService.getChildJobIds(Objects.requireNonNull(job.getId())) : subflowJobIds;
    }

    private static String getFingerprint(Job job) {
        return AppChatRequestReader.fetchFingerprint(job)
            .orElseThrow();
    }

    private static boolean isWaitingWithoutResumeId(Job job) {
        return WorkflowCallResults.isPendingApproval(job) && !JobSuspends.isAwaitingApproval(job);
    }

    private void openRequest(AppConversationMessage answer, Job job) {
        long answerId = answer.getId();
        Instant now = Instant.now();
        String fingerprint = getFingerprint(job);

        appConversationService.updateLastWaitedDate(answerId, now);

        int closedRequestCount = appConversationRequestService.closeOtherRequests(answerId, fingerprint);

        boolean opened = appConversationRequestService.hasRequest(answerId, fingerprint)
            ? appConversationRequestService.reopenRequest(answerId, fingerprint, now.minus(RESUME_TIME_LIMIT))
            : storeRequest(answer, job);

        if (opened || closedRequestCount > 0) {
            appChatAnswerRegistry.showRequests(answerId);
        }
    }

    private boolean storeRequest(AppConversationMessage answer, Job job) {
        Optional<AppConversationRequest> appConversationRequestOptional = appChatRequestReader.read(answer, job);

        if (appConversationRequestOptional.isEmpty()) {
            return false;
        }

        try {
            appConversationRequestService.open(appConversationRequestOptional.get());

            return true;
        } catch (DuplicateKeyException duplicateKeyException) {
            log.debug("The request of answer {} is stored already", answer.getId(), duplicateKeyException);

            return false;
        }
    }

    private void stopAnswer(AppConversationMessage answer, AppConversationEndReason endReason) {
        Long jobId = answer.getJobId();

        if (jobId == null) {
            return;
        }

        appConversationService.updateEndReason(answer.getId(), endReason);

        appChatJobStopper.stop(jobId);
    }
}
