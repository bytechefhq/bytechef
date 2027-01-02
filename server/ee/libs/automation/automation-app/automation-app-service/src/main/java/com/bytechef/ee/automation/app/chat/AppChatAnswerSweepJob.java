/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppChatAnswerSweepJob {

    private static final Logger log = LoggerFactory.getLogger(AppChatAnswerSweepJob.class);

    private static final Duration LISTENER_TIME_LIMIT = Duration.ofSeconds(10);
    private static final int MAX_OWNERLESS_CONVERSATIONS = 100;
    private static final Set<Job.Status> OPEN_STATUSES = EnumSet.of(
        Job.Status.CREATED, Job.Status.STARTED, Job.Status.WAITING);
    private static final Duration START_TIME_LIMIT = Duration.ofMinutes(2);

    private final AppChatAnswerFinisher appChatAnswerFinisher;
    private final AppChatAnswerRegistry appChatAnswerRegistry;
    private final AppChatFileStore appChatFileStore;
    private final AppChatJobStopper appChatJobStopper;
    private final AppChatPauseHandler appChatPauseHandler;
    private final AppConversationRemover appConversationRemover;
    private final AppConversationRequestService appConversationRequestService;
    private final AppConversationService appConversationService;
    private final ApplicationProperties applicationProperties;
    private final Clock clock;
    private final JobService jobService;
    private final ObjectProvider<TenantService> tenantServiceObjectProvider;

    @Autowired
    @SuppressFBWarnings("EI")
    public AppChatAnswerSweepJob(
        AppChatAnswerFinisher appChatAnswerFinisher, AppChatAnswerRegistry appChatAnswerRegistry,
        AppChatFileStore appChatFileStore, AppChatJobStopper appChatJobStopper,
        AppChatPauseHandler appChatPauseHandler, AppConversationRemover appConversationRemover,
        AppConversationRequestService appConversationRequestService, AppConversationService appConversationService,
        ApplicationProperties applicationProperties, JobService jobService,
        ObjectProvider<TenantService> tenantServiceObjectProvider) {

        this(
            appChatAnswerFinisher, appChatAnswerRegistry, appChatFileStore, appChatJobStopper, appChatPauseHandler,
            appConversationRemover, appConversationRequestService, appConversationService, applicationProperties,
            Clock.systemUTC(), jobService, tenantServiceObjectProvider);
    }

    @SuppressFBWarnings("EI")
    AppChatAnswerSweepJob(
        AppChatAnswerFinisher appChatAnswerFinisher, AppChatAnswerRegistry appChatAnswerRegistry,
        AppChatFileStore appChatFileStore, AppChatJobStopper appChatJobStopper,
        AppChatPauseHandler appChatPauseHandler, AppConversationRemover appConversationRemover,
        AppConversationRequestService appConversationRequestService, AppConversationService appConversationService,
        ApplicationProperties applicationProperties, Clock clock, JobService jobService,
        ObjectProvider<TenantService> tenantServiceObjectProvider) {

        this.appChatAnswerFinisher = appChatAnswerFinisher;
        this.appChatAnswerRegistry = appChatAnswerRegistry;
        this.appChatFileStore = appChatFileStore;
        this.appChatJobStopper = appChatJobStopper;
        this.appChatPauseHandler = appChatPauseHandler;
        this.appConversationRemover = appConversationRemover;
        this.appConversationRequestService = appConversationRequestService;
        this.appConversationService = appConversationService;
        this.applicationProperties = applicationProperties;
        this.clock = clock;
        this.jobService = jobService;
        this.tenantServiceObjectProvider = tenantServiceObjectProvider;
    }

    @Scheduled(cron = "${bytechef.app.chat.sweep-cron:20 * * * * *}")
    @SchedulerLock(name = "sweepAppChatAnswers", lockAtLeastFor = "PT30S", lockAtMostFor = "PT5M")
    public void sweepAnswers() {
        TenantService tenantService = tenantServiceObjectProvider.getIfAvailable();

        if (tenantService == null) {
            sweepCurrentTenant();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, this::sweepCurrentTenant);
            } catch (RuntimeException runtimeException) {
                log.warn("The sweep of app chats failed for tenant {}", tenantId, runtimeException);
            }
        }
    }

    private void finish(AppConversationMessage answer, Job job, Instant now) {
        try {
            appChatAnswerFinisher.finish(answer, job);
        } catch (RuntimeException runtimeException) {
            if (!isOverTimeLimit(answer, now)) {
                throw runtimeException;
            }

            log.warn("Gave up reading the end of answer {} of an app chat", answer.getId(), runtimeException);

            appChatAnswerFinisher.finishWithoutJob(answer);
        }
    }

    private boolean isLeftToTheListener(AppConversationMessage answer, Job job, Instant now) {
        Instant endDate = job.getEndDate();

        return endDate != null && endDate.isAfter(now.minus(LISTENER_TIME_LIMIT)) &&
            appChatAnswerRegistry.isTextPending(answer);
    }

    private boolean isOverTimeLimit(AppConversationMessage answer, Instant now) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        Instant lastWaitedDate = answer.getLastWaitedDate();

        Instant startDate = lastWaitedDate == null ? answer.getCreatedDate() : lastWaitedDate;

        return startDate.isBefore(now.minus(chat.getAnswerTimeLimit()));
    }

    private void removeOwnerless(AppConversation appConversation) {
        Long answerId = appConversation.getRunningMessageId();

        if (answerId == null) {
            appConversationRemover.remove(appConversation);

            return;
        }

        appConversationService.fetchAnswer(answerId)
            .ifPresent(answer -> stop(answer, AppConversationEndReason.PERSON));
    }

    private void stop(AppConversationMessage answer, AppConversationEndReason endReason) {
        appConversationService.updateEndReason(answer.getId(), endReason);

        Long jobId = answer.getJobId();

        if (jobId != null) {
            appChatJobStopper.stop(jobId);
        }
    }

    private void sweepAnswer(AppConversationMessage answer) {
        Instant createdDate = answer.getCreatedDate();
        Long jobId = answer.getJobId();
        Instant now = Instant.now(clock);

        if (jobId == null) {
            if (createdDate.isBefore(now.minus(START_TIME_LIMIT))) {
                appChatAnswerFinisher.finishWithoutJob(answer);
            }

            return;
        }

        Job job = jobService.fetchJob(jobId)
            .orElse(null);

        if (job == null) {
            appChatAnswerFinisher.finishWithoutJob(answer);

            return;
        }

        if (!OPEN_STATUSES.contains(job.getStatus())) {
            if (!isLeftToTheListener(answer, job, now)) {
                finish(answer, job, now);
            }

            return;
        }

        if (answer.getEndReason() != null) {
            stop(answer, AppConversationEndReason.TIME_LIMIT);

            return;
        }

        if (appChatPauseHandler.handleWaitOfAnswer(answer, job)) {
            return;
        }

        if (appConversationRequestService.closeOpenRequests(answer.getId(), now) > 0) {
            appChatAnswerRegistry.showRequests(answer.getId());
        }

        if (isOverTimeLimit(answer, now)) {
            stop(answer, AppConversationEndReason.TIME_LIMIT);
        }
    }

    private void sweepCurrentTenant() {
        for (AppConversationMessage answer : appConversationService.getRunningAnswers()) {
            try {
                sweepAnswer(answer);
            } catch (RuntimeException runtimeException) {
                log.warn("Could not check answer {} of an app chat", answer.getId(), runtimeException);
            }
        }

        for (AppConversation appConversation : appConversationService.getOwnerlessConversations(
            MAX_OWNERLESS_CONVERSATIONS)) {

            try {
                removeOwnerless(appConversation);
            } catch (RuntimeException runtimeException) {
                log.warn("Could not remove app conversation {}", appConversation.getId(), runtimeException);
            }
        }

        try {
            appChatFileStore.sweep(Instant.now(clock));
        } catch (RuntimeException runtimeException) {
            log.warn("Could not clean up the files of app chats", runtimeException);
        }
    }
}
