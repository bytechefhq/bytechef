/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.task.domain.RespondentApprovalTasks;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry.InFlightRun;
import com.bytechef.ee.ai.hub.agent.WorkflowChatHistory.OpenRequest;
import com.bytechef.ee.ai.hub.domain.WorkflowChatRequestUpdate;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionPlan;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class WorkflowChatRequestFollowerTest {

    private static final long CALLED_JOB_ID = 78L;
    private static final long JOB_ID = 77L;
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();
    private static final String PUBLIC_URL = "https://bytechef.example.com";
    private static final long TASK_EXECUTION_ID = 5L;
    private static final String TENANT_ID = "public";
    private static final String THREAD_ID = "00000000-0000-0000-0000-00000000004e";

    private final String calledJobResumeId = createJobResumeId(CALLED_JOB_ID);
    private final String firstJobResumeId = createJobResumeId();
    private final String secondJobResumeId = createJobResumeId();
    private final String thirdJobResumeId = createJobResumeId();

    private final ApprovalTaskFacade approvalTaskFacade = mock(ApprovalTaskFacade.class);
    private final TestApprovalTokens approvalTokens = new TestApprovalTokens();
    private final JobService jobService = mock(JobService.class);
    private final Map<String, Object> outputs = new HashMap<>();
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskFileStorage taskFileStorage = mock(TaskFileStorage.class);

    private InFlightAiHubRunRegistry inFlightAiHubRunRegistry;
    private SessionRepository sessionRepository;
    private WorkflowChatHistory workflowChatHistory;
    private WorkflowChatRequestFollower workflowChatRequestFollower;

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenantId(TENANT_ID);

        inFlightAiHubRunRegistry = spy(new InFlightAiHubRunRegistry());
        sessionRepository = spy(
            InMemorySessionRepository.builder()
                .build());

        sessionRepository.save(
            Session.builder()
                .id(THREAD_ID)
                .userId(AiHubSessionMemory.SESSION_USER_ID)
                .build());

        workflowChatHistory = new WorkflowChatHistory(new AiHubSessionMemory(sessionRepository, null), JSON_MAPPER);

        workflowChatRequestFollower = createFollower(PUBLIC_URL);

        when(jobService.getUnfinishedChildJobs(anyLong(), anyInt())).thenAnswer(invocation -> {
            List<Long> childJobIds = jobService.getChildJobIds(invocation.getArgument(0));
            int limit = invocation.getArgument(1);

            return childJobIds.stream()
                .map(jobService::fetchJob)
                .flatMap(Optional::stream)
                .filter(WorkflowChatRequestFollowerTest::isUnfinished)
                .limit(limit)
                .toList();
        });

        when(taskFileStorage.readTaskExecutionOutput(any(FileEntry.class))).thenAnswer(invocation -> {
            FileEntry fileEntry = invocation.getArgument(0);

            return outputs.get(fileEntry.getName());
        });
    }

    @AfterEach
    void tearDown() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testARunThatWaitsOnTheRequestLeavesTheCardOpen() {
        givenRequest(firstJobResumeId);

        List<Job> jobs = List.of(
            approvalJob(firstJobResumeId, null),
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, secondJobResumeId,
                    MetadataConstants.QUEUED_SUSPENDS,
                    List.of(Map.of(MetadataConstants.JOB_RESUME_ID, firstJobResumeId)))),
            job(Job.Status.STARTED, Map.of()));

        for (Job job : jobs) {
            givenJob(job);

            assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());
        }

        assertNothingStored(1);

        verify(inFlightAiHubRunRegistry, never()).tryStart(anyString(), any());
    }

    @Test
    void testARequestThatIsNotYetQueuedStaysOpenWhileTheRunWaitsOnAnother() {
        givenRequest(firstJobResumeId);
        givenRequest(secondJobResumeId);
        givenJob(approvalJob(secondJobResumeId, null));

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId, secondJobResumeId), List.of());
        assertNothingStored(2);

        givenJob(approvalJob(firstJobResumeId, secondJobResumeId));

        assertUpdate(follow(), List.of(secondJobResumeId), List.of(firstJobResumeId), List.of());
        assertThat(getToolResults("requestWorkflowApproval")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            MetadataConstants.CANCELLED_JOB_RESUME_ID, MetadataConstants.CONSUMED_JOB_RESUME_ID,
            MetadataConstants.EXPIRED_JOB_RESUME_ID
        })
    void testARequestClosesOnlyWithTheIdTheRunUsed(String metadataKey) {
        givenRequest(firstJobResumeId);
        givenJob(approvalJob(secondJobResumeId, thirdJobResumeId));

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());
        assertNothingStored(1);

        givenJob(
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, secondJobResumeId,
                    metadataKey, firstJobResumeId)));

        WorkflowChatRequestUpdate workflowChatRequestUpdate = follow();

        assertThat(workflowChatRequestUpdate.closedResumeIds()).containsExactly(toToken(firstJobResumeId));
    }

    @Test
    void testAnAnsweredRunThatGoesOnIsWorking() {
        givenRequest(firstJobResumeId);

        List<Job> jobs = List.of(
            job(
                Job.Status.STARTED,
                Map.of(
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    firstJobResumeId)),
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.CONSUMED_JOB_RESUME_ID,
                    firstJobResumeId, MetadataConstants.JOB_RESUME_ID, firstJobResumeId)),
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    secondJobResumeId)),
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    secondJobResumeId, MetadataConstants.SUBFLOW_RESUME, true)));

        for (Job job : jobs) {
            givenJob(job);

            assertUpdate(follow(), List.of(), List.of(), List.of(firstJobResumeId));
        }

        assertNothingStored(1);
    }

    @Test
    void testAFinishedRunClosesTheCardAndStoresItsAnswer() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));

        TaskExecution taskExecution = taskExecution(
            1L, "chat/v1/responseToRequest", Map.of("body", Map.of("message", "The report is sent.")));

        taskExecution.putMetadata(MetadataConstants.WEBHOOK_RESPONSE, true);

        givenTaskExecutions(taskExecution, taskExecution(2L, "aiAgent/v1/streamChat", "Streamed text"));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getToolResults("decideWorkflowApproval")).containsExactly(
            Map.of("closed", true, "kind", "approval-decision", "resumeId", toToken(firstJobResumeId)));
        assertThat(getTexts()).containsExactly("The report is sent.");
    }

    @Test
    void testAProgressReplyFromBeforeTheRequestIsNotItsAnswer() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));

        TaskExecution progressTaskExecution = taskExecution(
            1L, "chat/v1/responseToRequest", Map.of("body", Map.of("message", "Working on it")));

        Instant endDate = progressTaskExecution.getEndDate();

        progressTaskExecution.putMetadata(MetadataConstants.WEBHOOK_RESPONSE, true);
        progressTaskExecution.setEndDate(endDate.minusSeconds(60));

        givenTaskExecutions(progressTaskExecution, taskExecution(2L, "aiAgent/v1/streamChat", "Streamed text"));

        follow();

        assertThat(getTexts()).containsExactly("Streamed text");
    }

    @Test
    void testAFinishedRunWithoutAReplyStepStoresTheStreamedText() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "Streamed text"));

        follow();

        assertThat(getTexts()).containsExactly("Streamed text");
    }

    @Test
    void testAFinishedRunWithoutTextStoresOnlyTheDecision() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "logger/v1/info", "Logged"));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getDecision()).containsEntry("closedRun", "FINISHED");
        assertThat(getTexts()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CANCELLED", "FAILED", "PAYMENT_REQUIRED", "STOPPED"
    })
    void testAnEndedRunStoresOnlyTheDecision(Job.Status status) {
        givenRequest(firstJobResumeId);

        append(new UserMessage("Something else"));

        givenJob(job(status, Map.of()));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getDecision()).containsEntry("closedRun", "ENDED");
        assertThat(getTexts()).containsExactly("Something else");
    }

    @Test
    void testADeletedRunStoresOnlyTheDecision() {
        givenRequest(firstJobResumeId);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getDecision()).containsEntry("closedRun", "ENDED");
        assertThat(getTexts()).isEmpty();
    }

    @Test
    void testAnOldExpiredCardIsClosedOnce() {
        Map<String, Object> approvalRequest = toApprovalRequest(firstJobResumeId);

        approvalRequest.put("expiresAt", "2020-01-01T00:00:00Z");

        workflowChatHistory.appendRequest(THREAD_ID, firstJobResumeId, approvalRequest, JOB_ID);

        givenJob(job(Job.Status.FAILED, Map.of()));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        int eventCount = getEvents().size();

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getEvents()).hasSize(eventCount);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testARequestAskedElsewhereIsFollowed(boolean called) {
        String jobResumeId = called ? calledJobResumeId : firstJobResumeId;

        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("approvalTask")), Instant.now());

        if (called) {
            givenJob(job(Job.Status.STARTED, Map.of()));
            givenCalledJob(calledApprovalJob(jobResumeId));
        } else {
            givenJob(approvalJob(jobResumeId, null));
        }

        Map<String, Object> waitingRequest = workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)
            .orElseThrow();

        assertThat(waitingRequest).containsEntry("askedIn", "APPROVAL_TASKS")
            .containsEntry("askedJobId", called ? CALLED_JOB_ID : JOB_ID)
            .containsEntry("resumeId", toNoticeId(jobResumeId))
            .doesNotContainKeys("formUrl", "resumeUrl")
            .doesNotContainValue(jobResumeId);

        workflowChatHistory.appendRequest(THREAD_ID, jobResumeId, waitingRequest, JOB_ID);

        List<String> noticeIds = List.of(toNoticeId(jobResumeId));

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)).isEmpty();
        assertThat(workflowChatHistory.fetchApprovalRequest(THREAD_ID, noticeIds.getFirst())).isEmpty();
        assertThat(follow()).isEqualTo(new WorkflowChatRequestUpdate(List.of(), noticeIds, List.of()));

        Map<String, ?> usedMetadata = Map.of(MetadataConstants.CONSUMED_JOB_RESUME_ID, jobResumeId);

        if (called) {
            givenCalledJob(calledJob(Job.Status.STARTED, usedMetadata));
        } else {
            givenJob(job(Job.Status.STARTED, usedMetadata));
        }

        assertThat(follow()).isEqualTo(new WorkflowChatRequestUpdate(List.of(), List.of(), noticeIds));

        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "The answer"));

        assertThat(follow()).isEqualTo(new WorkflowChatRequestUpdate(noticeIds, List.of(), List.of()));
        assertThat(getTexts()).containsExactly("The answer");
    }

    @Test
    void testAWaitingRequestThatWasSentToTheChatIsACard() {
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(approvalJob(firstJobResumeId, null));

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)
            .orElseThrow()).containsEntry("resumeId", toToken(firstJobResumeId))
                .containsKeys("formUrl", "resumeUrl")
                .doesNotContainKeys("askedIn", "askedJobId");
    }

    @Test
    void testARunThatWaitsForNobodyHasNoWaitingRequest() {
        givenJob(job(Job.Status.WAITING, Map.of(MetadataConstants.JOB_RESUME_ID, firstJobResumeId)));

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)).isEmpty();

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)).isEmpty();
    }

    @Test
    void testARequestOfARunThatCalledTooManyWorkflowsIsStillFound() {
        givenJob(job(Job.Status.STARTED, Map.of()));
        givenCalledJob(calledApprovalJob(createJobResumeId(CALLED_JOB_ID)));
        givenSuspend(Map.of(), Instant.now());

        List<Long> calledJobIds = new ArrayList<>(List.of(CALLED_JOB_ID));

        for (long calledJobId = 1000; calledJobId < 1300; calledJobId++) {
            calledJobIds.add(calledJobId);

            when(jobService.fetchJob(calledJobId)).thenReturn(
                Optional.of(job(calledJobId, Job.Status.STARTED, Map.of())));
        }

        when(jobService.getChildJobIds(JOB_ID)).thenReturn(calledJobIds);

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)
            .orElseThrow()).containsEntry("askedJobId", CALLED_JOB_ID);
    }

    @Test
    void testARequestBehindManyFinishedCallsIsFound() {
        givenJob(job(Job.Status.STARTED, Map.of()));
        givenCalledJob(calledApprovalJob(createJobResumeId(CALLED_JOB_ID)));
        givenSuspend(Map.of(), Instant.now());

        List<Long> calledJobIds = new ArrayList<>();

        for (long calledJobId = 1000; calledJobId < 1300; calledJobId++) {
            calledJobIds.add(calledJobId);

            when(jobService.fetchJob(calledJobId)).thenReturn(
                Optional.of(job(calledJobId, Job.Status.COMPLETED, Map.of())));
        }

        calledJobIds.add(CALLED_JOB_ID);

        when(jobService.getChildJobIds(JOB_ID)).thenReturn(calledJobIds);

        assertThat(workflowChatRequestFollower.fetchWaitingRequest(THREAD_ID, JOB_ID)
            .orElseThrow()).containsEntry("askedJobId", CALLED_JOB_ID);
    }

    @Test
    void testARequestOfACalledWorkflowStaysOpenWhileItWaits() {
        givenRequest(calledJobResumeId);
        givenJob(job(Job.Status.STARTED, Map.of()));
        givenCalledJob(calledApprovalJob(calledJobResumeId));

        assertUpdate(follow(), List.of(), List.of(calledJobResumeId), List.of());
        assertNothingStored(1);
    }

    @Test
    void testAnAnsweredCalledWorkflowIsWorkingUntilItsCallerAnswers() {
        givenRequest(calledJobResumeId);
        givenJob(job(Job.Status.STARTED, Map.of()));

        List<Optional<Job>> calledJobs = List.of(
            Optional.of(
                calledJob(
                    Job.Status.STARTED, Map.of(MetadataConstants.CONSUMED_JOB_RESUME_ID, calledJobResumeId))),
            Optional.of(calledJob(Job.Status.COMPLETED, Map.of())), Optional.empty());

        for (Optional<Job> calledJobOptional : calledJobs) {
            givenCalledJob(calledJobOptional.orElse(null));

            assertUpdate(follow(), List.of(), List.of(), List.of(calledJobResumeId));
        }

        assertNothingStored(1);

        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "The answer of the caller"));

        assertUpdate(follow(), List.of(calledJobResumeId), List.of(), List.of());

        assertThat(getTexts()).containsExactly("The answer of the caller");
    }

    @Test
    void testTheNextRequestOfACalledWorkflowGetsItsOwnCard() {
        String nextCalledJobResumeId = createJobResumeId(CALLED_JOB_ID);

        givenRequest(calledJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(job(Job.Status.STARTED, Map.of()));
        givenCalledJob(
            calledJob(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.CONSUMED_JOB_RESUME_ID,
                    calledJobResumeId, MetadataConstants.JOB_RESUME_ID, nextCalledJobResumeId,
                    MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID)));

        assertUpdate(follow(), List.of(calledJobResumeId), List.of(nextCalledJobResumeId), List.of());

        assertThat(getLastRequest()).containsEntry("jobId", (int) JOB_ID)
            .containsEntry("resumeId", toToken(nextCalledJobResumeId));
    }

    @Test
    void testARequestOfTheCallerAfterTheOneOfItsCalledWorkflowGetsItsOwnCard() {
        givenRequest(calledJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(approvalJob(firstJobResumeId, null));
        givenCalledJob(calledJob(Job.Status.COMPLETED, Map.of()));

        assertUpdate(follow(), List.of(calledJobResumeId), List.of(firstJobResumeId), List.of());
    }

    @Test
    void testARequestOfANestedCalledWorkflowAfterTheOneOfTheCallerGetsItsOwnCard() {
        long nestedJobId = 79L;
        String nestedJobResumeId = createJobResumeId(nestedJobId);

        givenRequest(firstJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(
            job(Job.Status.STARTED, Map.of(MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId)));

        Job agentJob = calledJob(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.JOB_RESUME_ID, calledJobResumeId, MetadataConstants.SUBFLOW_RESUME, true));

        JobSuspends.setSubflowJob(agentJob, nestedJobId);

        givenCalledJob(agentJob);

        when(jobService.fetchJob(nestedJobId)).thenReturn(
            Optional.of(
                job(
                    nestedJobId, Job.Status.WAITING,
                    Map.of(
                        MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, nestedJobResumeId,
                        MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID))));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(nestedJobResumeId), List.of());

        assertThat(getLastRequest()).containsEntry("jobId", (int) JOB_ID);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testAnotherRequestOfTheRunGetsItsOwnCard(boolean question) {
        givenRequest(firstJobResumeId);

        Instant expiresAt = Instant.now()
            .plus(Duration.ofDays(1));

        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), expiresAt);
        givenJob(
            job(
                Job.Status.WAITING,
                Map.of(
                    question ? MetadataConstants.QUESTION_RESUME : MetadataConstants.APPROVAL_RESUME, true,
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    secondJobResumeId, MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID)));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        String token = toToken(secondJobResumeId);

        Map<String, Object> request = getToolResults("requestWorkflowApproval").getLast();

        assertThat(request).containsEntry("formTitle", "The workflow needs another answer")
            .containsEntry("formUrl", PUBLIC_URL + "/resume/" + token)
            .containsEntry("hasInputs", true)
            .containsEntry("jobId", (int) JOB_ID)
            .containsEntry("resumeId", token)
            .containsEntry("resumeUrl", PUBLIC_URL + "/job/resume/" + token)
            .containsEntry("expiresAt", expiresAt.toString());

        if (question) {
            assertThat(request).containsEntry("requestKind", "QUESTION");
        } else {
            assertThat(request).doesNotContainKey("requestKind");
        }

        assertThat(getDecision()).doesNotContainKey("closedRun");

        int eventCount = getEvents().size();

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        assertThat(getEvents()).hasSize(eventCount);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = " ")
    void testWithoutAPublicUrlAnotherRequestLeavesTheCardWorking(@Nullable String publicUrl) {
        workflowChatRequestFollower = createFollower(publicUrl);

        givenRequest(firstJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertUpdate(follow(), List.of(), List.of(), List.of(firstJobResumeId));
        assertNothingStored(1);
    }

    @ParameterizedTest
    @MethodSource("continueParametersOfRequestsToTheChat")
    void testARequestThatWasSentToTheChatGetsACard(Map<String, ?> continueParameters) {
        givenRequest(firstJobResumeId);
        givenSuspend(continueParameters, Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        assertThat(getTexts()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("continueParametersOfRequestsToOthers")
    void testARequestThatWasNotSentToTheChatSaysWhereItWasAsked(
        Map<String, ?> continueParameters, String askedIn) {
        givenRequest(firstJobResumeId);
        givenSuspend(continueParameters, Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertNoticeForTheNextRequest(askedIn);
    }

    @ParameterizedTest
    @EnumSource(value = RespondentApprovalTasks.class, names = {
        "CREATED", "NO_ACCOUNT", "NOT_SUPPORTED"
    })
    void testTheNextCardTellsWhetherTheOthersWereAsked(RespondentApprovalTasks respondentApprovalTasks) {
        givenRequest(firstJobResumeId);
        givenListedPeople(List.of(Map.of("id", "bob@example.com", "place", "BYTECHEF")));
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        when(approvalTaskFacade.fetchRespondentApprovalTasks(toToken(secondJobResumeId), List.of("bob@example.com")))
            .thenReturn(respondentApprovalTasks);

        follow();

        Map<String, Object> request = getLastRequest();

        assertThat(request)
            .containsEntry("respondentsAsked", respondentApprovalTasks == RespondentApprovalTasks.CREATED);
        assertThat(request.containsKey("formUrl"))
            .isEqualTo(respondentApprovalTasks != RespondentApprovalTasks.NO_ACCOUNT);
    }

    @Test
    void testTheNextCardOfAListWithoutAByteChefAccountAsksForTheSameLook() {
        givenRequest(firstJobResumeId);
        givenListedPeople(List.of(Map.of("id", "U123", "place", "SLACK")));
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        when(approvalTaskFacade.fetchRespondentApprovalTasks(toToken(secondJobResumeId), List.of()))
            .thenReturn(RespondentApprovalTasks.NO_ACCOUNT);

        follow();

        assertThat(getLastRequest()).containsEntry("respondentsAsked", false)
            .doesNotContainKey("formUrl");
    }

    @Test
    void testTheNextCardOfAnUnknownPersonKeepsTheLink() {
        givenRequest(firstJobResumeId);
        givenListedPeople(List.of(Map.of("id", "U123", "place", "SLACK")));
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        when(approvalTaskFacade.fetchRespondentApprovalTasks(anyString(), any()))
            .thenReturn(RespondentApprovalTasks.NOT_NEEDED);

        follow();

        assertThat(getLastRequest()).containsKey("formUrl")
            .doesNotContainKey("respondentsAsked");
    }

    @Test
    void testTheNextCardOfAListedPersonStaysAsItIs() {
        givenRequest(firstJobResumeId);
        givenListedPeople(List.of(Map.of("id", "bob@example.com", "place", "BYTECHEF")));
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        when(approvalTaskFacade.fetchRespondentApprovalTasks(anyString(), any()))
            .thenReturn(RespondentApprovalTasks.NOT_NEEDED);

        follow();

        assertThat(getLastRequest()).containsEntry("resumeId", toToken(secondJobResumeId))
            .doesNotContainKey("respondentsAsked");
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testAQuestionOrARequestWithoutAListAsksNobody(boolean question) {
        givenRequest(firstJobResumeId);

        if (question) {
            givenListedPeople(List.of(Map.of("id", "bob@example.com", "place", "BYTECHEF")));
        } else {
            givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        }

        givenJob(
            job(
                Job.Status.WAITING,
                Map.of(
                    question ? MetadataConstants.QUESTION_RESUME : MetadataConstants.APPROVAL_RESUME, true,
                    MetadataConstants.CONSUMED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    secondJobResumeId, MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID)));

        follow();

        assertThat(getLastRequest()).containsEntry("resumeId", toToken(secondJobResumeId))
            .doesNotContainKey("respondentsAsked");

        verifyNoInteractions(approvalTaskFacade);
    }

    @Test
    void testARequestOfAnUnknownStepWasAskedElsewhere() {
        givenRequest(firstJobResumeId);
        givenJob(
            job(
                Job.Status.WAITING,
                Map.of(
                    MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.CONSUMED_JOB_RESUME_ID,
                    firstJobResumeId, MetadataConstants.JOB_RESUME_ID, secondJobResumeId)));

        assertNoticeForTheNextRequest("ELSEWHERE");
    }

    private static Stream<Arguments> continueParametersOfRequestsToOthers() {
        return Stream.of(
            Arguments.of(Map.of(), "ELSEWHERE"),
            Arguments.of(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("slack")), "ELSEWHERE"),
            Arguments.of(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("approvalTask")), "APPROVAL_TASKS"),
            Arguments.of(
                Map.of(
                    MetadataConstants.DELIVERED_CHANNELS, List.of("slack"), MetadataConstants.RESPONDENTS,
                    List.of(Map.of("id", "U1", "place", "SLACK"))),
                "ELSEWHERE"),
            Arguments.of(
                Map.of(
                    MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true, MetadataConstants.DELIVERED_CHANNELS,
                    List.of("approvalTask", "slack")),
                "APPROVAL_TASKS"));
    }

    private static Stream<Map<String, ?>> continueParametersOfRequestsToTheChat() {
        return Stream.of(
            Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("slack", "chat")),
            Map.of(
                MetadataConstants.DELIVERED_CHANNELS, List.of("slack", "chat"), MetadataConstants.RESPONDENTS,
                List.of(Map.of("id", "U1", "place", "SLACK"))),
            Map.of(
                MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true, MetadataConstants.DELIVERED_CHANNELS,
                List.of("approvalTask", "chat")));
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 2, 3
    })
    void testAnAnswerSurvivesAFailedWrite(int failingWrite) {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "Streamed text"));
        givenFailingWrite(failingWrite);

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());
        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getTexts()).containsExactly("Streamed text");
        assertThat(getEvents()).hasSize(5);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 2, 3, 4
    })
    void testTheNextCardSurvivesAFailedWrite(int failingWrite) {
        givenRequest(firstJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));
        givenFailingWrite(failingWrite);

        WorkflowChatRequestUpdate workflowChatRequestUpdate = follow();

        assertThat(workflowChatRequestUpdate.closedResumeIds()).isEmpty();

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        assertThat(getToolResults("requestWorkflowApproval")).hasSize(2);
        assertThat(getEvents()).hasSize(6);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 2, 3
    })
    void testTheNoticeIsStoredOnceDespiteAFailedWrite(int failingWrite) {
        givenRequest(firstJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("slack")), Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));
        givenFailingWrite(failingWrite);

        WorkflowChatRequestUpdate workflowChatRequestUpdate = follow();

        assertThat(workflowChatRequestUpdate.closedResumeIds()).isEmpty();

        assertThat(follow()).isEqualTo(
            new WorkflowChatRequestUpdate(
                List.of(toToken(firstJobResumeId)), List.of(toNoticeId(secondJobResumeId)), List.of()));

        assertThat(getTexts()).isEmpty();
        assertThat(getEvents()).hasSize(6);
    }

    @Test
    void testTheOtherRequestsAreClosedAfterOneFails() {
        givenRequest(firstJobResumeId);
        givenRequest(secondJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));
        givenFailingWrite(1);

        assertUpdate(follow(), List.of(secondJobResumeId), List.of(firstJobResumeId), List.of());
        assertUpdate(follow(), List.of(secondJobResumeId, firstJobResumeId), List.of(), List.of());
    }

    @Test
    void testATextStreamedBeforeTheRequestIsNotItsAnswer() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));

        TaskExecution taskExecution = taskExecution(1L, "aiAgent/v1/streamChat", "Streamed before");

        Instant endDate = Objects.requireNonNull(taskExecution.getEndDate());

        taskExecution.setEndDate(endDate.minusSeconds(2));

        givenTaskExecutions(taskExecution);

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getDecision()).containsEntry("closedRun", "FINISHED");
        assertThat(getTexts()).isEmpty();
    }

    @Test
    void testTheLockIsFreeWhenTheTranscriptCannotBeRead() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));

        doAnswer(invocation -> {
            if (inFlightAiHubRunRegistry.isInFlight(THREAD_ID)) {
                throw new IllegalStateException("Not readable");
            }

            return invocation.callRealMethod();
        }).when(sessionRepository)
            .findEvents(anyString(), any());

        assertThatThrownBy(this::follow).hasMessage("Not readable");
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    void testAnExpiredTokenStillTellsWhichRequestItWas() {
        String token = TestApprovalTokens.EXPIRED_PREFIX + firstJobResumeId;

        givenRequestWithToken(token);
        givenJob(approvalJob(firstJobResumeId, null));

        assertThat(follow().openResumeIds()).containsExactly(token);

        givenJob(
            job(
                Job.Status.STARTED,
                Map.of(
                    MetadataConstants.EXPIRED_JOB_RESUME_ID, firstJobResumeId, MetadataConstants.JOB_RESUME_ID,
                    firstJobResumeId)));

        assertThat(follow().workingResumeIds()).containsExactly(token);

        givenRequestWithToken(TestApprovalTokens.EXPIRED_PREFIX + secondJobResumeId);
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertThat(follow().closedResumeIds()).containsExactly(token);
        assertThat(getToolResults("requestWorkflowApproval")).hasSize(2);
    }

    @Test
    void testAQueuedRequestThatIsAlreadyInTheChatGetsNoSecondCard() {
        givenRequest(firstJobResumeId);
        givenRequest(secondJobResumeId);
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        assertThat(getToolResults("requestWorkflowApproval")).hasSize(2);
    }

    @Test
    void testTwoCardsOfOneRunStoreOneAnswer() {
        givenRequest(firstJobResumeId);
        givenRequest(secondJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "Streamed text"));

        assertUpdate(follow(), List.of(firstJobResumeId, secondJobResumeId), List.of(), List.of());

        assertThat(getTexts()).containsExactly("Streamed text");

        verify(jobService, times(1)).fetchJob(JOB_ID);
    }

    @Test
    void testARequestWithoutARunIdIsLeftAlone() {
        append(
            ToolResponseMessage.builder()
                .responses(
                    List.of(
                        new ToolResponseMessage.ToolResponse(
                            "call-1", "requestWorkflowApproval",
                            JSON_MAPPER.writeValueAsString(
                                Map.of("kind", "approval-request", "resumeId", toToken(firstJobResumeId))))))
                .build());

        assertUpdate(follow(), List.of(), List.of(), List.of());

        verify(jobService, never()).fetchJob(anyLong());
    }

    @Test
    void testATokenThatCannotBeReadClosesOnlyWhenTheRunEnded() {
        String token = "signed.unreadable";

        givenRequestWithToken(token);

        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        WorkflowChatRequestUpdate workflowChatRequestUpdate = follow();

        assertThat(workflowChatRequestUpdate.openResumeIds()).containsExactly(token);

        assertNothingStored(1);
        givenJob(job(Job.Status.FAILED, Map.of()));

        workflowChatRequestUpdate = follow();

        assertThat(workflowChatRequestUpdate.closedResumeIds()).containsExactly(token);
    }

    @Test
    void testARunningTurnPostponesTheStorage() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));

        InFlightRun run = inFlightAiHubRunRegistry.tryStart(THREAD_ID, "run-1")
            .orElseThrow();

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());
        assertNothingStored(1);

        run.complete();

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());
    }

    @Test
    void testALookThatStoresIsNotARunToAttachTo() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));

        AtomicBoolean inFlight = new AtomicBoolean();
        AtomicReference<Optional<String>> activeRunIdReference = new AtomicReference<>();

        doAnswer(invocation -> {
            inFlight.set(inFlightAiHubRunRegistry.isInFlight(THREAD_ID));
            activeRunIdReference.set(inFlightAiHubRunRegistry.fetchActiveRunId(THREAD_ID));

            return invocation.callRealMethod();
        }).when(sessionRepository)
            .appendEvent(any());

        follow();

        assertThat(inFlight).isTrue();
        assertThat(activeRunIdReference.get()).isEmpty();
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();
    }

    @Test
    void testASecondLookNamesTheClosedRequest() {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));

        follow();

        int eventCount = getEvents().size();

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getEvents()).hasSize(eventCount);

        verify(inFlightAiHubRunRegistry, times(1)).tryStart(anyString(), any());
    }

    @Test
    void testTheLockIsFreeAfterAFailure(CapturedOutput capturedOutput) {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.FAILED, Map.of()));

        doThrow(new IllegalStateException("Not stored")).when(sessionRepository)
            .appendEvent(any());

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());

        assertThat(capturedOutput).contains("Failed to close a workflow-chat request");
        assertThat(inFlightAiHubRunRegistry.isInFlight(THREAD_ID)).isFalse();

        doCallRealMethod().when(sessionRepository)
            .appendEvent(any());

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());
    }

    @Test
    void testAnOutputThatCannotBeReadLeavesTheCardOpen(CapturedOutput capturedOutput) {
        givenRequest(firstJobResumeId);
        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "Streamed text"));

        when(taskFileStorage.readTaskExecutionOutput(any(FileEntry.class)))
            .thenThrow(new IllegalStateException("Not readable"));

        assertUpdate(follow(), List.of(), List.of(firstJobResumeId), List.of());
        assertNothingStored(1);

        assertThat(capturedOutput).contains("Failed to look at the run " + JOB_ID);
    }

    @Test
    void testADecisionMadeMeanwhileIsNotStoredAgain() {
        givenRequest(firstJobResumeId);

        when(jobService.fetchJob(JOB_ID)).thenAnswer(invocation -> {
            workflowChatHistory.persistApprovalDecision(THREAD_ID, toToken(firstJobResumeId), true);

            return Optional.of(job(Job.Status.FAILED, Map.of()));
        });

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getToolResults("decideWorkflowApproval")).hasSize(1);
        assertThat(getDecision()).containsEntry("approved", true);
    }

    @Test
    void testARequestIsClosedAgainAfterALaterMessageWasEdited() {
        givenRequest(firstJobResumeId);

        SessionEvent laterMessage = append(new UserMessage("Something else"));

        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(taskExecution(1L, "aiAgent/v1/streamChat", "Streamed text"));

        follow();

        for (int editCount = 0; editCount < 2; editCount++) {
            archiveFrom(laterMessage);

            assertThat(workflowChatHistory.getOpenRequests(THREAD_ID)).hasSize(1);

            laterMessage = append(new UserMessage("Something better"));

            assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

            assertThat(getActiveTexts())
                .containsExactly("Something better", "Answer to the earlier request: Streamed text");
        }
    }

    @Test
    void testTheNextRequestIsBackAfterALaterMessageWasEdited() {
        givenRequest(firstJobResumeId);

        SessionEvent laterMessage = append(new UserMessage("Something else"));

        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());
        givenJob(approvalJob(secondJobResumeId, firstJobResumeId));

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());

        archiveFrom(laterMessage);

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(secondJobResumeId), List.of());
    }

    @Test
    void testAnAnswerFromBeforeTheCardWasStoredIsShown() {
        Instant requestedAt = Instant.now()
            .minusSeconds(60);

        Map<String, Object> approvalRequest = toApprovalRequest(firstJobResumeId);

        approvalRequest.put("requestedAt", requestedAt.toString());

        workflowChatHistory.appendRequest(THREAD_ID, firstJobResumeId, approvalRequest, JOB_ID);

        TaskExecution earlierTaskExecution = taskExecution(1L, "aiAgent/v1/streamChat", "Streamed before");
        TaskExecution taskExecution = taskExecution(2L, "aiAgent/v1/streamChat", "Streamed text");

        earlierTaskExecution.setEndDate(requestedAt.minusSeconds(1));
        taskExecution.setEndDate(requestedAt.plusSeconds(1));

        givenJob(job(Job.Status.COMPLETED, Map.of()));
        givenTaskExecutions(earlierTaskExecution, taskExecution);

        assertUpdate(follow(), List.of(firstJobResumeId), List.of(), List.of());

        assertThat(getDecision()).doesNotContainKey("closedRun");
        assertThat(getTexts()).containsExactly("Streamed text");
    }

    @Test
    void testTheNextRequestIsAsOldAsTheLookThatFoundIt() {
        givenRequest(firstJobResumeId);
        givenSuspend(Map.of(MetadataConstants.DELIVERED_CHANNELS, List.of("chat")), Instant.now());

        AtomicReference<Instant> lookedAtReference = new AtomicReference<>();

        when(jobService.fetchJob(JOB_ID)).thenAnswer(invocation -> {
            lookedAtReference.set(Instant.now());

            return Optional.of(approvalJob(secondJobResumeId, firstJobResumeId));
        });

        follow();

        OpenRequest openRequest = workflowChatHistory.getOpenRequests(THREAD_ID)
            .getFirst();

        assertThat(openRequest.requestedAt()).isBeforeOrEqualTo(lookedAtReference.get());
    }

    private SessionEvent append(Message message) {
        SessionEvent sessionEvent = SessionEvent.builder()
            .sessionId(THREAD_ID)
            .message(message)
            .build();

        sessionRepository.appendEvent(sessionEvent);

        return sessionEvent;
    }

    private void archiveFrom(SessionEvent firstSessionEvent) {
        Set<String> eventIds = new HashSet<>();

        for (SessionEvent sessionEvent : sessionRepository.findEvents(THREAD_ID, EventFilter.active())) {
            String eventId = sessionEvent.getId();

            if (!eventIds.isEmpty() || eventId.equals(firstSessionEvent.getId())) {
                eventIds.add(eventId);
            }
        }

        assertThat(
            sessionRepository.applyCompaction(
                THREAD_ID, new CompactionPlan(eventIds, List.of()), sessionRepository.getEventVersion(THREAD_ID)))
                    .isTrue();
    }

    private static Job calledApprovalJob(String jobResumeId) {
        return calledJob(
            Job.Status.WAITING,
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID, jobResumeId,
                MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID));
    }

    private static boolean isUnfinished(Job job) {
        return switch (job.getStatus()) {
            case CREATED, STARTED, WAITING -> true;
            case CANCELLED, COMPLETED, FAILED, PAYMENT_REQUIRED, STOPPED -> false;
        };
    }

    private static Job approvalJob(String jobResumeId, @Nullable String consumedJobResumeId) {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put(MetadataConstants.APPROVAL_RESUME, true);
        metadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId);
        metadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, TASK_EXECUTION_ID);

        if (consumedJobResumeId != null) {
            metadata.put(MetadataConstants.CONSUMED_JOB_RESUME_ID, consumedJobResumeId);
        }

        return job(Job.Status.WAITING, metadata);
    }

    private void assertNoticeForTheNextRequest(String askedIn) {
        WorkflowChatRequestUpdate expectedUpdate = new WorkflowChatRequestUpdate(
            List.of(toToken(firstJobResumeId)), List.of(toNoticeId(secondJobResumeId)), List.of());

        assertThat(follow()).isEqualTo(expectedUpdate);

        assertThat(getDecision()).doesNotContainKey("closedRun");
        assertThat(getTexts()).isEmpty();
        assertThat(getLastRequest()).containsEntry("askedIn", askedIn)
            .containsEntry("resumeId", toNoticeId(secondJobResumeId))
            .doesNotContainKeys("formUrl", "resumeUrl");
        assertThat(approvalTokens.createdTokenCount).isZero();

        int eventCount = getEvents().size();

        assertThat(follow()).isEqualTo(expectedUpdate);

        assertThat(getEvents()).hasSize(eventCount);
    }

    private void assertNothingStored(int requestCount) {
        assertThat(getEvents()).hasSize(requestCount * 2);
    }

    private static void assertUpdate(
        WorkflowChatRequestUpdate workflowChatRequestUpdate, List<String> closedJobResumeIds,
        List<String> openJobResumeIds, List<String> workingJobResumeIds) {

        assertThat(workflowChatRequestUpdate).isEqualTo(
            new WorkflowChatRequestUpdate(
                toTokens(closedJobResumeIds), toTokens(openJobResumeIds), toTokens(workingJobResumeIds)));
    }

    private WorkflowChatRequestFollower createFollower(@Nullable String publicUrl) {
        return new WorkflowChatRequestFollower(
            new AiHubSessionMemory(sessionRepository, null), approvalTaskFacade, approvalTokens,
            inFlightAiHubRunRegistry, jobService, JSON_MAPPER, publicUrl, taskExecutionService, taskFileStorage);
    }

    private static String createJobResumeId() {
        return createJobResumeId(JOB_ID);
    }

    private static String createJobResumeId(long jobId) {
        JobResumeId jobResumeId = JobResumeId.of(TENANT_ID, jobId);

        return jobResumeId.toString();
    }

    private WorkflowChatRequestUpdate follow() {
        return workflowChatRequestFollower.follow(THREAD_ID);
    }

    private Map<String, Object> getDecision() {
        return getToolResults("decideWorkflowApproval").getFirst();
    }

    private List<SessionEvent> getEvents() {
        return sessionRepository.findEvents(THREAD_ID, EventFilter.all());
    }

    private List<String> getActiveTexts() {
        return getTexts(sessionRepository.findEvents(THREAD_ID, EventFilter.active()));
    }

    private Map<String, Object> getLastRequest() {
        return getToolResults("requestWorkflowApproval").getLast();
    }

    private List<String> getTexts() {
        return getTexts(getEvents());
    }

    private static List<String> getTexts(List<SessionEvent> sessionEvents) {
        List<String> texts = new ArrayList<>();

        for (SessionEvent sessionEvent : sessionEvents) {
            Message message = sessionEvent.getMessage();
            String text = message.getText();

            if (!(message instanceof ToolResponseMessage) && text != null && !text.isBlank()) {
                texts.add(text);
            }
        }

        return texts;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getToolResults(String toolName) {
        List<Map<String, Object>> results = new ArrayList<>();

        for (SessionEvent sessionEvent : getEvents()) {
            if (sessionEvent.getMessage() instanceof ToolResponseMessage toolResponseMessage) {
                for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                    if (toolName.equals(toolResponse.name())) {
                        results.add(JSON_MAPPER.readValue(toolResponse.responseData(), Map.class));
                    }
                }
            }
        }

        return results;
    }

    private void givenFailingWrite(int failingWrite) {
        AtomicInteger writeCount = new AtomicInteger();

        doAnswer(invocation -> {
            if (writeCount.incrementAndGet() == failingWrite) {
                throw new IllegalStateException("Not stored");
            }

            return invocation.callRealMethod();
        }).when(sessionRepository)
            .appendEvent(any());
    }

    private void givenJob(Job job) {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }

    private void givenListedPeople(List<Map<String, String>> respondents) {
        givenSuspend(
            Map.of(
                MetadataConstants.DELIVERED_CHANNELS, List.of("chat"), MetadataConstants.RESPONDENTS, respondents),
            Instant.now());
    }

    private void givenRequest(String jobResumeId) {
        workflowChatHistory.appendRequest(THREAD_ID, jobResumeId, toApprovalRequest(jobResumeId), JOB_ID);
    }

    private void givenRequestWithToken(String token) {
        workflowChatHistory.appendRequest(
            THREAD_ID, token, Map.of("resumeId", token, "resumeUrl", PUBLIC_URL + "/job/resume/" + token), JOB_ID);
    }

    private void givenSuspend(Map<String, ?> continueParameters, Instant expiresAt) {
        TaskExecution taskExecution = new TaskExecution();

        taskExecution.putMetadata(
            MetadataConstants.SUSPEND,
            Map.of("continueParameters", continueParameters, "expiresAt", expiresAt.toString()));

        when(taskExecutionService.getTaskExecution(TASK_EXECUTION_ID)).thenReturn(taskExecution);
    }

    private void givenTaskExecutions(TaskExecution... taskExecutions) {
        when(taskExecutionService.getJobTaskExecutions(JOB_ID)).thenReturn(List.of(taskExecutions));
    }

    private void givenCalledJob(@Nullable Job job) {
        when(jobService.getChildJobIds(JOB_ID)).thenReturn(List.of(CALLED_JOB_ID));
        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.ofNullable(job));
    }

    private static Job calledJob(Job.Status status, Map<String, ?> metadata) {
        return job(CALLED_JOB_ID, status, metadata);
    }

    private static Job job(Job.Status status, Map<String, ?> metadata) {
        return job(JOB_ID, status, metadata);
    }

    private static Job job(long jobId, Job.Status status, Map<String, ?> metadata) {
        Job job = new Job(jobId);

        job.setMetadata(metadata);
        job.setStatus(status);

        return job;
    }

    private TaskExecution taskExecution(long id, String type, Object output) {
        String fileName = "output" + id;

        outputs.put(fileName, output);

        TaskExecution taskExecution = TaskExecution.builder()
            .id(id)
            .workflowTask(new WorkflowTask(Map.of("name", "task" + id, "type", type)))
            .build();

        List<OpenRequest> openRequests = workflowChatHistory.getOpenRequests(THREAD_ID);

        Instant requestedAt = openRequests.getLast()
            .requestedAt();

        taskExecution.setEndDate(requestedAt.plusSeconds(id));
        taskExecution.setOutput(new FileEntry(fileName, "file:///" + fileName));
        taskExecution.setStatus(TaskExecution.Status.COMPLETED);

        return taskExecution;
    }

    private static Map<String, Object> toApprovalRequest(String jobResumeId) {
        Map<String, Object> approvalRequest = new HashMap<>();

        approvalRequest.put("resumeId", toToken(jobResumeId));
        approvalRequest.put("resumeUrl", PUBLIC_URL + "/job/resume/" + toToken(jobResumeId));

        return approvalRequest;
    }

    private static String toNoticeId(String jobResumeId) {
        UUID noticeId = UUID.nameUUIDFromBytes(jobResumeId.getBytes(StandardCharsets.UTF_8));

        return noticeId.toString();
    }

    private static String toToken(String jobResumeId) {
        return TestApprovalTokens.VALID_PREFIX + jobResumeId;
    }

    private static List<String> toTokens(List<String> jobResumeIds) {
        return jobResumeIds.stream()
            .map(WorkflowChatRequestFollowerTest::toToken)
            .toList();
    }

    private static final class TestApprovalTokens implements ApprovalTokens {

        private static final String SIGNED_PREFIX = "signed.";
        private static final String EXPIRED_PREFIX = SIGNED_PREFIX + "expired.";
        private static final String VALID_PREFIX = SIGNED_PREFIX + "valid.";

        private int createdTokenCount;

        @Override
        public boolean isSignedTokenRequired() {
            return true;
        }

        @Override
        public boolean looksLikeSignedToken(String token) {
            return token.startsWith(SIGNED_PREFIX);
        }

        @Override
        public Optional<String> parseShortToken(String shortToken) {
            return Optional.empty();
        }

        @Override
        public Optional<String> parseSignedToken(String token) {
            return token.startsWith(VALID_PREFIX) ? Optional.of(token.substring(VALID_PREFIX.length()))
                : Optional.empty();
        }

        @Override
        public Optional<String> parseSignedTokenIgnoringExpiry(String token) {
            return token.startsWith(EXPIRED_PREFIX) ? Optional.of(token.substring(EXPIRED_PREFIX.length()))
                : parseSignedToken(token);
        }

        @Override
        public Optional<String> toShortToken(String token) {
            return Optional.empty();
        }

        @Override
        public String toSignedToken(String innerToken, Duration ttl) {
            createdTokenCount++;

            return VALID_PREFIX + innerToken;
        }

        @Override
        public Optional<String> toSignedTokenIfConfigured(String innerToken) {
            return Optional.of(toSignedToken(innerToken, Duration.ZERO));
        }

        @Override
        public Optional<String> toSignedTokenIfConfigured(String innerToken, Duration ttl) {
            return toSignedTokenIfConfigured(innerToken);
        }
    }
}
