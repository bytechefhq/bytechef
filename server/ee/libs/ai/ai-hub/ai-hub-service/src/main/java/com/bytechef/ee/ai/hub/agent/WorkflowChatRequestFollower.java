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
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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

    private static final String APPROVAL_TASK_COMPONENT_NAME = "approvalTask";
    private static final String CHAT_COMPONENT_NAME = "chat";
    private static final String FIRST_REQUEST_TITLE = "The workflow needs an answer";
    private static final int MAX_LOOKED_AT_JOBS = 200;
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

    public Optional<Map<String, Object>> fetchWaitingRequest(String threadId, long jobId) {
        Optional<Job> jobOptional = jobService.fetchJob(jobId);

        if (jobOptional.isEmpty() || isEnded(jobOptional.get())) {
            return Optional.empty();
        }

        List<OpenRequest> openRequests = workflowChatHistory.getOpenRequests(threadId);

        for (Job waitingJob : getJobsWaitingForPerson(jobOptional.get())) {
            String jobResumeId = getJobResumeId(waitingJob);

            if (!isAlreadyInChat(jobResumeId, openRequests)) {
                return fetchRequest(waitingJob, jobResumeId, FIRST_REQUEST_TITLE, Instant.now());
            }
        }

        return Optional.empty();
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

    private Optional<Map<String, Object>> fetchRequest(
        Job job, String jobResumeId, String title, Instant requestedAt) {

        Map<String, ?> suspendedMetadata = fetchSuspendedMetadata(job);

        List<String> deliveredChannels = SuspendUtils.extractDeliveredChannels(suspendedMetadata);
        Instant expiresAt = SuspendUtils.extractSuspendExpiresAt(suspendedMetadata);

        Map<String, Object> request = toRequest(job, title, requestedAt, expiresAt);

        if (!deliveredChannels.contains(CHAT_COMPONENT_NAME)) {
            request.put(WorkflowChatHistory.ASKED_IN, toAskedIn(deliveredChannels));
            request.put(WorkflowChatHistory.ASKED_JOB_ID, job.getId());
            request.put(ApprovalChannelFunction.RESUME_ID, toNoticeId(jobResumeId));

            return Optional.of(request);
        }

        if (publicUrl == null || publicUrl.isBlank()) {
            return Optional.empty();
        }

        return ApprovalFormUrls.buildResumeToken(jobResumeId, approvalTokens, expiresAt)
            .map(token -> {
                request.put("formUrl", ApprovalFormUrls.toFormUrl(publicUrl, token));
                request.put(ApprovalChannelFunction.RESUME_ID, token);
                request.put(ApprovalChannelFunction.RESUME_URL, ApprovalFormUrls.toResumeUrl(publicUrl, token));

                addRespondentsAsked(request, job, token, suspendedMetadata);

                return request;
            });
    }

    private Optional<Job> fetchAskedJob(Job job, long askedJobId) {
        return askedJobId == Objects.requireNonNull(job.getId()) ? Optional.of(job) : jobService.fetchJob(askedJobId);
    }

    private static String getJobResumeId(Job job) {
        return (String) Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID));
    }

    private List<Job> getJobsWaitingForPerson(Job job) {
        List<Job> waitingJobs = new ArrayList<>();
        Set<Long> seenJobIds = new HashSet<>();
        Deque<Job> remainingJobs = new ArrayDeque<>();

        boolean limitReached = false;

        seenJobIds.add(job.getId());
        remainingJobs.add(job);

        while (!remainingJobs.isEmpty()) {
            Job currentJob = remainingJobs.remove();

            if (isWaitingForPerson(currentJob)) {
                waitingJobs.add(currentJob);
            }

            for (Job calledJob : getUnfinishedCalledJobs(currentJob)) {
                if (seenJobIds.contains(calledJob.getId())) {
                    continue;
                }

                if (seenJobIds.size() >= MAX_LOOKED_AT_JOBS) {
                    limitReached = true;

                    break;
                }

                seenJobIds.add(calledJob.getId());
                remainingJobs.add(calledJob);
            }
        }

        if (limitReached) {
            log.warn(
                "Run {} has more than {} unfinished workflows, so a request may be missing in its chat", job.getId(),
                MAX_LOOKED_AT_JOBS);
        }

        return waitingJobs;
    }

    private List<Job> getUnfinishedCalledJobs(Job job) {
        List<Job> calledJobs = new ArrayList<>(
            jobService.getUnfinishedChildJobs(Objects.requireNonNull(job.getId()), MAX_LOOKED_AT_JOBS));

        Set<Long> calledJobIds = calledJobs.stream()
            .map(Job::getId)
            .collect(Collectors.toSet());

        for (long subflowJobId : JobSuspends.fetchRunningSubflowJobIds(job)) {
            if (calledJobIds.add(subflowJobId)) {
                jobService.fetchJob(subflowJobId)
                    .filter(subflowJob -> !isEnded(subflowJob))
                    .ifPresent(calledJobs::add);
            }
        }

        return calledJobs;
    }

    private boolean isAlreadyInChat(String jobResumeId, List<OpenRequest> openRequests) {
        return openRequests.stream()
            .anyMatch(openRequest -> isRequestFor(openRequest, jobResumeId));
    }

    private static boolean isEnded(Job job) {
        return switch (job.getStatus()) {
            case CANCELLED, COMPLETED, FAILED, PAYMENT_REQUIRED, STOPPED -> true;
            case CREATED, STARTED, WAITING -> false;
        };
    }

    private boolean isRequestFor(OpenRequest openRequest, @Nullable String jobResumeId) {
        if (jobResumeId == null) {
            return false;
        }

        if (openRequest.askedJobId() != null) {
            return toNoticeId(jobResumeId).equals(openRequest.resumeId());
        }

        return approvalTokens.resolveJobResumeIdForComparison(openRequest.token())
            .filter(askedJobResumeId -> askedJobResumeId.matches(jobResumeId))
            .isPresent();
    }

    private boolean isUsed(Job job, OpenRequest openRequest) {
        if (isEnded(job)) {
            return true;
        }

        boolean used = Stream.of(
            MetadataConstants.CONSUMED_JOB_RESUME_ID, MetadataConstants.CANCELLED_JOB_RESUME_ID,
            MetadataConstants.EXPIRED_JOB_RESUME_ID)
            .anyMatch(key -> isRequestFor(openRequest, (String) job.getMetadata(key)));

        if (used || openRequest.askedJobId() == null) {
            return used;
        }

        return JobSuspends.getJobResumeIds(job)
            .stream()
            .noneMatch(jobResumeId -> isRequestFor(openRequest, jobResumeId));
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

            if (nextRequestId != null && nextRequest != null) {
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

    private static String toAskedIn(List<String> deliveredChannels) {
        return deliveredChannels.contains(APPROVAL_TASK_COMPONENT_NAME)
            ? WorkflowChatHistory.ASKED_IN_APPROVAL_TASKS : WorkflowChatHistory.ASKED_IN_ELSEWHERE;
    }

    private static String toNoticeId(String jobResumeId) {
        UUID noticeId = UUID.nameUUIDFromBytes(jobResumeId.getBytes(StandardCharsets.UTF_8));

        return noticeId.toString();
    }

    private static Map<String, Object> toRequest(
        Job job, String title, Instant requestedAt, @Nullable Instant expiresAt) {

        Map<String, Object> request = new HashMap<>();

        request.put(ApprovalChannelFunction.FORM_TITLE, title);
        request.put("hasInputs", true);
        request.put(ApprovalRequestEvents.REQUESTED_AT, requestedAt.toString());

        if (expiresAt != null) {
            request.put(ApprovalChannelFunction.EXPIRES_AT, expiresAt.toString());
        }

        if (JobSuspends.isAwaitingQuestion(job)) {
            request.put(ApprovalChannelFunction.REQUEST_KIND, ApprovalChannelFunction.REQUEST_KIND_QUESTION);
        }

        return request;
    }

    private Outcome toUnfinished(
        Job job, OpenRequest openRequest, List<OpenRequest> openRequests, Instant lookedAt) {

        Long askedJobId = openRequest.askedJobId();

        if (askedJobId == null) {
            askedJobId = approvalTokens.resolveJobResumeIdForComparison(openRequest.token())
                .map(JobResumeId::getJobId)
                .orElse(null);
        }

        if (askedJobId == null) {
            return OPEN;
        }

        Optional<Job> askedJobOptional = fetchAskedJob(job, askedJobId);

        if (askedJobOptional.isPresent() && !isUsed(askedJobOptional.get(), openRequest)) {
            return OPEN;
        }

        List<Job> waitingJobs = getJobsWaitingForPerson(job)
            .stream()
            .filter(waitingJob -> !isRequestFor(openRequest, getJobResumeId(waitingJob)))
            .toList();

        if (waitingJobs.isEmpty()) {
            return WORKING;
        }

        for (Job waitingJob : waitingJobs) {
            String jobResumeId = getJobResumeId(waitingJob);

            if (!isAlreadyInChat(jobResumeId, openRequests)) {
                return fetchRequest(waitingJob, jobResumeId, NEXT_REQUEST_TITLE, lookedAt)
                    .map(nextRequest -> new Outcome(State.CLOSED, null, null, jobResumeId, nextRequest))
                    .orElse(WORKING);
            }
        }

        return toClosed(null);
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
