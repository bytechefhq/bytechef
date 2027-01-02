/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationRequestDTO;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppConversationMessageReaderTest {

    private static final long ANSWER_ID = 71L;
    private static final long JOB_ID = 7L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
    private final Job job = new Job(JOB_ID);
    private final JobService jobService = mock(JobService.class);

    private final AppConversationMessageReader appConversationMessageReader = new AppConversationMessageReader(
        appConversationRequestService, applicationProperties, approvalTokens, jobService);

    @BeforeEach
    void beforeEach() {
        answer.setId(ANSWER_ID);
        answer.setJobId(JOB_ID);
        answer.setPublicId("m2");
        answer.setState(AppConversationMessageState.RUNNING);

        applicationProperties.setPublicUrl("https://bytechef.example.com");

        job.setMetadata(
            Map.of(
                MetadataConstants.APPROVAL_RESUME, true, MetadataConstants.JOB_RESUME_ID,
                String.valueOf(JobResumeId.of(JOB_ID))));
        job.setStatus(Job.Status.WAITING);

        when(approvalTokens.toSignedTokenIfConfigured(anyString())).thenReturn(Optional.of("token"));
        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any())).thenReturn(Optional.of("token"));
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }

    @ParameterizedTest
    @CsvSource({
        "PERSON, false, false", "PERSON, true, true", "SOMEONE_ELSE, false, true", "SOMEONE_ELSE_ASKED, true, false",
        "ADMINISTRATOR, true, false"
    })
    void testFormAddressIsGivenOnlyWhereItHelps(
        AppConversationRequestDecider decider, boolean needsForm, boolean formShown) {

        AppConversationRequestDTO appConversationRequestDTO = readRequest(decider, needsForm, getFingerprint());

        assertThat(appConversationRequestDTO.formUrl()).isEqualTo(
            formShown ? "https://bytechef.example.com/resume/token" : null);
        assertThat(appConversationRequestDTO.title()).isEqualTo("Send it?");
        assertThat(appConversationRequestDTO.needsForm()).isEqualTo(needsForm);
    }

    @Test
    void testFormAddressOfAnotherWaitIsNotGiven() {
        assertThat(readRequest(AppConversationRequestDecider.SOMEONE_ELSE, true, "earlier").formUrl()).isNull();
    }

    @Test
    void testFormAddressIsNotGivenWhileTheRunWorks() {
        job.setStatus(Job.Status.STARTED);

        assertThat(readRequest(AppConversationRequestDecider.SOMEONE_ELSE, true, getFingerprint()).formUrl()).isNull();
    }

    @Test
    void testRequestsOfAllMessagesAreReadOnce() {
        AppConversationMessage question = new AppConversationMessage();

        question.setId(70L);
        question.setPublicId("m1");
        question.setState(AppConversationMessageState.COMPLETED);

        AppConversationRequest appConversationRequest = newRequest(
            AppConversationRequestDecider.PERSON, false, getFingerprint());

        when(appConversationRequestService.getRequests(List.of(70L, ANSWER_ID))).thenReturn(
            List.of(appConversationRequest));

        List<AppConversationMessageDTO> messages = appConversationMessageReader.getMessages(
            List.of(question, answer), Map.of());

        assertThat(messages).extracting(AppConversationMessageDTO::id, message -> message.requests()
            .size())
            .containsExactly(tuple("m1", 0), tuple("m2", 1));
        verify(appConversationRequestService, times(1)).getRequests(any());
    }

    private String getFingerprint() {
        return AppChatRequestReader.fetchFingerprint(job)
            .orElseThrow();
    }

    private static AppConversationRequest newRequest(
        AppConversationRequestDecider decider, boolean needsForm, String fingerprint) {

        return new AppConversationRequest(
            ANSWER_ID, AppConversationRequestKind.APPROVAL, decider,
            new AppConversationRequestContent("Send it?", null, needsForm, List.of(), null), fingerprint, null);
    }

    private AppConversationRequestDTO readRequest(
        AppConversationRequestDecider decider, boolean needsForm, String fingerprint) {

        when(appConversationRequestService.getRequests(List.of(ANSWER_ID))).thenReturn(
            List.of(newRequest(decider, needsForm, fingerprint)));

        AppConversationMessageDTO appConversationMessageDTO = appConversationMessageReader.getMessage(answer);

        return appConversationMessageDTO.requests()
            .getFirst();
    }
}
