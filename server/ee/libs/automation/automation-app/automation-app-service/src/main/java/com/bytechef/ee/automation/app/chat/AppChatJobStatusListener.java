/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.async.config.AsyncConfiguration;
import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.coordinator.event.listener.ApplicationEventListener;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppChatJobStatusListener implements ApplicationEventListener {

    private static final Logger log = LoggerFactory.getLogger(AppChatJobStatusListener.class);

    private static final Set<Job.Status> IGNORED_STATUSES = EnumSet.of(Job.Status.CREATED, Job.Status.STARTED);

    private final AppChatAnswerFinisher appChatAnswerFinisher;
    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final Executor appChatExecutor;
    private final AppChatPauseHandler appChatPauseHandler;
    private final AppConversationService appConversationService;
    private final JobService jobService;
    private final Semaphore semaphore;

    @SuppressFBWarnings("EI")
    public AppChatJobStatusListener(
        AppChatAnswerFinisher appChatAnswerFinisher, AppChatAnswerRegistry appChatAnswerRegistry,
        @Qualifier(AsyncConfiguration.APP_CHAT_EXECUTOR) Executor appChatExecutor,
        AppChatPauseHandler appChatPauseHandler, ApplicationProperties applicationProperties,
        AppConversationService appConversationService, JobService jobService) {

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        this.appChatAnswerFinisher = appChatAnswerFinisher;
        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatExecutor = appChatExecutor;
        this.appChatPauseHandler = appChatPauseHandler;
        this.appConversationService = appConversationService;
        this.jobService = jobService;
        this.semaphore = new Semaphore(chat.getEventConcurrencyLimit());
    }

    @Override
    public void onApplicationEvent(ApplicationEvent applicationEvent) {
        if (applicationEvent instanceof JobStatusApplicationEvent jobStatusApplicationEvent &&
            !IGNORED_STATUSES.contains(jobStatusApplicationEvent.getStatus())) {

            long jobId = jobStatusApplicationEvent.getJobId();

            appChatExecutor.execute(() -> runWithPermit(jobId, () -> handle(jobId)));
        }
    }

    private void handle(long jobId) {
        jobService.fetchJob(jobId)
            .filter(job -> MapUtils.getBoolean(job.getMetadata(), MetadataConstants.STARTED_FROM_APP, false))
            .ifPresent(this::handle);
    }

    private void handle(Job job) {
        if (job.getStatus() == Job.Status.WAITING) {
            appChatPauseHandler.handleWait(job);
        } else {
            appConversationService.fetchAnswerByJobId(Objects.requireNonNull(job.getId()))
                .ifPresent(answer -> handleEnd(answer, job));
        }
    }

    private void handleEnd(AppConversationMessage answer, Job job) {
        CompletableFuture<Void> textStored = appChatAnswerRegistry.whenTextIsStored(answer);

        if (textStored.isDone()) {
            appChatAnswerFinisher.finish(answer, job);

            return;
        }

        long jobId = Objects.requireNonNull(job.getId());
        String tenantId = TenantContext.getCurrentTenantId();

        textStored.thenRun(
            () -> appChatExecutor.execute(
                () -> TenantContext.runWithTenantId(
                    tenantId, () -> runWithPermit(jobId, () -> appChatAnswerFinisher.finish(answer, job)))));
    }

    private void runWithPermit(long jobId, Runnable runnable) {
        if (!semaphore.tryAcquire()) {
            log.debug("Left the state of job {} to the sweep of app chats", jobId);

            return;
        }

        try {
            runnable.run();
        } catch (RuntimeException runtimeException) {
            log.error("Could not handle the state of job {} for the chats of apps", jobId, runtimeException);
        } finally {
            semaphore.release();
        }
    }
}
