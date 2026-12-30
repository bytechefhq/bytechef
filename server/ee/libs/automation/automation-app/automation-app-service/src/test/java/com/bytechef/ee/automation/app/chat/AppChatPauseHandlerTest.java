/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatPauseHandlerTest {

    private static final long ANSWER_ID = 71L;
    private static final long ANSWER_JOB_ID = 1L;
    private static final Map<String, Object> APPROVAL = Map.of(MetadataConstants.APPROVAL_RESUME, true);
    private static final long CALLED_JOB_ID = 2L;
    private static final Map<String, Object> QUESTION = Map.of(MetadataConstants.QUESTION_RESUME, true);
    private static final Map<String, Object> STREAMED_QUESTION = Map.of(MetadataConstants.STREAMING_RESUME, true);
    private static final Map<String, Object> SUBFLOW = Map.of(MetadataConstants.SUBFLOW_RESUME, true);
    private static final long WAITING_JOB_ID = 3L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppChatJobStopper appChatJobStopper = mock(AppChatJobStopper.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final JobService jobService = mock(JobService.class);

    private final AppChatPauseHandler appChatPauseHandler = new AppChatPauseHandler(
        appChatJobStopper, appConversationService, jobService);

    @BeforeEach
    void beforeEach() {
        answer.setId(ANSWER_ID);
        answer.setJobId(ANSWER_JOB_ID);
        answer.setState(AppConversationMessageState.RUNNING);

        when(appConversationService.fetchAnswerByJobId(ANSWER_JOB_ID)).thenReturn(Optional.of(answer));
    }

    static Stream<Arguments> waitsForAPerson() {
        return Stream.of(
            Arguments.of(APPROVAL, AppConversationEndReason.APPROVAL),
            Arguments.of(QUESTION, AppConversationEndReason.QUESTION),
            Arguments.of(STREAMED_QUESTION, AppConversationEndReason.QUESTION));
    }

    @ParameterizedTest
    @MethodSource("waitsForAPerson")
    void testApprovalAndQuestionAreStoppedWithTheirReason(
        Map<String, Object> metadata, AppConversationEndReason endReason) {

        appChatPauseHandler.handleWait(waitingJob(ANSWER_JOB_ID, metadata));

        assertStopped(endReason);
    }

    @Test
    void testComponentRuleApprovalStops() {
        Job job = waitingJob(ANSWER_JOB_ID, APPROVAL, Map.of("componentRuleApproval", true));

        appChatPauseHandler.handleWait(job);

        assertStopped(AppConversationEndReason.APPROVAL);
    }

    @Test
    void testWaitForACalledAgentGoesOn() {
        appChatPauseHandler.handleWait(waitingJob(ANSWER_JOB_ID, SUBFLOW));

        verifyNoInteractions(appConversationService, appChatJobStopper);
    }

    @Test
    void testTimerGoesOn() {
        appChatPauseHandler.handleWait(waitingJob(ANSWER_JOB_ID, Map.of()));

        verifyNoInteractions(appConversationService, appChatJobStopper);
    }

    @Test
    void testWaitOfAJobTwoLevelsDownStopsTheAnswer() {
        Job answerJob = waitingJob(ANSWER_JOB_ID, SUBFLOW);
        Job calledJob =
            waitingJob(CALLED_JOB_ID, SUBFLOW, new AgentSubflowLink(ANSWER_JOB_ID, "r1", null).toMetadata());
        Job waitingJob =
            waitingJob(WAITING_JOB_ID, APPROVAL, new AgentSubflowLink(CALLED_JOB_ID, "r2", null).toMetadata());

        when(jobService.fetchJob(ANSWER_JOB_ID)).thenReturn(Optional.of(answerJob));
        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.of(calledJob));

        appChatPauseHandler.handleWait(waitingJob);

        assertStopped(AppConversationEndReason.APPROVAL);
    }

    @Test
    void testWaitOfAWorkflowCalledByAWorkflowStopsTheAnswer() {
        Job answerJob = waitingJob(ANSWER_JOB_ID, SUBFLOW);
        Job calledJob =
            waitingJob(CALLED_JOB_ID, SUBFLOW, new AgentSubflowLink(ANSWER_JOB_ID, "r1", null).toMetadata());
        Job waitingJob = waitingJob(WAITING_JOB_ID, APPROVAL);

        waitingJob.setParentTaskExecutionId(55L);

        when(jobService.fetchJob(ANSWER_JOB_ID)).thenReturn(Optional.of(answerJob));
        when(jobService.fetchTaskExecutionJob(55L)).thenReturn(Optional.of(calledJob));

        appChatPauseHandler.handleWait(waitingJob);

        assertStopped(AppConversationEndReason.APPROVAL);
    }

    @Test
    void testWaitOfARunWithoutAnAnswerGoesOn() {
        Job job = waitingJob(WAITING_JOB_ID, APPROVAL);

        appChatPauseHandler.handleWait(job);

        verify(appChatJobStopper, never()).stop(anyLong());
    }

    @Test
    void testEndedAnswerIsLeftAlone() {
        answer.setState(AppConversationMessageState.STOPPED);

        appChatPauseHandler.handleWait(waitingJob(ANSWER_JOB_ID, APPROVAL));

        verify(appConversationService, never()).updateEndReason(anyLong(), any());
        verifyNoInteractions(appChatJobStopper);
    }

    @Test
    void testCircleOfCallsEnds() {
        Job firstJob =
            waitingJob(CALLED_JOB_ID, APPROVAL, new AgentSubflowLink(WAITING_JOB_ID, "r1", null).toMetadata());
        Job secondJob =
            waitingJob(WAITING_JOB_ID, SUBFLOW, new AgentSubflowLink(CALLED_JOB_ID, "r2", null).toMetadata());

        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.of(firstJob));
        when(jobService.fetchJob(WAITING_JOB_ID)).thenReturn(Optional.of(secondJob));

        appChatPauseHandler.handleWait(firstJob);

        verifyNoInteractions(appChatJobStopper);
    }

    @Test
    void testMissedApprovalInACalledJobIsFound() {
        Job answerJob = waitingJob(ANSWER_JOB_ID, SUBFLOW);
        Job calledJob = new Job(CALLED_JOB_ID);

        JobSuspends.setSubflowJob(answerJob, CALLED_JOB_ID);

        calledJob.setStatus(Job.Status.STARTED);

        Job waitingJob = waitingJob(WAITING_JOB_ID, STREAMED_QUESTION);

        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.of(calledJob));
        when(jobService.getChildJobIds(CALLED_JOB_ID)).thenReturn(List.of(WAITING_JOB_ID));
        when(jobService.fetchJob(WAITING_JOB_ID)).thenReturn(Optional.of(waitingJob));

        assertThat(appChatPauseHandler.stopAnswerThatWaits(answer, answerJob)).isTrue();

        assertStopped(AppConversationEndReason.QUESTION);
    }

    @Test
    void testAnswerWhoseCalledJobsWorkGoesOn() {
        Job answerJob = waitingJob(ANSWER_JOB_ID, SUBFLOW);

        JobSuspends.setSubflowJob(answerJob, CALLED_JOB_ID);

        Job calledJob = new Job(CALLED_JOB_ID);

        calledJob.setStatus(Job.Status.STARTED);

        when(jobService.fetchJob(CALLED_JOB_ID)).thenReturn(Optional.of(calledJob));

        assertThat(appChatPauseHandler.stopAnswerThatWaits(answer, answerJob)).isFalse();

        verifyNoInteractions(appChatJobStopper);
    }

    private void assertStopped(AppConversationEndReason endReason) {
        InOrder inOrder = inOrder(appConversationService, appChatJobStopper);

        inOrder.verify(appConversationService)
            .updateEndReason(ANSWER_ID, endReason);
        inOrder.verify(appChatJobStopper)
            .stop(ANSWER_JOB_ID);
    }

    private static Job waitingJob(long jobId, Map<String, Object> wait) {
        return waitingJob(jobId, wait, Map.of());
    }

    private static Job waitingJob(long jobId, Map<String, Object> wait, Map<String, Object> otherMetadata) {
        Map<String, Object> metadata = new HashMap<>(otherMetadata);

        metadata.putAll(wait);
        metadata.put(MetadataConstants.JOB_RESUME_ID, "resume-" + jobId);

        Job job = new Job(jobId);

        job.setMetadata(metadata);
        job.setStatus(Job.Status.WAITING);

        return job;
    }
}
