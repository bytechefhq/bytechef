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
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.util.WorkflowCallResults;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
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
public class AppChatAnswerFinisher {

    private static final Logger log = LoggerFactory.getLogger(AppChatAnswerFinisher.class);

    private static final String GUARDRAIL = "guardrail";
    private static final String MESSAGE = "message";
    private static final String RESPONSE = "response";

    private final AppConversationService appConversationService;
    private final ApplicationProperties applicationProperties;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;

    @SuppressFBWarnings("EI")
    public AppChatAnswerFinisher(
        AppConversationService appConversationService, ApplicationProperties applicationProperties,
        TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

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
            case FAILED -> end(answer, AppConversationMessageState.FAILED);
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

        Optional<String> replyOptional = readReply(job);

        if (replyOptional.isEmpty()) {
            end(answer, AppConversationMessageState.FAILED);

            return;
        }

        String text = AppChatFileAddresses.replace(replyOptional.get());
        int maxAnswerLength = Math.max(1, chat.getMaxAnswerLength());

        if (text.length() > maxAnswerLength) {
            appConversationService.updateEndReason(answer.getId(), AppConversationEndReason.TOO_LONG);

            boolean splitsCharacter = Character.isSurrogatePair(
                text.charAt(maxAnswerLength - 1), text.charAt(maxAnswerLength));

            text = text.substring(0, splitsCharacter ? maxAnswerLength - 1 : maxAnswerLength);
        }

        appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.COMPLETED, text);
    }

    private void end(AppConversationMessage answer, AppConversationMessageState state) {
        appConversationService.finishAnswer(answer.getId(), state, answer.getText());
    }

    private Optional<String> readReply(Job job) {
        return WorkflowCallResults.fetchCallableResponseOutput(job, taskExecutionService, taskFileStorage)
            .map(output -> output instanceof Map<?, ?> outputMap ? toText(outputMap.get(MESSAGE)) : toText(output));
    }

    private static String toText(@Nullable Object message) {
        if (message == null) {
            return "";
        }

        if (message instanceof String text) {
            return text;
        }

        if (message instanceof Map<?, ?> messageMap && messageMap.containsKey(GUARDRAIL) &&
            messageMap.containsKey(RESPONSE)) {

            return toText(messageMap.get(RESPONSE));
        }

        return JsonUtils.write(message);
    }
}
