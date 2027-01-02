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
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatPauseHandler {

    private static final int MAX_DEPTH = 20;

    private final AppChatJobStopper appChatJobStopper;
    private final AppConversationService appConversationService;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public AppChatPauseHandler(
        AppChatJobStopper appChatJobStopper, AppConversationService appConversationService, JobService jobService) {

        this.appChatJobStopper = appChatJobStopper;
        this.appConversationService = appConversationService;
        this.jobService = jobService;
    }

    public void handleWait(Job job) {
        AppConversationEndReason endReason = getEndReason(job);

        if (endReason == null) {
            return;
        }

        fetchAnswerAbove(job).ifPresent(answer -> stopAnswer(answer, endReason));
    }

    public boolean stopAnswerThatWaits(AppConversationMessage answer, Job job) {
        AppConversationEndReason endReason = findEndReason(job, MAX_DEPTH, new HashSet<>());

        if (endReason == null) {
            return false;
        }

        stopAnswer(answer, endReason);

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

    private @Nullable AppConversationEndReason findEndReason(Job job, int remainingDepth, Set<Long> visitedJobIds) {
        if (remainingDepth < 0 || !visitedJobIds.add(job.getId())) {
            return null;
        }

        AppConversationEndReason endReason = getEndReason(job);

        if (endReason != null) {
            return endReason;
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

            AppConversationEndReason calledEndReason = findEndReason(calledJob, remainingDepth - 1, visitedJobIds);

            if (calledEndReason != null) {
                return calledEndReason;
            }
        }

        return null;
    }

    private List<Long> getCalledJobIds(Job job) {
        List<Long> subflowJobIds = JobSuspends.fetchRunningSubflowJobIds(job);

        return subflowJobIds.isEmpty() ? jobService.getChildJobIds(Objects.requireNonNull(job.getId())) : subflowJobIds;
    }

    private static @Nullable AppConversationEndReason getEndReason(Job job) {
        if (JobSuspends.isAwaitingSubflow(job)) {
            return null;
        }

        if (JobSuspends.isAwaitingQuestion(job) || JobSuspends.isAwaitingQuestionInStream(job)) {
            return AppConversationEndReason.QUESTION;
        }

        if (JobSuspends.isAwaitingApproval(job) || WorkflowCallResults.isPendingApproval(job)) {
            return AppConversationEndReason.APPROVAL;
        }

        return null;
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
