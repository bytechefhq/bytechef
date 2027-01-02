/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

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
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.webhook.executor.WebhookWorkflowExecutor;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatRequestAnswerer {

    private static final Logger log = LoggerFactory.getLogger(AppChatRequestAnswerer.class);

    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatRequestReader appChatRequestReader;
    private final AppConversationRequestService appConversationRequestService;
    private final AppConversationService appConversationService;
    private final ApprovalFormFacade approvalFormFacade;
    private final ApprovalTokens approvalTokens;
    private final JobService jobService;
    private final WebhookWorkflowExecutor webhookWorkflowExecutor;

    @SuppressFBWarnings("EI")
    public AppChatRequestAnswerer(
        AppChatAnswerRegistry appChatAnswerRegistry, AppChatRequestReader appChatRequestReader,
        AppConversationRequestService appConversationRequestService, AppConversationService appConversationService,
        ApprovalFormFacade approvalFormFacade, ApprovalTokens approvalTokens, JobService jobService,
        WebhookWorkflowExecutor webhookWorkflowExecutor) {

        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatRequestReader = appChatRequestReader;
        this.appConversationRequestService = appConversationRequestService;
        this.appConversationService = appConversationService;
        this.approvalFormFacade = approvalFormFacade;
        this.approvalTokens = approvalTokens;
        this.jobService = jobService;
        this.webhookWorkflowExecutor = webhookWorkflowExecutor;
    }

    public void answer(
        AppConversationMessage answer, String requestId, AppChatRequestDecision appChatRequestDecision, String login) {

        long answerId = answer.getId();

        AppConversationRequest appConversationRequest = appConversationRequestService.fetchRequest(answerId, requestId)
            .filter(AppConversationRequest::isOpen)
            .orElseThrow(AppChatRequestAnswerer::newClosedException);

        AppConversationRequestContent content = appConversationRequest.getContent();

        if (appConversationRequest.getDecider() != AppConversationRequestDecider.PERSON || content.needsForm()) {
            throw newNotAllowedException();
        }

        Map<String, Object> data = AppChatRequestAnswers.toData(appConversationRequest, appChatRequestDecision);

        String email = approvalFormFacade.fetchAccountEmail(login)
            .orElseThrow(AppChatRequestAnswerer::newNotAllowedException);

        Job job = fetchWaitingJob(answer, appConversationRequest)
            .orElse(null);

        if (job == null) {
            appConversationRequestService.closeRequest(answerId, appConversationRequest.getFingerprint());

            appChatAnswerRegistry.showRequests(answerId);

            throw newClosedException();
        }

        AppConversationRequestState state = getState(appConversationRequest.getKind(), appChatRequestDecision);

        if (!appConversationRequestService.changeState(
            appConversationRequest.getId(), AppConversationRequestState.OPEN, state)) {

            throw newClosedException();
        }

        resume(answer, appConversationRequest, state, job, data, Responder.byteChef(email, login));
    }

    private Optional<Job> fetchWaitingJob(
        AppConversationMessage answer, AppConversationRequest appConversationRequest) {

        return Optional.ofNullable(answer.getJobId())
            .flatMap(jobService::fetchJob)
            .filter(AppChatRequestReader::isWaitingForPerson)
            .filter(job -> AppChatRequestReader.fetchFingerprint(job)
                .filter(fingerprint -> fingerprint.equals(appConversationRequest.getFingerprint()))
                .isPresent());
    }

    private static AppConversationRequestState getClosedState(AppConversationRequest appConversationRequest) {
        Instant expiresDate = appConversationRequest.getExpiresDate();

        return expiresDate != null && !expiresDate.isAfter(Instant.now())
            ? AppConversationRequestState.EXPIRED : AppConversationRequestState.CLOSED;
    }

    private static AppConversationRequestState getState(
        AppConversationRequestKind kind, AppChatRequestDecision appChatRequestDecision) {

        if (kind == AppConversationRequestKind.QUESTION) {
            return AppConversationRequestState.ANSWERED;
        }

        return Boolean.TRUE.equals(appChatRequestDecision.approved())
            ? AppConversationRequestState.APPROVED : AppConversationRequestState.REJECTED;
    }

    private static ConfigurationException newClosedException() {
        return new ConfigurationException("This request is no longer open", AppErrorType.APP_CHAT_REQUEST_CLOSED);
    }

    private static ConfigurationException newFailedException(@Nullable Throwable cause) {
        return new ConfigurationException(
            "The answer could not be sent, try again", cause, AppErrorType.APP_CHAT_REQUEST_FAILED);
    }

    private static ConfigurationException newNotAllowedException() {
        return new ConfigurationException(
            "This request cannot be answered here", AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED);
    }

    private void reopen(
        AppConversationMessage answer, AppConversationRequest appConversationRequest,
        AppConversationRequestState state, AppConversationRequestDecider decider) {

        appConversationRequestService.reopen(appConversationRequest.getId(), state, decider);

        appChatAnswerRegistry.letGo(answer.getId());
    }

    private void resume(
        AppConversationMessage answer, AppConversationRequest appConversationRequest,
        AppConversationRequestState state, Job job, Map<String, Object> data, Responder responder) {

        long answerId = answer.getId();
        AppConversationRequestDecider decider = appConversationRequest.getDecider();

        JobResumeOutcome jobResumeOutcome;

        try {
            String resumeToken = AppChatRequestReader.fetchJobResumeId(job)
                .flatMap(jobResumeId -> ApprovalFormUrls.buildResumeToken(jobResumeId, approvalTokens))
                .orElseThrow();
            SseStreamBridge sseStreamBridge = appChatAnswerRegistry.resume(answerId);

            jobResumeOutcome = webhookWorkflowExecutor.resumeStreaming(resumeToken, data, responder, sseStreamBridge);
        } catch (RuntimeException runtimeException) {
            reopen(answer, appConversationRequest, state, decider);

            throw newFailedException(runtimeException);
        }

        switch (jobResumeOutcome) {
            case OK -> appConversationService.updateLastWaitedDate(answerId, Instant.now());
            case GONE, JOB_FAILED -> {
                appConversationRequestService.changeState(
                    appConversationRequest.getId(), state, getClosedState(appConversationRequest));

                appChatAnswerRegistry.letGo(answerId);

                throw newClosedException();
            }
            case NOT_ALLOWED, REVIEWER_REQUIRED -> {
                AppConversationRequestDecider currentDecider = appChatRequestReader.readDecider(answer, job);

                reopen(
                    answer, appConversationRequest, state,
                    currentDecider == AppConversationRequestDecider.PERSON
                        ? AppConversationRequestDecider.SOMEONE_ELSE : currentDecider);

                throw newNotAllowedException();
            }
            default -> {
                log.warn("The run of answer {} did not take an answer: {}", answerId, jobResumeOutcome);

                reopen(answer, appConversationRequest, state, decider);

                throw newFailedException(null);
            }
        }
    }
}
