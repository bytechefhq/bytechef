/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppChatUsageService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConversationRetentionJobTest {

    private final AppChatJobStopper appChatJobStopper = mock(AppChatJobStopper.class);
    private final AppChatUsageService appChatUsageService = mock(AppChatUsageService.class);
    private final AppConversationRemover appConversationRemover = mock(AppConversationRemover.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final AppPreviewMessageService appPreviewMessageService = mock(AppPreviewMessageService.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<TenantService> tenantServiceObjectProvider = mock(ObjectProvider.class);

    private final AppConversationRetentionJob appConversationRetentionJob = new AppConversationRetentionJob(
        appChatJobStopper, appChatUsageService, appConversationRemover, appConversationService,
        applicationProperties, appPreviewMessageService, tenantServiceObjectProvider);

    @BeforeEach
    void beforeEach() {
        setRetentionDays(90);
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testWaitingAnswerIsStoppedAndItsConversationStaysUntilTheNextRun() {
        AppConversation conversation = newConversation(1L);
        AppConversationMessage answer = new AppConversationMessage();

        answer.setJobId(7L);
        conversation.setRunningMessageId(71L);

        when(appConversationService.getExpiredConversations(any(), anyInt()))
            .thenReturn(List.of(conversation))
            .thenReturn(List.of());
        when(appConversationService.fetchAnswer(71L)).thenReturn(Optional.of(answer));

        appConversationRetentionJob.purgeExpiredConversations();

        verify(appConversationService).updateEndReason(71L, AppConversationEndReason.TIME_LIMIT);
        verify(appChatJobStopper).stop(7L);
        verify(appConversationRemover, never()).remove(any());
    }

    @Test
    void testExpiredConversationsAreRemovedInGroups() {
        AppConversation firstConversation = newConversation(1L);
        AppConversation secondConversation = newConversation(2L);

        when(appConversationService.getExpiredConversations(any(), anyInt()))
            .thenReturn(List.of(firstConversation))
            .thenReturn(List.of(secondConversation))
            .thenReturn(List.of());

        appConversationRetentionJob.purgeExpiredConversations();

        verify(appConversationRemover).remove(firstConversation);
        verify(appConversationRemover).remove(secondConversation);

        ArgumentCaptor<Instant> instantCaptor = ArgumentCaptor.forClass(Instant.class);

        verify(appConversationService, times(3)).getExpiredConversations(instantCaptor.capture(), anyInt());

        Instant now = Instant.now();

        assertThat(instantCaptor.getValue()).isBetween(
            now.minus(Duration.ofDays(90))
                .minusSeconds(60),
            now.minus(Duration.ofDays(90)));
    }

    @Test
    void testConversationThatStaysDoesNotKeepTheJobBusy() {
        AppConversation appConversation = newConversation(1L);

        when(appConversationService.getExpiredConversations(any(), anyInt())).thenReturn(List.of(appConversation));

        appConversationRetentionJob.purgeExpiredConversations();

        verify(appConversationRemover, times(1)).remove(appConversation);
    }

    @Test
    void testPartlyDeletedConversationIsTriedAgainAndAFailureStopsNothing() {
        AppConversation brokenConversation = newConversation(1L);
        AppConversation appConversation = newConversation(2L);

        when(appConversationService.getPartlyDeletedConversations()).thenReturn(
            List.of(brokenConversation, appConversation));
        doThrow(new IllegalStateException("broken")).when(appConversationRemover)
            .remove(brokenConversation);

        appConversationRetentionJob.purgeExpiredConversations();

        verify(appConversationRemover).remove(appConversation);
    }

    @Test
    void testOldPreviewMessagesAreDeletedAlsoWhenConversationsAreKept() {
        setRetentionDays(0);

        appConversationRetentionJob.purgeExpiredConversations();

        ArgumentCaptor<Instant> instantCaptor = ArgumentCaptor.forClass(Instant.class);

        verify(appPreviewMessageService).deleteMessages(instantCaptor.capture());

        Instant now = Instant.now();

        assertThat(instantCaptor.getValue()).isBetween(
            now.minus(Duration.ofDays(1))
                .minusSeconds(60),
            now.minus(Duration.ofDays(1)));
    }

    @Test
    void testOldUsageIsDeleted() {
        appConversationRetentionJob.purgeExpiredConversations();

        verify(appChatUsageService).deleteUsages(
            LocalDate.now(ZoneOffset.UTC)
                .minusDays(7));
    }

    @Test
    void testZeroDaysKeepEveryConversation() {
        setRetentionDays(0);

        appConversationRetentionJob.purgeExpiredConversations();

        verify(appConversationService, never()).getExpiredConversations(any(), anyInt());
    }

    @Test
    void testEveryTenantIsPurged() {
        TenantService tenantService = mock(TenantService.class);
        List<String> purgedTenantIds = new ArrayList<>();

        when(tenantServiceObjectProvider.getIfAvailable()).thenReturn(tenantService);
        when(tenantService.getTenantIds()).thenReturn(List.of("tenant1", "tenant2"));
        when(appConversationService.getPartlyDeletedConversations()).thenAnswer(invocation -> {
            String tenantId = TenantContext.getCurrentTenantId();

            purgedTenantIds.add(tenantId);

            if ("tenant1".equals(tenantId)) {
                throw new IllegalStateException("schema unavailable");
            }

            return List.of();
        });

        appConversationRetentionJob.purgeExpiredConversations();

        assertThat(purgedTenantIds).containsExactly("tenant1", "tenant2");
    }

    @Test
    void testPurgeRunsOnOneCoordinatorAtATime() throws NoSuchMethodException {
        Method method = AppConversationRetentionJob.class.getMethod("purgeExpiredConversations");

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("purgeExpiredAppConversations");
        assertThat(AppConversationRetentionJob.class).hasAnnotation(ConditionalOnCoordinator.class);
    }

    private static AppConversation newConversation(long id) {
        AppConversation appConversation = new AppConversation();

        appConversation.setId(id);

        return appConversation;
    }

    private void setRetentionDays(int retentionDays) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setRetentionDays(retentionDays);
    }
}
