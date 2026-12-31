/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatRequestListenerTest {

    private static final long ANSWER_ID = 71L;
    private static final long JOB_ID = 7L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
    private final JobResumeId jobResumeId = JobResumeId.of(JOB_ID);

    private final AppChatRequestListener appChatRequestListener = new AppChatRequestListener(
        appChatAnswerRegistry, Runnable::run, appConversationRequestService, appConversationService, approvalTokens);

    @BeforeEach
    void beforeEach() {
        answer.setId(ANSWER_ID);

        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.of(answer));
        when(approvalTokens.resolveJobResumeIdForComparison("resume")).thenReturn(Optional.of(jobResumeId));
    }

    @Test
    void testDecisionMadeElsewhereClosesTheRequest() {
        when(appConversationRequestService.closeRequest(ANSWER_ID, AppChatRequestReader.toFingerprint(jobResumeId)))
            .thenReturn(true);

        resume();

        verify(appConversationService).updateLastWaitedDate(eq(ANSWER_ID), any());
        verify(appChatAnswerRegistry).showRequests(ANSWER_ID);
    }

    @Test
    void testDecisionMadeInTheChatChangesNothing() {
        resume();

        verify(appConversationService, never()).updateLastWaitedDate(anyLong(), any());
        verifyNoInteractions(appChatAnswerRegistry);
    }

    @Test
    void testRunWithoutAnAnswerIsLeftAlone() {
        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.empty());

        resume();

        verifyNoInteractions(appConversationRequestService);
    }

    @Test
    void testUnreadableAddressIsLeftAlone() {
        when(approvalTokens.resolveJobResumeIdForComparison("resume")).thenReturn(Optional.empty());

        resume();

        verifyNoInteractions(appConversationService);
    }

    @Test
    void testFailureStaysInTheListener() {
        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenThrow(new IllegalStateException("no database"));

        assertThatCode(this::resume).doesNotThrowAnyException();
    }

    private void resume() {
        appChatRequestListener.onJobResumed(new JobResumedEvent("resume"));
    }
}
