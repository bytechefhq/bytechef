/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppChatUsageService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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
public class AppConversationRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(AppConversationRetentionJob.class);

    private static final int GROUP_SIZE = 100;
    private static final Duration PREVIEW_MESSAGE_RETENTION = Duration.ofDays(1);
    private static final int USAGE_RETENTION_DAYS = 7;

    private final AppChatJobStopper appChatJobStopper;
    private final AppChatUsageService appChatUsageService;
    private final AppConversationRemover appConversationRemover;
    private final AppConversationService appConversationService;
    private final ApplicationProperties applicationProperties;
    private final AppPreviewMessageService appPreviewMessageService;
    private final ObjectProvider<TenantService> tenantServiceObjectProvider;

    @SuppressFBWarnings("EI")
    public AppConversationRetentionJob(
        AppChatJobStopper appChatJobStopper, AppChatUsageService appChatUsageService,
        AppConversationRemover appConversationRemover, AppConversationService appConversationService,
        ApplicationProperties applicationProperties, AppPreviewMessageService appPreviewMessageService,
        ObjectProvider<TenantService> tenantServiceObjectProvider) {

        this.appChatJobStopper = appChatJobStopper;
        this.appChatUsageService = appChatUsageService;
        this.appConversationRemover = appConversationRemover;
        this.appConversationService = appConversationService;
        this.applicationProperties = applicationProperties;
        this.appPreviewMessageService = appPreviewMessageService;
        this.tenantServiceObjectProvider = tenantServiceObjectProvider;
    }

    @Scheduled(cron = "${bytechef.app.chat.retention-cron:0 45 2 * * *}")
    @SchedulerLock(name = "purgeExpiredAppConversations", lockAtLeastFor = "PT5M", lockAtMostFor = "PT1H")
    public void purgeExpiredConversations() {
        TenantService tenantService = tenantServiceObjectProvider.getIfAvailable();

        if (tenantService == null) {
            purgeCurrentTenant();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, this::purgeCurrentTenant);
            } catch (RuntimeException runtimeException) {
                log.warn("The retention of app conversations failed for tenant {}", tenantId, runtimeException);
            }
        }
    }

    private void purgeCurrentTenant() {
        appChatUsageService.deleteUsages(
            LocalDate.now(ZoneOffset.UTC)
                .minusDays(USAGE_RETENTION_DAYS));

        appPreviewMessageService.deleteMessages(
            Instant.now()
                .minus(PREVIEW_MESSAGE_RETENTION));

        for (AppConversation appConversation : appConversationService.getPartlyDeletedConversations()) {
            remove(appConversation);
        }

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        if (chat.getRetentionDays() <= 0) {
            log.debug("The retention of app conversations is disabled");

            return;
        }

        Instant lastMessageBefore = Instant.now()
            .minus(Duration.ofDays(chat.getRetentionDays()));

        Set<Long> visitedConversationIds = new HashSet<>();
        List<AppConversation> appConversations = appConversationService.getExpiredConversations(
            lastMessageBefore, GROUP_SIZE);

        while (visitedConversationIds.addAll(getIds(appConversations))) {
            appConversations.forEach(this::remove);

            appConversations = appConversationService.getExpiredConversations(lastMessageBefore, GROUP_SIZE);
        }
    }

    private static List<Long> getIds(List<AppConversation> appConversations) {
        return appConversations.stream()
            .map(AppConversation::getId)
            .toList();
    }

    private void remove(AppConversation appConversation) {
        try {
            Long answerId = appConversation.getRunningMessageId();

            if (answerId != null) {
                stopAnswer(answerId);

                return;
            }

            appConversationRemover.remove(appConversation);
        } catch (RuntimeException runtimeException) {
            log.warn("Could not remove app conversation {}", appConversation.getId(), runtimeException);
        }
    }

    private void stopAnswer(long answerId) {
        appConversationService.updateEndReason(answerId, AppConversationEndReason.TIME_LIMIT);

        appConversationService.fetchAnswer(answerId)
            .map(AppConversationMessage::getJobId)
            .ifPresent(appChatJobStopper::stop);
    }
}
