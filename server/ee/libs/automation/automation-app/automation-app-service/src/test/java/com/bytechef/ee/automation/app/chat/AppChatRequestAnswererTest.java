/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatRequestAnswererTest {

    private static final long ANSWER_ID = 71L;
    private static final AppChatRequestDecision APPROVE = new AppChatRequestDecision(true, null);
    private static final long JOB_ID = 7L;
    private static final long REQUEST_ID = 81L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppChatRequestReader appChatRequestReader = mock(AppChatRequestReader.class);
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final ApprovalFormFacade approvalFormFacade = mock(ApprovalFormFacade.class);
    private final ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
    private final Job job = new Job(JOB_ID);
    private final JobService jobService = mock(JobService.class);
    private final SseStreamBridge sseStreamBridge = mock(SseStreamBridge.class);
    private final WebhookWorkflowExecutor webhookWorkflowExecutor = mock(WebhookWorkflowExecutor.class);

    private final AppChatRequestAnswerer appChatRequestAnswerer = new AppChatRequestAnswerer(
        appChatAnswerRegistry, appChatRequestReader, appConversationRequestService, appConversationService,
        approvalFormFacade, approvalTokens, jobService, webhookWorkflowExecutor);

    @BeforeEach
    void beforeEach() {
        answer.setId(ANSWER_ID);
        answer.setJobId(JOB_ID);

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID,
                String.valueOf(JobResumeId.of(JOB_ID))));
        job.setStatus(Job.Status.WAITING);

        stubRequest(AppConversationRequestDecider.PERSON, false, getFingerprint());

        when(appChatAnswerRegistry.resume(ANSWER_ID)).thenReturn(sseStreamBridge);
        when(appConversationRequestService.changeState(anyLong(), any(), any())).thenReturn(true);
        when(approvalFormFacade.fetchAccountEmail("ana")).thenReturn(Optional.of("ana@example.com"));
        when(approvalTokens.toSignedTokenIfConfigured(anyString())).thenReturn(Optional.of("token"));
        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any())).thenReturn(Optional.of("token"));
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        stubOutcome(JobResumeOutcome.OK);
    }

    @ParameterizedTest
    @CsvSource({
        "true, APPROVED", "false, REJECTED"
    })
    void testDecisionGoesToTheRun(boolean approved, AppConversationRequestState state) {
        answer(new AppChatRequestDecision(approved, null));

        InOrder inOrder = inOrder(
            appConversationRequestService, appChatAnswerRegistry, webhookWorkflowExecutor, appConversationService);

        inOrder.verify(appConversationRequestService)
            .changeState(REQUEST_ID, AppConversationRequestState.OPEN, state);
        inOrder.verify(appChatAnswerRegistry)
            .resume(ANSWER_ID);
        inOrder.verify(webhookWorkflowExecutor)
            .resumeStreaming(
                "token", Map.of("approved", approved), Responder.byteChef("ana@example.com", "ana"), sseStreamBridge);
        inOrder.verify(appConversationService)
            .updateLastWaitedDate(eq(ANSWER_ID), any());
    }

    @Test
    void testSecondPressIsRefused() {
        when(appConversationRequestService.changeState(anyLong(), any(), any())).thenReturn(false);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verifyNoInteractions(appChatAnswerRegistry, webhookWorkflowExecutor);
    }

    @Test
    void testUnknownRequestIsRefused() {
        when(appConversationRequestService.fetchRequest(ANSWER_ID, "r1")).thenReturn(Optional.empty());

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @ParameterizedTest
    @EnumSource(value = AppConversationRequestDecider.class, names = "PERSON", mode = EnumSource.Mode.EXCLUDE)
    void testRequestForSomeoneElseIsRefused(AppConversationRequestDecider decider) {
        stubRequest(decider, false, getFingerprint());

        assertRefused(AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testRequestThatNeedsItsFormIsRefused() {
        stubRequest(AppConversationRequestDecider.PERSON, true, getFingerprint());

        assertRefused(AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testPersonWithoutAnAccountIsRefused() {
        when(approvalFormFacade.fetchAccountEmail("ana")).thenReturn(Optional.empty());

        assertRefused(AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testRequestOfAnEarlierWaitIsClosed() {
        stubRequest(AppConversationRequestDecider.PERSON, false, "earlier");

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verify(appConversationRequestService).closeRequest(ANSWER_ID, "earlier");
        verify(appChatAnswerRegistry).showRequests(ANSWER_ID);
        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @Test
    void testRequestOfARunThatWorksAgainIsClosed() {
        job.setStatus(Job.Status.STARTED);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verifyNoInteractions(webhookWorkflowExecutor);
    }

    @ParameterizedTest
    @EnumSource(value = JobResumeOutcome.class, names = {
        "GONE", "JOB_FAILED"
    })
    void testAnswerThatComesTooLateClosesTheRequest(JobResumeOutcome jobResumeOutcome) {
        stubOutcome(jobResumeOutcome);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verify(appConversationRequestService).changeState(
            REQUEST_ID, AppConversationRequestState.APPROVED, AppConversationRequestState.CLOSED);
        verify(appChatAnswerRegistry).letGo(ANSWER_ID);
    }

    @ParameterizedTest
    @CsvSource({
        "NOT_ALLOWED, PERSON, SOMEONE_ELSE", "NOT_ALLOWED, SOMEONE_ELSE_ASKED, SOMEONE_ELSE_ASKED",
        "REVIEWER_REQUIRED, ADMINISTRATOR, ADMINISTRATOR"
    })
    void testPersonWhoMayNotDecideAnymoreSeesWhoDoes(
        JobResumeOutcome jobResumeOutcome, AppConversationRequestDecider currentDecider,
        AppConversationRequestDecider shownDecider) {

        stubOutcome(jobResumeOutcome);

        when(appChatRequestReader.readDecider(answer, job)).thenReturn(currentDecider);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED);

        verify(appConversationRequestService).reopen(REQUEST_ID, AppConversationRequestState.APPROVED, shownDecider);
        verify(appChatAnswerRegistry).letGo(ANSWER_ID);
    }

    @ParameterizedTest
    @EnumSource(value = JobResumeOutcome.class, names = {
        "INVALID_ID", "NOT_YET_SUSPENDED", "STREAMING_NOT_ALLOWED"
    })
    void testAnswerTheRunDidNotTakeCanBeGivenAgain(JobResumeOutcome jobResumeOutcome) {
        stubOutcome(jobResumeOutcome);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_FAILED);
        assertReopened();
    }

    @Test
    void testAnswerThatFailedCanBeGivenAgain() {
        when(webhookWorkflowExecutor.resumeStreaming(anyString(), any(), any(), any())).thenThrow(
            new IllegalStateException("no broker"));

        assertRefused(AppErrorType.APP_CHAT_REQUEST_FAILED);
        assertReopened();
    }

    private void answer(AppChatRequestDecision appChatRequestDecision) {
        appChatRequestAnswerer.answer(answer, "r1", appChatRequestDecision, "ana");
    }

    private void assertRefused(AppErrorType appErrorType) {
        assertThatThrownBy(() -> answer(APPROVE)).isInstanceOfSatisfying(
            ConfigurationException.class,
            exception -> assertThat(exception.getErrorKey()).isEqualTo(appErrorType.getErrorKey()));

        verify(appConversationService, never()).updateLastWaitedDate(anyLong(), any());
    }

    private void assertReopened() {
        verify(appConversationRequestService).reopen(
            REQUEST_ID, AppConversationRequestState.APPROVED, AppConversationRequestDecider.PERSON);
        verify(appChatAnswerRegistry).letGo(ANSWER_ID);
    }

    private String getFingerprint() {
        return AppChatRequestReader.fetchFingerprint(job)
            .orElseThrow();
    }

    private void stubOutcome(JobResumeOutcome jobResumeOutcome) {
        when(webhookWorkflowExecutor.resumeStreaming(anyString(), any(), any(), any())).thenReturn(jobResumeOutcome);
    }

    @Test
    void testAnswerAfterTheExpiryMarksTheRequestAsExpired() {
        stubRequest(
            AppConversationRequestDecider.PERSON, false, getFingerprint(), Instant.parse("2026-01-01T10:00:00Z"));
        stubOutcome(JobResumeOutcome.GONE);

        assertRefused(AppErrorType.APP_CHAT_REQUEST_CLOSED);

        verify(appConversationRequestService).changeState(
            REQUEST_ID, AppConversationRequestState.APPROVED, AppConversationRequestState.EXPIRED);
    }

    private void stubRequest(AppConversationRequestDecider decider, boolean needsForm, String fingerprint) {
        stubRequest(decider, needsForm, fingerprint, null);
    }

    private void stubRequest(
        AppConversationRequestDecider decider, boolean needsForm, String fingerprint, @Nullable Instant expiresDate) {

        AppConversationRequest appConversationRequest = new AppConversationRequest(
            ANSWER_ID, AppConversationRequestKind.APPROVAL, decider,
            new AppConversationRequestContent("Send it?", null, needsForm, List.of(), null), fingerprint, expiresDate);

        ReflectionTestUtils.setField(appConversationRequest, "id", REQUEST_ID);

        when(appConversationRequestService.fetchRequest(ANSWER_ID, "r1")).thenReturn(
            Optional.of(appConversationRequest));
    }
}
