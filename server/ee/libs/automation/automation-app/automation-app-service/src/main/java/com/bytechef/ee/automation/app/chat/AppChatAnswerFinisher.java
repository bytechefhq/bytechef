/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatTexts.Reply;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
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
public class AppChatAnswerFinisher {

    private static final Logger log = LoggerFactory.getLogger(AppChatAnswerFinisher.class);

    private static final String MESSAGE = "message";

    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatFileStore appChatFileStore;
    private final AppConversationRequestService appConversationRequestService;
    private final AppConversationService appConversationService;
    private final ApplicationProperties applicationProperties;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;

    @SuppressFBWarnings("EI")
    public AppChatAnswerFinisher(
        AppChatAnswerRegistry appChatAnswerRegistry, AppChatFileStore appChatFileStore,
        AppConversationRequestService appConversationRequestService, AppConversationService appConversationService,
        ApplicationProperties applicationProperties, TaskExecutionService taskExecutionService,
        TaskFileStorage taskFileStorage) {

        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatFileStore = appChatFileStore;
        this.appConversationRequestService = appConversationRequestService;
        this.appConversationService = appConversationService;
        this.applicationProperties = applicationProperties;
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
    }

    public void finish(AppConversationMessage answer, Job job) {
        switch (job.getStatus()) {
            case COMPLETED -> complete(answer, job);
            case CANCELLED, STOPPED -> {
                appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.PERSON);

                end(answer, AppConversationMessageState.STOPPED);
            }
            case FAILED -> {
                if (JobSuspends.isApprovalExpired(job)) {
                    appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.EXPIRED);

                    end(answer, AppConversationMessageState.STOPPED, AppConversationRequestState.EXPIRED);
                } else {
                    end(answer, AppConversationMessageState.FAILED);
                }
            }
            case PAYMENT_REQUIRED -> {
                appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.PAYMENT_REQUIRED);

                end(answer, AppConversationMessageState.FAILED);
            }
            default -> log.debug("Job {} of answer {} goes on", job.getId(), answer.getId());
        }
    }

    public void finishWithoutJob(AppConversationMessage answer) {
        end(
            answer,
            answer.getEndReason() == null ? AppConversationMessageState.FAILED : AppConversationMessageState.STOPPED);
    }

    private void complete(AppConversationMessage answer, Job job) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        Optional<Reply> replyOptional = readReply(job);

        if (replyOptional.isEmpty()) {
            end(answer, AppConversationMessageState.FAILED);

            return;
        }

        long answerId = answer.getId();
        Reply reply = replyOptional.get();

        String text = AppChatTexts.join(
            readLiveText(answerId), readPausedTextLength(answerId),
            new Reply(AppChatFileAddresses.replace(reply.text()), reply.replacesText()));

        int cutLength = AppChatTexts.getCutLength(text, Math.max(1, chat.getMaxAnswerLength()));

        if (cutLength < text.length()) {
            appConversationService.updateEndReason(answerId, AppConversationEndReason.TOO_LONG);

            text = text.substring(0, cutLength);
        }

        appConversationRequestService.closeOpenRequests(answerId, AppConversationRequestState.CLOSED);

        appConversationService.finishAnswer(answerId, AppConversationMessageState.COMPLETED, text);

        appChatAnswerRegistry.end(answerId);

        appChatFileStore.deleteRunFiles(answer.getConversationId(), answerId);
    }

    private void end(AppConversationMessage answer, AppConversationMessageState state) {
        end(answer, state, AppConversationRequestState.CLOSED);
    }

    private void end(
        AppConversationMessage answer, AppConversationMessageState state, AppConversationRequestState requestState) {

        long answerId = answer.getId();

        appChatAnswerRegistry.save(answerId);

        appConversationRequestService.closeOpenRequests(answerId, requestState);

        appConversationService.finishAnswer(answerId, state);

        appChatAnswerRegistry.end(answerId);

        appChatFileStore.deleteRunFiles(answer.getConversationId(), answerId);
    }

    private String readLiveText(long answerId) {
        return appChatAnswerRegistry.fetchText(answerId)
            .or(() -> appConversationService.fetchAnswer(answerId)
                .map(AppConversationMessage::getText))
            .orElse("");
    }

    private int readPausedTextLength(long answerId) {
        return appConversationService.fetchAnswer(answerId)
            .map(AppConversationMessage::getPausedTextLength)
            .orElse(0);
    }

    private Optional<Reply> readReply(Job job) {
        return WorkflowCallResults.fetchCallableResponseOutput(job, taskExecutionService, taskFileStorage)
            .map(output -> AppChatTexts.toReply(
                output instanceof Map<?, ?> outputMap ? outputMap.get(MESSAGE) : output));
    }
}
