/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatAnswerSweepJobTest {

    private static final long ANSWER_ID = 71L;
    private static final long JOB_ID = 7L;
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    private final AppChatAnswerFinisher appChatAnswerFinisher = mock(AppChatAnswerFinisher.class);
    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppChatJobStopper appChatJobStopper = mock(AppChatJobStopper.class);
    private final AppChatPauseHandler appChatPauseHandler = mock(AppChatPauseHandler.class);
    private final AppConversationRemover appConversationRemover = mock(AppConversationRemover.class);
    private final AppChatFileStore appChatFileStore = mock(AppChatFileStore.class);
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final JobService jobService = mock(JobService.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<TenantService> tenantServiceObjectProvider = mock(ObjectProvider.class);

    private AppChatAnswerSweepJob appChatAnswerSweepJob;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setAnswerTimeLimit(Duration.ofMinutes(10));

        appChatAnswerSweepJob = new AppChatAnswerSweepJob(
            appChatAnswerFinisher, appChatAnswerRegistry, appChatFileStore, appChatJobStopper, appChatPauseHandler,
            appConversationRemover, appConversationRequestService, appConversationService, applicationProperties,
            Clock.fixed(NOW, ZoneOffset.UTC), jobService, tenantServiceObjectProvider);
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "COMPLETED", "FAILED", "STOPPED", "CANCELLED", "PAYMENT_REQUIRED"
    })
    void testAnswerWhoseJobEndedIsFinished(Job.Status status) {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(30));
        Job job = stubJob(status);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher).finish(answer, job);
        verify(appChatFileStore).sweep(NOW);
        verifyNoInteractions(appChatJobStopper);
    }

    @ParameterizedTest
    @CsvSource({
        "true, 5, false", "true, 11, true", "false, 5, true"
    })
    void testFreshEndIsLeftToTheListenerWhileItsTextIsPending(boolean pending, long secondsAgo, boolean finished) {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(30));
        Job job = stubJob(Job.Status.COMPLETED);

        job.setEndDate(NOW.minusSeconds(secondsAgo));

        when(appChatAnswerRegistry.isTextPending(answer)).thenReturn(pending);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher, times(finished ? 1 : 0)).finish(answer, job);
    }

    @Test
    void testAnswerThatCannotBeFinishedEndsAfterTheTimeLimit() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(601));
        Job job = stubJob(Job.Status.COMPLETED);

        doThrow(new IllegalStateException("output unreadable")).when(appChatAnswerFinisher)
            .finish(answer, job);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher).finishWithoutJob(answer);
    }

    @Test
    void testAnswerThatCannotBeFinishedIsTriedAgainWithinTheTimeLimit() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(599));
        Job job = stubJob(Job.Status.COMPLETED);

        doThrow(new IllegalStateException("output unreadable")).when(appChatAnswerFinisher)
            .finish(answer, job);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher, never()).finishWithoutJob(answer);
    }

    @Test
    void testAnswerWithoutAJobFails() {
        AppConversationMessage answer = stubAnswer(null, Duration.ofSeconds(121));

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher).finishWithoutJob(answer);
    }

    @Test
    void testAnswerThatStartsIsLeftAlone() {
        stubAnswer(null, Duration.ofSeconds(119));

        appChatAnswerSweepJob.sweepAnswers();

        verifyNoInteractions(appChatAnswerFinisher);
    }

    @Test
    void testAnswerWhoseJobIsGoneFails() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(30));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher).finishWithoutJob(answer);
    }

    @Test
    void testTimeLimitStopsTheJob() {
        stubAnswer(JOB_ID, Duration.ofSeconds(601));
        stubJob(Job.Status.STARTED);

        appChatAnswerSweepJob.sweepAnswers();

        InOrder inOrder = inOrder(appConversationService, appChatJobStopper);

        inOrder.verify(appConversationService)
            .updateEndReason(ANSWER_ID, AppConversationEndReason.TIME_LIMIT);
        inOrder.verify(appChatJobStopper)
            .stop(JOB_ID);
    }

    @Test
    void testRunningAnswerGoesOn() {
        stubAnswer(JOB_ID, Duration.ofSeconds(599));
        stubJob(Job.Status.STARTED);

        appChatAnswerSweepJob.sweepAnswers();

        verifyNoInteractions(appChatAnswerFinisher, appChatJobStopper);
    }

    @Test
    void testStopThatFailedIsRepeated() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(30));

        answer.setEndReason(AppConversationEndReason.PERSON);

        stubJob(Job.Status.STARTED);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatJobStopper).stop(JOB_ID);
    }

    @Test
    void testAnswerThatWaitsForAPersonIsNotStopped() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(601));
        Job job = stubJob(Job.Status.WAITING);

        when(appChatPauseHandler.handleWaitOfAnswer(answer, job)).thenReturn(true);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appConversationService, never()).updateEndReason(anyLong(), any());
        verifyNoInteractions(appChatJobStopper);
    }

    @Test
    void testTimeLimitStartsAgainAfterAWait() {
        AppConversationMessage answer = stubAnswer(JOB_ID, Duration.ofSeconds(5000));

        answer.setLastWaitedDate(NOW.minusSeconds(599));

        stubJob(Job.Status.STARTED);

        appChatAnswerSweepJob.sweepAnswers();

        verifyNoInteractions(appChatJobStopper);

        answer.setLastWaitedDate(NOW.minusSeconds(601));

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatJobStopper).stop(JOB_ID);
    }

    @ParameterizedTest
    @CsvSource({
        "0, 0", "1, 1"
    })
    void testOldRequestOfAnAnswerThatWorksIsClosed(int closedRequestCount, int shownCount) {
        stubAnswer(JOB_ID, Duration.ofSeconds(30));
        stubJob(Job.Status.STARTED);

        when(appConversationRequestService.closeOpenRequests(ANSWER_ID, NOW)).thenReturn(closedRequestCount);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerRegistry, times(shownCount)).showRequests(ANSWER_ID);
    }

    @Test
    void testOwnerlessConversationIsRemovedAfterItsAnswerStopped() {
        AppConversationMessage answer = newAnswer(ANSWER_ID, JOB_ID, Duration.ofSeconds(5));
        AppConversation appConversation = new AppConversation();

        appConversation.setId(61L);
        appConversation.setRunningMessageId(ANSWER_ID);

        when(appConversationService.fetchAnswer(ANSWER_ID)).thenReturn(Optional.of(answer));
        when(appConversationService.getOwnerlessConversations(100)).thenReturn(List.of(appConversation));

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatJobStopper).stop(JOB_ID);
        verifyNoInteractions(appConversationRemover);

        appConversation.setRunningMessageId(null);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appConversationRemover).remove(appConversation);
    }

    @Test
    void testOneBrokenRowDoesNotStopTheSweep() {
        AppConversationMessage brokenAnswer = newAnswer(70L, 6L, Duration.ofSeconds(30));
        AppConversationMessage answer = newAnswer(ANSWER_ID, JOB_ID, Duration.ofSeconds(30));
        AppConversation brokenConversation = new AppConversation();
        AppConversation appConversation = new AppConversation();

        appConversation.setId(61L);

        when(appConversationService.getRunningAnswers()).thenReturn(List.of(brokenAnswer, answer));
        when(jobService.fetchJob(6L)).thenThrow(new IllegalStateException("broken"));
        when(appConversationService.getOwnerlessConversations(100)).thenReturn(
            List.of(brokenConversation, appConversation));
        doThrow(new IllegalStateException("broken")).when(appConversationRemover)
            .remove(brokenConversation);

        Job job = stubJob(Job.Status.COMPLETED);

        appChatAnswerSweepJob.sweepAnswers();

        verify(appChatAnswerFinisher).finish(answer, job);
        verify(appConversationRemover).remove(appConversation);
    }

    @Test
    void testEveryTenantIsSwept() {
        TenantService tenantService = mock(TenantService.class);
        List<String> sweptTenantIds = new ArrayList<>();

        when(tenantServiceObjectProvider.getIfAvailable()).thenReturn(tenantService);
        when(tenantService.getTenantIds()).thenReturn(List.of("tenant1", "tenant2"));
        when(appConversationService.getRunningAnswers()).thenAnswer(invocation -> {
            String tenantId = TenantContext.getCurrentTenantId();

            sweptTenantIds.add(tenantId);

            if ("tenant1".equals(tenantId)) {
                throw new IllegalStateException("schema unavailable");
            }

            return List.of();
        });

        appChatAnswerSweepJob.sweepAnswers();

        assertThat(sweptTenantIds).containsExactly("tenant1", "tenant2");
    }

    @Test
    void testSweepRunsOnOneCoordinatorAtATime() throws NoSuchMethodException {
        Method method = AppChatAnswerSweepJob.class.getMethod("sweepAnswers");

        SchedulerLock schedulerLock = method.getAnnotation(SchedulerLock.class);

        assertThat(schedulerLock.name()).isEqualTo("sweepAppChatAnswers");
        assertThat(AppChatAnswerSweepJob.class).hasAnnotation(ConditionalOnCoordinator.class);
    }

    private static AppConversationMessage newAnswer(long id, @Nullable Long jobId, Duration age) {
        AppConversationMessage answer = new AppConversationMessage();

        answer.setId(id);
        answer.setJobId(jobId);
        answer.setState(AppConversationMessageState.RUNNING);

        ReflectionTestUtils.setField(answer, "createdDate", NOW.minus(age));

        return answer;
    }

    private AppConversationMessage stubAnswer(@Nullable Long jobId, Duration age) {
        AppConversationMessage answer = newAnswer(ANSWER_ID, jobId, age);

        when(appConversationService.getRunningAnswers()).thenReturn(List.of(answer));

        return answer;
    }

    private Job stubJob(Job.Status status) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        return job;
    }
}
