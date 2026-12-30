/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.ClosedRun;
import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.OpenRequest;
import com.bytechef.ee.ai.hub.domain.WorkflowChatRequestUpdate;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.platform.ai.approval.ApprovalRequestEvents;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.workflow.execution.JobReplies;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class WorkflowChatRequestFollower {

    private static final Logger log = LoggerFactory.getLogger(WorkflowChatRequestFollower.class);

    private static final String CHAT_COMPONENT_NAME = "chat";
    private static final String NEXT_REQUEST_TITLE = "The workflow needs another answer";
    private static final Outcome OPEN = new Outcome(State.OPEN, null, null, null, null);
    private static final Outcome WORKING = new Outcome(State.WORKING, null, null, null, null);

    private final ApprovalTaskFacade approvalTaskFacade;
    private final ApprovalTokens approvalTokens;
    private final InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private final JobService jobService;
    private final @Nullable String publicUrl;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final WorkflowChatHistory workflowChatHistory;

    @SuppressFBWarnings("EI")
    public WorkflowChatRequestFollower(
        AiHubSessionMemory aiHubSessionMemory, ApprovalTaskFacade approvalTaskFacade, ApprovalTokens approvalTokens,
        InFlightAiHubRunRegistry inFlightAiHubRunRegistry, JobService jobService, JsonMapper jsonMapper,
        @Nullable String publicUrl, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

        this.approvalTaskFacade = approvalTaskFacade;
        this.approvalTokens = approvalTokens;
        this.inFlightAiHubRunRegistry = inFlightAiHubRunRegistry;
        this.jobService = jobService;
        this.publicUrl = publicUrl;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.workflowChatHistory = new WorkflowChatHistory(aiHubSessionMemory, jsonMapper);
    }

    public WorkflowChatRequestUpdate follow(String threadId) {
        List<OpenRequest> openRequests = workflowChatHistory.getOpenRequests(threadId);

        Look look = new Look(Instant.now(), new HashMap<>());
        Set<String> workingResumeIds = new HashSet<>();
        boolean closable = false;

        for (OpenRequest openRequest : openRequests) {
            Outcome outcome = decide(openRequest, openRequests, look);

            if (outcome.state() == State.WORKING) {
                workingResumeIds.add(openRequest.resumeId());
            } else if (outcome.state() == State.CLOSED) {
                closable = true;
            }
        }

        if (closable && store(threadId, look)) {
            openRequests = workflowChatHistory.getOpenRequests(threadId);
        }

        return toUpdate(threadId, openRequests, workingResumeIds);
    }

    private Outcome decide(OpenRequest openRequest, List<OpenRequest> openRequests, Look look) {
        Long jobId = openRequest.jobId();

        if (jobId == null) {
            return OPEN;
        }

        try {
            Map<Long, Optional<Job>> jobs = look.jobs();

            Optional<Job> jobOptional = jobs.computeIfAbsent(jobId, jobService::fetchJob);

            if (jobOptional.isEmpty()) {
                return toClosed(ClosedRun.ENDED);
            }

            Job job = jobOptional.get();

            return switch (job.getStatus()) {
                case CANCELLED, FAILED, PAYMENT_REQUIRED, STOPPED -> toClosed(ClosedRun.ENDED);
                case COMPLETED -> toFinished(jobId, openRequest);
                case CREATED, STARTED, WAITING -> toUnfinished(job, openRequest, openRequests, look.startedAt());
            };
        } catch (RuntimeException exception) {
            log.warn("Failed to look at the run {} of an open workflow-chat request", jobId, exception);

            return OPEN;
        }
    }

    private Optional<String> fetchAnswer(long jobId, OpenRequest openRequest) {
        List<TaskExecution> taskExecutions = taskExecutionService.getJobTaskExecutions(jobId);

        return JobReplies.fetchAnswer(
            taskExecutions, openRequest.requestedAt(), taskFileStorage::readTaskExecutionOutput);
    }

    private void addRespondentsAsked(
        Map<String, Object> nextRequest, Job job, String token, Map<String, ?> suspendedMetadata) {

        Optional<List<Respondent>> respondentsOptional = SuspendUtils.extractRespondents(suspendedMetadata);

        if (respondentsOptional.isEmpty() || !JobSuspends.isAwaitingApproval(job)) {
            return;
        }

        RespondentApprovalTasks respondentApprovalTasks = approvalTaskFacade.fetchRespondentApprovalTasks(
            token, toEmails(respondentsOptional.get()));

        if (respondentApprovalTasks == RespondentApprovalTasks.NOT_NEEDED) {
            return;
        }

        nextRequest.put(
            ApprovalRequestEvents.RESPONDENTS_ASKED, respondentApprovalTasks == RespondentApprovalTasks.CREATED);

        if (respondentApprovalTasks == RespondentApprovalTasks.NO_ACCOUNT) {
            nextRequest.remove("formUrl");
        }
    }

    private Map<String, ?> fetchSuspendedMetadata(Job job) {
        Long taskExecutionId = MapUtils.getLong(job.getMetadata(), MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionId == null) {
            return Map.of();
        }

        TaskExecution taskExecution = taskExecutionService.getTaskExecution(taskExecutionId);

        return taskExecution.getMetadata();
    }

    private Optional<Map<String, Object>> fetchNextRequest(
        Job job, String currentJobResumeId, Map<String, ?> suspendedMetadata, Instant requestedAt) {

        if (publicUrl == null || publicUrl.isBlank()) {
            return Optional.empty();
        }

        Instant expiresAt = SuspendUtils.extractSuspendExpiresAt(suspendedMetadata);

        return ApprovalFormUrls.buildResumeToken(currentJobResumeId, approvalTokens, expiresAt)
            .map(token -> {
                Map<String, Object> nextRequest = toNextRequest(job, token, publicUrl, requestedAt, expiresAt);

                addRespondentsAsked(nextRequest, job, token, suspendedMetadata);

                return nextRequest;
            });
    }

    private boolean isAlreadyInChat(String currentJobResumeId, List<OpenRequest> openRequests) {
        return openRequests.stream()
            .map(openRequest -> approvalTokens.resolveJobResumeIdForComparison(openRequest.token()))
            .flatMap(Optional::stream)
            .anyMatch(jobResumeId -> jobResumeId.matches(currentJobResumeId));
    }

    private static boolean isUsed(Job job, JobResumeId jobResumeId) {
        return jobResumeId.matches((String) job.getMetadata(MetadataConstants.CONSUMED_JOB_RESUME_ID)) ||
            jobResumeId.matches((String) job.getMetadata(MetadataConstants.CANCELLED_JOB_RESUME_ID)) ||
            jobResumeId.matches((String) job.getMetadata(MetadataConstants.EXPIRED_JOB_RESUME_ID));
    }

    private static boolean isWaitingForPerson(Job job) {
        return JobSuspends.isAwaitingApproval(job) || JobSuspends.isAwaitingQuestion(job);
    }

    private boolean store(String threadId, Look look) {
        Optional<InFlightRun> runOptional = inFlightAiHubRunRegistry.tryStart(threadId, null);

        if (runOptional.isEmpty()) {
            return false;
        }

        InFlightRun run = runOptional.get();

        try {
            for (OpenRequest openRequest : workflowChatHistory.getOpenRequests(threadId)) {
                store(threadId, openRequest, look);
            }
        } finally {
            run.complete();
        }

        return true;
    }

    private void store(String threadId, OpenRequest openRequest, Look look) {
        Long jobId = openRequest.jobId();
        String resumeId = openRequest.resumeId();

        try {
            Outcome outcome = decide(openRequest, workflowChatHistory.getOpenRequests(threadId), look);

            if (jobId == null || outcome.state() != State.CLOSED) {
                return;
            }

            String answer = outcome.answer();

            if (answer != null) {
                workflowChatHistory.appendAnswer(threadId, resumeId, jobId, answer);
            }

            Map<String, Object> nextRequest = outcome.nextRequest();
            String nextRequestId = outcome.nextRequestId();

            if (nextRequestId != null && nextRequest == null) {
                workflowChatHistory.appendWaitingMessage(threadId, nextRequestId);
            } else if (nextRequestId != null) {
                workflowChatHistory.appendRequest(threadId, nextRequestId, nextRequest, jobId);
            }

            workflowChatHistory.closeRequest(threadId, resumeId, outcome.closedRun());
        } catch (RuntimeException exception) {
            log.warn("Failed to close a workflow-chat request of run {} for threadId {}", jobId, threadId, exception);
        }
    }

    private static List<String> toEmails(List<Respondent> respondents) {
        return respondents.stream()
            .filter(respondent -> respondent.place() == Place.BYTECHEF)
            .map(Respondent::id)
            .toList();
    }

    private static Outcome toClosed(@Nullable ClosedRun closedRun) {
        return new Outcome(State.CLOSED, closedRun, null, null, null);
    }

    private Outcome toFinished(long jobId, OpenRequest openRequest) {
        return fetchAnswer(jobId, openRequest)
            .map(answer -> new Outcome(State.CLOSED, null, answer, null, null))
            .orElseGet(() -> toClosed(ClosedRun.FINISHED));
    }

    private static Map<String, Object> toNextRequest(
        Job job, String token, String publicUrl, Instant requestedAt, @Nullable Instant expiresAt) {

        Map<String, Object> nextRequest = new HashMap<>();

        nextRequest.put(ApprovalChannelFunction.FORM_TITLE, NEXT_REQUEST_TITLE);
        nextRequest.put("formUrl", ApprovalFormUrls.toFormUrl(publicUrl, token));
        nextRequest.put("hasInputs", true);
        nextRequest.put(ApprovalRequestEvents.REQUESTED_AT, requestedAt.toString());
        nextRequest.put(ApprovalChannelFunction.RESUME_ID, token);
        nextRequest.put(ApprovalChannelFunction.RESUME_URL, ApprovalFormUrls.toResumeUrl(publicUrl, token));

        if (expiresAt != null) {
            nextRequest.put(ApprovalChannelFunction.EXPIRES_AT, expiresAt.toString());
        }

        if (JobSuspends.isAwaitingQuestion(job)) {
            nextRequest.put(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION);
        }

        return nextRequest;
    }

    private Outcome toUnfinished(
        Job job, OpenRequest openRequest, List<OpenRequest> openRequests, Instant lookedAt) {

        Optional<JobResumeId> jobResumeIdOptional =
            approvalTokens.resolveJobResumeIdForComparison(openRequest.token());

        if (jobResumeIdOptional.isEmpty()) {
            return OPEN;
        }

        JobResumeId jobResumeId = jobResumeIdOptional.get();

        if (!isUsed(job, jobResumeId)) {
            return OPEN;
        }

        String currentJobResumeId = (String) job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        if (currentJobResumeId == null || jobResumeId.matches(currentJobResumeId) || !isWaitingForPerson(job)) {
            return WORKING;
        }

        if (isAlreadyInChat(currentJobResumeId, openRequests)) {
            return toClosed(null);
        }

        Map<String, ?> suspendedMetadata = fetchSuspendedMetadata(job);

        List<String> deliveredChannels = SuspendUtils.extractDeliveredChannels(suspendedMetadata);

        if (!deliveredChannels.contains(CHAT_COMPONENT_NAME)) {
            return new Outcome(State.CLOSED, null, null, currentJobResumeId, null);
        }

        return fetchNextRequest(job, currentJobResumeId, suspendedMetadata, lookedAt)
            .map(nextRequest -> new Outcome(State.CLOSED, null, null, currentJobResumeId, nextRequest))
            .orElse(WORKING);
    }

    private WorkflowChatRequestUpdate toUpdate(
        String threadId, List<OpenRequest> openRequests, Set<String> workingResumeIds) {

        List<String> openResumeIds = new ArrayList<>();
        List<String> stillWorkingResumeIds = new ArrayList<>();

        for (OpenRequest openRequest : openRequests) {
            if (openRequest.jobId() == null) {
                continue;
            }

            if (workingResumeIds.contains(openRequest.resumeId())) {
                stillWorkingResumeIds.add(openRequest.resumeId());
            } else {
                openResumeIds.add(openRequest.resumeId());
            }
        }

        return new WorkflowChatRequestUpdate(
            List.copyOf(workflowChatHistory.getClosedResumeIds(threadId)), openResumeIds, stillWorkingResumeIds);
    }

    private enum State {
        CLOSED, OPEN, WORKING
    }

    private record Look(Instant startedAt, Map<Long, Optional<Job>> jobs) {
    }

    private record Outcome(
        State state, @Nullable ClosedRun closedRun, @Nullable String answer,
        @Nullable String nextRequestId, @Nullable Map<String, Object> nextRequest) {
    }
}
