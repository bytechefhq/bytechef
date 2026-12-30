/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.JobStatusApplicationEvent;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatJobStatusListenerTest {

    private static final int EVENT_CONCURRENCY_LIMIT = 2;
    private static final long JOB_ID = 7L;

    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppChatAnswerFinisher appChatAnswerFinisher = mock(AppChatAnswerFinisher.class);
    private final AppChatPauseHandler appChatPauseHandler = mock(AppChatPauseHandler.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final JobService jobService = mock(JobService.class);
    private final List<Runnable> tasks = new ArrayList<>();

    private AppChatJobStatusListener appChatJobStatusListener;

    @BeforeEach
    void beforeEach() {
        appChatJobStatusListener = new AppChatJobStatusListener(
            appChatAnswerFinisher, appChatAnswerRegistry, tasks::add, appChatPauseHandler, newApplicationProperties(),
            appConversationService, jobService);

        when(appChatAnswerRegistry.whenTextIsStored(any())).thenReturn(CompletableFuture.completedFuture(null));
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testEventThreadMakesNoQuery() {
        appChatJobStatusListener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, Job.Status.COMPLETED));

        assertThat(tasks).hasSize(1);
        verifyNoInteractions(appConversationService, jobService);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED", "STARTED"
    })
    void testStartIsIgnored(Job.Status status) {
        appChatJobStatusListener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, status));

        assertThat(tasks).isEmpty();
    }

    @Test
    void testEventIsDroppedWhenAllPermitsAreTaken() {
        when(jobService.fetchJob(anyLong())).thenAnswer(invocation -> {
            long jobId = invocation.getArgument(0);

            if (jobId < EVENT_CONCURRENCY_LIMIT) {
                appChatJobStatusListener.onApplicationEvent(
                    new JobStatusApplicationEvent(jobId + 1, Job.Status.COMPLETED));

                Runnable nestedTask = tasks.getLast();

                nestedTask.run();
            }

            return Optional.empty();
        });

        appChatJobStatusListener.onApplicationEvent(new JobStatusApplicationEvent(0L, Job.Status.COMPLETED));

        Runnable task = tasks.getFirst();

        task.run();

        verify(jobService, times(EVENT_CONCURRENCY_LIMIT)).fetchJob(anyLong());
        verify(jobService, never()).fetchJob((long) EVENT_CONCURRENCY_LIMIT);
    }

    @Test
    void testPermitIsFreeAgainAfterAFailure() {
        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("database unavailable"));

        for (int count = 0; count <= EVENT_CONCURRENCY_LIMIT; count++) {
            tasks.clear();

            publish(Job.Status.COMPLETED);
        }

        verify(jobService, times(EVENT_CONCURRENCY_LIMIT + 1)).fetchJob(JOB_ID);
    }

    @Test
    void testOtherEventIsIgnored() {
        appChatJobStatusListener.onApplicationEvent(mock(ApplicationEvent.class));

        assertThat(tasks).isEmpty();
    }

    @Test
    void testJobOutsideAppsIsNotLookedUp() {
        stubJob(Job.Status.COMPLETED, Map.of());

        publish(Job.Status.COMPLETED);

        verifyNoInteractions(appConversationService, appChatAnswerFinisher, appChatPauseHandler);
    }

    @Test
    void testUnknownJobIsIgnored() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        publish(Job.Status.COMPLETED);

        verifyNoInteractions(appConversationService);
    }

    @Test
    void testRunOfAnAppWithoutAnAnswerIsIgnored() {
        stubJob(Job.Status.COMPLETED, Map.of(MetadataConstants.STARTED_FROM_APP, true));

        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.empty());

        publish(Job.Status.COMPLETED);

        verifyNoInteractions(appChatAnswerFinisher);
    }

    @Test
    void testEndGoesToTheFinisher() {
        AppConversationMessage answer = new AppConversationMessage();
        Job job = stubJob(Job.Status.COMPLETED, Map.of(MetadataConstants.STARTED_FROM_APP, true));

        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.of(answer));

        publish(Job.Status.COMPLETED);

        verify(appChatAnswerFinisher).finish(answer, job);
    }

    @Test
    void testEndWaitsForTheTextWithoutAPermit() {
        AppConversationMessage answer = new AppConversationMessage();
        Job job = stubJob(Job.Status.COMPLETED, Map.of(MetadataConstants.STARTED_FROM_APP, true));
        CompletableFuture<Void> textStored = new CompletableFuture<>();

        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.of(answer));
        when(appChatAnswerRegistry.whenTextIsStored(answer)).thenReturn(textStored);

        for (int count = 0; count <= EVENT_CONCURRENCY_LIMIT; count++) {
            tasks.clear();

            publish(Job.Status.COMPLETED);
        }

        verify(jobService, times(EVENT_CONCURRENCY_LIMIT + 1)).fetchJob(JOB_ID);
        verifyNoInteractions(appChatAnswerFinisher);

        tasks.clear();

        textStored.complete(null);

        assertThat(tasks).hasSize(EVENT_CONCURRENCY_LIMIT + 1);

        verifyNoInteractions(appChatAnswerFinisher);

        Runnable task = tasks.getFirst();

        task.run();

        verify(appChatAnswerFinisher).finish(answer, job);
    }

    @Test
    void testEndAfterTheWaitRunsInTheTenantOfTheJob() {
        CompletableFuture<Void> textStored = new CompletableFuture<>();
        List<String> tenantIds = new ArrayList<>();

        stubJob(Job.Status.COMPLETED, Map.of(MetadataConstants.STARTED_FROM_APP, true));

        when(appConversationService.fetchAnswerByJobId(JOB_ID)).thenReturn(Optional.of(new AppConversationMessage()));
        when(appChatAnswerRegistry.whenTextIsStored(any())).thenReturn(textStored);
        doAnswer(invocation -> tenantIds.add(TenantContext.getCurrentTenantId())).when(appChatAnswerFinisher)
            .finish(any(), any());

        TenantContext.setCurrentTenantId("000001");

        publish(Job.Status.COMPLETED);

        TenantContext.resetCurrentTenantId();

        textStored.complete(null);

        Runnable task = tasks.getLast();

        task.run();

        assertThat(tenantIds).containsExactly("000001");
    }

    @Test
    void testRealStateOfTheJobCounts() {
        Job job = stubJob(Job.Status.WAITING, Map.of(MetadataConstants.STARTED_FROM_APP, true));

        publish(Job.Status.STOPPED);

        verify(appChatPauseHandler).handleWait(job);
        verifyNoInteractions(appChatAnswerFinisher);
    }

    @Test
    void testFailureStaysInTheTask() {
        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("no database"));

        assertThatCode(() -> publish(Job.Status.COMPLETED)).doesNotThrowAnyException();
    }

    private static ApplicationProperties newApplicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setEventConcurrencyLimit(EVENT_CONCURRENCY_LIMIT);

        return applicationProperties;
    }

    private void publish(Job.Status status) {
        appChatJobStatusListener.onApplicationEvent(new JobStatusApplicationEvent(JOB_ID, status));

        tasks.forEach(Runnable::run);
    }

    private Job stubJob(Job.Status status, Map<String, ?> metadata) {
        Job job = new Job(JOB_ID);

        job.setMetadata(metadata);
        job.setStatus(status);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        return job;
    }
}
