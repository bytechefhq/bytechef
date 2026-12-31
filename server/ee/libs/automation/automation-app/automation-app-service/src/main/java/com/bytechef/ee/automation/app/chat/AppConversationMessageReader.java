/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationRequestDTO;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppConversationMessageReader {

    private final AppConversationRequestService appConversationRequestService;
    private final ApplicationProperties applicationProperties;
    private final ApprovalTokens approvalTokens;
    private final JobService jobService;

    @SuppressFBWarnings("EI")
    public AppConversationMessageReader(
        AppConversationRequestService appConversationRequestService, ApplicationProperties applicationProperties,
        ApprovalTokens approvalTokens, JobService jobService) {

        this.appConversationRequestService = appConversationRequestService;
        this.applicationProperties = applicationProperties;
        this.approvalTokens = approvalTokens;
        this.jobService = jobService;
    }

    public AppConversationMessageDTO getMessage(AppConversationMessage message) {
        return new AppConversationMessageDTO(message, List.of(), toRequests(message, getStoredRequests(message)));
    }

    public List<AppConversationMessageDTO> getMessages(
        List<AppConversationMessage> messages, Map<Long, List<AppChatFileDTO>> files) {

        List<Long> messageIds = messages.stream()
            .map(AppConversationMessage::getId)
            .toList();

        Map<Long, List<AppConversationRequest>> requests = new HashMap<>();

        for (AppConversationRequest appConversationRequest : appConversationRequestService.getRequests(messageIds)) {
            List<AppConversationRequest> messageRequests = requests.computeIfAbsent(
                appConversationRequest.getMessageId(), messageId -> new ArrayList<>());

            messageRequests.add(appConversationRequest);
        }

        return messages.stream()
            .map(message -> new AppConversationMessageDTO(
                message, files.getOrDefault(message.getId(), List.of()),
                toRequests(message, requests.getOrDefault(message.getId(), List.of()))))
            .toList();
    }

    List<AppConversationRequest> getStoredRequests(AppConversationMessage message) {
        return appConversationRequestService.getRequests(List.of(message.getId()));
    }

    List<AppConversationRequestDTO> toRequests(
        AppConversationMessage message, List<AppConversationRequest> appConversationRequests) {

        return appConversationRequests.stream()
            .map(appConversationRequest -> toRequest(message, appConversationRequest))
            .toList();
    }

    private Optional<String> fetchFormUrl(
        AppConversationMessage message, AppConversationRequest appConversationRequest,
        AppConversationRequestContent content) {

        if (!appConversationRequest.isOpen() || !hasForm(appConversationRequest.getDecider(), content)) {
            return Optional.empty();
        }

        return Optional.ofNullable(message.getJobId())
            .flatMap(jobService::fetchJob)
            .filter(job -> isWaitingOn(job, appConversationRequest))
            .flatMap(AppChatRequestReader::fetchJobResumeId)
            .flatMap(jobResumeId -> ApprovalFormUrls.buildFormUrl(
                applicationProperties.getPublicUrl(), jobResumeId, approvalTokens,
                appConversationRequest.getExpiresDate()));
    }

    private static boolean hasForm(AppConversationRequestDecider decider, AppConversationRequestContent content) {
        return switch (decider) {
            case ADMINISTRATOR, SOMEONE_ELSE_ASKED -> false;
            case PERSON -> content.needsForm();
            case SOMEONE_ELSE -> true;
        };
    }

    private static boolean isWaitingOn(Job job, AppConversationRequest appConversationRequest) {
        return AppChatRequestReader.isWaitingForPerson(job) &&
            AppChatRequestReader.fetchFingerprint(job)
                .filter(fingerprint -> fingerprint.equals(appConversationRequest.getFingerprint()))
                .isPresent();
    }

    private AppConversationRequestDTO toRequest(
        AppConversationMessage message, AppConversationRequest appConversationRequest) {

        AppConversationRequestContent content = appConversationRequest.getContent();

        @Nullable
        String formUrl = fetchFormUrl(message, appConversationRequest, content).orElse(null);

        return new AppConversationRequestDTO(appConversationRequest, content, formUrl);
    }
}
