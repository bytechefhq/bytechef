/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.async.config.AsyncConfiguration;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.event.JobResumedEvent;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatRequestListener {

    private static final Logger log = LoggerFactory.getLogger(AppChatRequestListener.class);

    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final Executor appChatExecutor;
    private final AppConversationRequestService appConversationRequestService;
    private final AppConversationService appConversationService;
    private final ApprovalTokens approvalTokens;

    @SuppressFBWarnings("EI")
    public AppChatRequestListener(
        AppChatAnswerRegistry appChatAnswerRegistry,
        @Qualifier(AsyncConfiguration.APP_CHAT_EXECUTOR) Executor appChatExecutor,
        AppConversationRequestService appConversationRequestService, AppConversationService appConversationService,
        ApprovalTokens approvalTokens) {

        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatExecutor = appChatExecutor;
        this.appConversationRequestService = appConversationRequestService;
        this.appConversationService = appConversationService;
        this.approvalTokens = approvalTokens;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onJobResumed(JobResumedEvent jobResumedEvent) {
        Optional<JobResumeId> jobResumeIdOptional = approvalTokens.resolveJobResumeIdForComparison(
            jobResumedEvent.jobResumeId());

        if (jobResumeIdOptional.isEmpty()) {
            return;
        }

        JobResumeId jobResumeId = jobResumeIdOptional.get();
        String tenantId = TenantContext.getCurrentTenantId();

        appChatExecutor.execute(() -> {
            try {
                TenantContext.runWithTenantId(tenantId, () -> closeRequest(jobResumeId));
            } catch (RuntimeException runtimeException) {
                log.warn(
                    "Could not close the request of job {}, the sweep of app chats closes it", jobResumeId.getJobId(),
                    runtimeException);
            }
        });
    }

    private void closeRequest(JobResumeId jobResumeId) {
        AppConversationMessage answer = appConversationService.fetchAnswerByJobId(jobResumeId.getJobId())
            .orElse(null);

        if (answer == null) {
            return;
        }

        long answerId = answer.getId();

        if (appConversationRequestService.closeRequest(answerId, AppChatRequestReader.toFingerprint(jobResumeId))) {
            appConversationService.updateLastWaitedDate(answerId, Instant.now());

            appChatAnswerRegistry.showRequests(answerId);
        }
    }
}
