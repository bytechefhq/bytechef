/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import static com.bytechef.ee.automation.app.chat.AppChatAnswerTable.ANSWER_ID;
import static com.bytechef.ee.automation.app.chat.AppChatAnswerTable.JOB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import com.bytechef.ee.automation.app.domain.AppConversationRequestContent;
import com.bytechef.ee.automation.app.domain.AppConversationRequestDecider;
import com.bytechef.ee.automation.app.domain.AppConversationRequestKind;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppChatAnswerRegistryTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");
    private static final long USER_ID = 5L;

    private final AppChatJobStopper appChatJobStopper = mock(AppChatJobStopper.class);
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);
    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final Clock clock = mock(Clock.class);
    private final RecordingAppChatListener listener = new RecordingAppChatListener();
    private final Deque<Runnable> tasks = new ArrayDeque<>();

    private AppChatAnswerRegistry appChatAnswerRegistry;
    private ApplicationProperties.App.Chat chat;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.App app = applicationProperties.getApp();

        chat = app.getChat();

        chat.setAnswerTimeLimit(Duration.ofMinutes(10));
        chat.setMaxAnswerLength(200);
        chat.setMaxOpenStreams(5);
        chat.setSaveInterval(Duration.ofSeconds(2));

        when(clock.instant()).thenReturn(NOW);

        appChatAnswerRegistry = newRegistry();
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testTextIsNotStoredForEveryPiece() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        for (int count = 0; count < 100; count++) {
            sseStreamBridge.onEvent("a");
        }

        runTasks();

        assertThat(appChatAnswerTable.getSavedTexts()).isEmpty();

        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).containsExactly("a".repeat(100));

        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).hasSize(1);
    }

    @Test
    void testUnchangedAnswerGetsAHeartbeat() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");

        tick(appChatAnswerRegistry);

        passSeconds(14);
        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).hasSize(1);

        passSeconds(15);
        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).hasSize(2);
        assertThat(appChatAnswerTable.read()
            .getHeartbeatDate()).isEqualTo(NOW.plusSeconds(15));
    }

    @Test
    void testOnlyOneSaverRunsAtATime() {
        appChatAnswerRegistry.open(ANSWER_ID);

        appChatAnswerRegistry.saveTexts();
        appChatAnswerRegistry.saveTexts();

        assertThat(tasks).hasSize(1);

        runTasks();

        appChatAnswerRegistry.saveTexts();

        assertThat(tasks).hasSize(1);
    }

    @Test
    void testNothingRunsWithoutAnswers() {
        appChatAnswerRegistry.saveTexts();

        assertThat(tasks).isEmpty();
    }

    @Test
    void testFailedSaveIsRepeated() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");

        doAnswer(invocation -> {
            throw new IllegalStateException("no database");
        }).doAnswer(invocation -> appChatAnswerTable.updateText(invocation.getArgument(1), invocation.getArgument(2)))
            .when(appChatAnswerTable.getAppConversationService())
            .updateText(anyLong(), anyString(), any());

        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).isEmpty();

        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).containsExactly("Hello");
    }

    @Test
    void testSaveRunsInTheTenantOfTheAnswer() {
        TenantContext.setCurrentTenantId("000001");

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        TenantContext.resetCurrentTenantId();

        sseStreamBridge.onEvent("Hello");

        tick(appChatAnswerRegistry);

        sseStreamBridge.onComplete();

        runTasks();

        assertThat(appChatAnswerTable.getTenantIds()).containsExactly("000001", "000001");
        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testListenerInTheMiddleGetsSnapshotThenOffsets() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");

        listen(appChatAnswerRegistry, listener);
        runTasks();

        sseStreamBridge.onEvent(" world");
        runTasks();

        sseStreamBridge.onEvent(".");
        runTasks();

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING Hello", "text 5  world", "text 11 .");
    }

    @Test
    void testManySmallEventsAreSentTogether() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);
        runTasks();

        for (int count = 0; count < 50; count++) {
            sseStreamBridge.onEvent("a");
        }

        assertThat(tasks).hasSize(1);

        runTasks();

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING ", "text 0 " + "a".repeat(50));
    }

    @Test
    void testBlockedListenerDoesNotDelayTheBridge() throws InterruptedException {
        CountDownLatch blockedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        try (ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor()) {
            AppChatAnswerRegistry threadedRegistry = new AppChatAnswerRegistry(
                executorService, appChatJobStopper, newMessageReader(), appChatAnswerTable.getAppConversationService(),
                applicationProperties, clock);

            SseStreamBridge sseStreamBridge = threadedRegistry.open(ANSWER_ID);

            AppChatListener blockedListener = mock(AppChatListener.class);

            doAnswer(invocation -> {
                blockedLatch.countDown();

                releaseLatch.await();

                return null;
            }).when(blockedListener)
                .onSnapshot(any());

            threadedRegistry.listen(appChatAnswerTable.read(), USER_ID, blockedListener);

            blockedLatch.await();

            threadedRegistry.listen(appChatAnswerTable.read(), USER_ID, listener);

            for (int count = 0; count < 100; count++) {
                sseStreamBridge.onEvent("a");
            }

            await().until(() -> String.join("", listener.getEvents())
                .chars()
                .filter(character -> character == 'a')
                .count() >= 100);

            assertThat(threadedRegistry.fetchText(ANSWER_ID)).contains("a".repeat(100));
            verify(blockedListener, never()).onText(
                anyInt(), anyString());

            releaseLatch.countDown();
        } finally {
            releaseLatch.countDown();
        }
    }

    @Test
    void testBrokenListenerIsRemoved() {
        chat.setMaxOpenStreams(1);

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        AppChatListener brokenListener = mock(AppChatListener.class);

        doAnswer(invocation -> {
            throw new IllegalStateException("gone");
        }).when(brokenListener)
            .onSnapshot(any());

        listen(appChatAnswerRegistry, brokenListener);
        runTasks();

        sseStreamBridge.onEvent("Hello");

        assertThat(tasks).isEmpty();

        listen(appChatAnswerRegistry, listener);
        runTasks();

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING Hello");
    }

    @Test
    void testTooManyStreamsOfAPersonAreRefused() {
        chat.setMaxOpenStreams(2);

        appChatAnswerRegistry.open(ANSWER_ID);

        Runnable close = listen(appChatAnswerRegistry, listener);

        listen(appChatAnswerRegistry, new RecordingAppChatListener());

        assertThatThrownBy(() -> listen(appChatAnswerRegistry, new RecordingAppChatListener())).isInstanceOf(
            AppCallLimitExceededException.class);

        appChatAnswerRegistry.listen(appChatAnswerTable.read(), USER_ID + 1, new RecordingAppChatListener());

        close.run();
        close.run();

        listen(appChatAnswerRegistry, new RecordingAppChatListener());

        assertThatThrownBy(() -> listen(appChatAnswerRegistry, new RecordingAppChatListener())).isInstanceOf(
            AppCallLimitExceededException.class);
    }

    @Test
    void testClosedListenerGetsNothingMore() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        Runnable close = listen(appChatAnswerRegistry, listener);

        runTasks();

        close.run();

        sseStreamBridge.onEvent("Hello");

        assertThat(tasks).isEmpty();
        assertThat(listener.getEvents()).hasSize(1);
    }

    @Test
    void testWorkingComesEveryFifteenSecondsAlsoWhileTextArrives() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);
        runTasks();

        for (int seconds = 5; seconds <= 30; seconds += 5) {
            passSeconds(seconds);

            sseStreamBridge.onEvent("a");

            tick(appChatAnswerRegistry);
        }

        assertThat(listener.getEvents()).filteredOn("working"::equals)
            .hasSize(2);
    }

    @Test
    void testEndComesFromTheTableAndNotFromTheBridge() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("Hello");
        sseStreamBridge.onComplete();
        sseStreamBridge.onComplete();

        runTasks();
        tick(appChatAnswerRegistry);

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING Hello");

        appChatAnswerTable.finish(AppConversationMessageState.COMPLETED, "Hello world");

        appChatAnswerRegistry.end(ANSWER_ID);
        runTasks();

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING Hello", "end COMPLETED Hello world");
        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testEndWrittenByAnotherNodeIsFoundAtTheNextRead() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("Hello");
        sseStreamBridge.onComplete();
        runTasks();

        appChatAnswerTable.finish(AppConversationMessageState.FAILED, "Hello");

        tick(appChatAnswerRegistry);

        assertThat(listener.getEvents()).last()
            .isEqualTo("end FAILED Hello");
        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testEndWithoutAWordOfTheBridgeIsFoundWithTheHeartbeat() {
        appChatAnswerRegistry.open(ANSWER_ID);

        appChatAnswerTable.finish(AppConversationMessageState.STOPPED, "");

        passSeconds(15);
        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testLateTextOfAnEndedAnswerIsIgnored() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        appChatAnswerTable.finish(AppConversationMessageState.STOPPED, "Hello");
        appChatAnswerRegistry.end(ANSWER_ID);

        sseStreamBridge.onEvent(" late");
        sseStreamBridge.onSuspend();

        runTasks();

        assertThat(appChatAnswerTable.read()
            .getText()).isEqualTo("Hello");
        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testAnswerOfAnotherNodeIsReadFromTheTable() {
        AppChatAnswerRegistry otherRegistry = newRegistry();

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");
        tick(appChatAnswerRegistry);

        listen(otherRegistry, listener);
        runTasks();

        sseStreamBridge.onEvent(" world");
        tick(appChatAnswerRegistry);
        tick(otherRegistry);

        appChatAnswerTable.finish(AppConversationMessageState.COMPLETED, "Hello world.");
        tick(otherRegistry);

        assertThat(listener.getEvents()).containsExactly(
            "snapshot RUNNING Hello", "text 5  world", "end COMPLETED Hello world.");
        assertThat(otherRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testReaderOfAnotherNodeEndsWithItsLastListener() {
        AppChatAnswerRegistry otherRegistry = newRegistry();

        Runnable close = listen(otherRegistry, listener);

        runTasks();
        close.run();
        tick(otherRegistry);

        otherRegistry.saveTexts();

        assertThat(tasks).isEmpty();
    }

    @Test
    void testReaderWritesNothing() {
        AppChatAnswerRegistry otherRegistry = newRegistry();

        listen(otherRegistry, listener);

        passSeconds(16);
        tick(otherRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).isEmpty();
        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING ", "working");
    }

    @Test
    void testDeletedAnswerClosesTheStream() {
        listen(appChatAnswerRegistry, listener);

        appChatAnswerTable.delete();

        tick(appChatAnswerRegistry);

        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING ", "close");
    }

    @Test
    void testEndedAnswerIsOneSnapshot() {
        appChatAnswerTable.finish(AppConversationMessageState.COMPLETED, "Hello");

        Runnable close = listen(appChatAnswerRegistry, listener);

        close.run();

        assertThat(listener.getEvents()).containsExactly("snapshot COMPLETED Hello", "close");
        assertThat(tasks).isEmpty();
    }

    @Test
    void testListenerBeforeTheBridgeGetsItsText() {
        listen(appChatAnswerRegistry, listener);

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");
        runTasks();

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).contains("Hello");
        assertThat(listener.getEvents()).containsExactly("snapshot RUNNING Hello");
    }

    @Test
    void testAnswerWithoutAnEndIsForgotten() {
        appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        passSeconds(900);
        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isPresent();

        passSeconds(901);
        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
        assertThat(listener.getEvents()).last()
            .isEqualTo("close");
    }

    @Test
    void testStopStoresTheTextAndClosesTheStreams() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("Hello");
        runTasks();

        appChatAnswerRegistry.stop();
        runTasks();

        assertThat(appChatAnswerTable.getSavedTexts()).containsExactly("Hello");
        assertThat(listener.getEvents()).last()
            .isEqualTo("close");
    }

    @Test
    void testTextIsPendingUntilTheBridgeEnds() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        AppConversationMessage answer = appChatAnswerTable.read();

        CompletableFuture<Void> textStored = appChatAnswerRegistry.whenTextIsStored(answer);

        assertThat(appChatAnswerRegistry.isTextPending(answer)).isTrue();
        assertThat(textStored).isNotDone();

        sseStreamBridge.onEvent("Hello");
        sseStreamBridge.onComplete();
        runTasks();

        assertThat(appChatAnswerRegistry.isTextPending(answer)).isFalse();
        assertThat(textStored).isDone();
        assertThat(appChatAnswerTable.getSavedTexts()).containsExactly("Hello");
    }

    @Test
    void testTextOfAnotherNodeIsPendingWhileItsHeartbeatIsFresh() {
        appChatAnswerTable.updateText("Hello", NOW);

        passSeconds(59);

        assertThat(appChatAnswerRegistry.isTextPending(appChatAnswerTable.read())).isTrue();

        passSeconds(60);

        assertThat(appChatAnswerRegistry.isTextPending(appChatAnswerTable.read())).isFalse();
        assertThat(appChatAnswerRegistry.whenTextIsStored(appChatAnswerTable.read())).isDone();
    }

    @Test
    void testWaitForAnotherNodeIsShort() {
        chat.setSaveInterval(Duration.ofMillis(5));

        CompletableFuture<Void> textStored = appChatAnswerRegistry.whenTextIsStored(appChatAnswerTable.read());

        await().until(textStored::isDone);
    }

    @Test
    void testPausedTextIsStoredAndTheStreamStaysOpen() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("May I?");
        sseStreamBridge.onSuspend();

        runTasks();

        AppConversationService appConversationService = appChatAnswerTable.getAppConversationService();

        verify(appConversationService).updatePausedText(eq(ANSWER_ID), startsWith("May I?"), any());
        assertThat(listener.getEvents()).noneMatch(event -> event.startsWith("end") || event.equals("close"));
    }

    @Test
    void testPausedTextIsStoredAgainAfterAFailure() {
        AppConversationService appConversationService = appChatAnswerTable.getAppConversationService();

        doAnswer(invocation -> {
            throw new IllegalStateException("no database");
        }).doAnswer(invocation -> appChatAnswerTable.updateText(invocation.getArgument(1), invocation.getArgument(2)))
            .when(appConversationService)
            .updatePausedText(anyLong(), anyString(), any());

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("May I?");
        sseStreamBridge.onSuspend();

        runTasks();

        assertThat(appChatAnswerTable.getSavedTexts()).isEmpty();

        tick(appChatAnswerRegistry);

        assertThat(appChatAnswerTable.getSavedTexts()).hasSize(1);
        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testStoredRequestIsShownToAListener() {
        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("May I?");
        sseStreamBridge.onSuspend();

        runTasks();

        when(appConversationRequestService.getRequests(any())).thenReturn(List.of(newRequest()));

        int eventCount = listener.getEvents()
            .size();

        appChatAnswerRegistry.showRequests(ANSWER_ID);

        runTasks();

        assertThat(listener.getEvents()).hasSize(eventCount + 1)
            .last()
            .asString()
            .startsWith("snapshot RUNNING");
    }

    @Test
    void testStoredRequestIsShownWhileTheAnswerIsHeld() {
        appChatAnswerRegistry.open(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);
        runTasks();

        when(appConversationRequestService.getRequests(any())).thenReturn(List.of(newRequest()));

        int eventCount = listener.getEvents()
            .size();

        appChatAnswerRegistry.showRequests(ANSWER_ID);

        runTasks();

        assertThat(listener.getEvents()).hasSize(eventCount + 1)
            .last()
            .asString()
            .startsWith("snapshot RUNNING");
    }

    @Test
    void testResumedAnswerGoesOnAfterThePause() {
        appChatAnswerTable.updateText("May I?\n\n", NOW);

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.resume(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);

        sseStreamBridge.onEvent("Done.");

        runTasks();

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).contains("May I?\n\nDone.");
        assertThat(String.join("", listener.getEvents())).contains("Done.");
    }

    @Test
    void testAnswerThatWasLetGoIsReadFromTheTable() {
        appChatAnswerRegistry.resume(ANSWER_ID);

        listen(appChatAnswerRegistry, listener);
        runTasks();

        appChatAnswerRegistry.letGo(ANSWER_ID);

        runTasks();

        appChatAnswerTable.updateText("Written by another server", NOW);

        passSeconds(3);
        tick(appChatAnswerRegistry);

        assertThat(listener.getEvents()).anyMatch(event -> event.contains("Written by another server"));
        assertThat(listener.getEvents()).doesNotContain("close");
    }

    @Test
    void testTooLongAnswerIsStopped() {
        chat.setMaxAnswerLength(5);

        SseStreamBridge sseStreamBridge = appChatAnswerRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Hello");
        runTasks();

        verify(appChatJobStopper, never()).stop(anyLong());

        sseStreamBridge.onEvent(" world");
        sseStreamBridge.onEvent(" again");
        runTasks();

        verify(appChatJobStopper).stop(JOB_ID);

        assertThat(appChatAnswerRegistry.fetchText(ANSWER_ID)).contains("Hello");
        assertThat(appChatAnswerTable.read()
            .getEndReason()).isEqualTo(AppConversationEndReason.TOO_LONG);
    }

    private Runnable listen(AppChatAnswerRegistry registry, AppChatListener appChatListener) {
        return registry.listen(appChatAnswerTable.read(), USER_ID, appChatListener);
    }

    private AppChatAnswerRegistry newRegistry() {
        return new AppChatAnswerRegistry(
            tasks::add, appChatJobStopper, newMessageReader(), appChatAnswerTable.getAppConversationService(),
            applicationProperties, clock);
    }

    private AppConversationMessageReader newMessageReader() {
        return new AppConversationMessageReader(
            appConversationRequestService, applicationProperties, mock(ApprovalTokens.class), mock(JobService.class));
    }

    private static AppConversationRequest newRequest() {
        AppConversationRequest appConversationRequest = new AppConversationRequest(
            ANSWER_ID, AppConversationRequestKind.APPROVAL, AppConversationRequestDecider.PERSON,
            new AppConversationRequestContent("Send it?", null, false, List.of(), null), "f1", null);

        ReflectionTestUtils.setField(appConversationRequest, "id", 81L);

        return appConversationRequest;
    }

    private void passSeconds(long seconds) {
        when(clock.instant()).thenReturn(NOW.plusSeconds(seconds));
    }

    private void runTasks() {
        while (!tasks.isEmpty()) {
            Runnable task = tasks.poll();

            task.run();
        }
    }

    private void tick(AppChatAnswerRegistry registry) {
        registry.saveTexts();

        runTasks();
    }
}
