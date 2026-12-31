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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppConversationRequestState;
import com.bytechef.ee.automation.app.service.AppConversationRequestService;
import com.bytechef.ee.automation.app.service.AppConversationService;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppChatAnswerFinisherTest {

    private static final long ANSWER_ID = 71L;
    private static final long JOB_ID = 7L;

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");
    private static final String REPLY = "The sum is 42.";

    private static final long CONVERSATION_ID = 40L;

    private final AppConversationMessage answer = new AppConversationMessage();
    private final AppChatAnswerRegistry appChatAnswerRegistry = mock(AppChatAnswerRegistry.class);
    private final AppChatFileStore appChatFileStore = mock(AppChatFileStore.class);
    private final AppConversationRequestService appConversationRequestService =
        mock(AppConversationRequestService.class);
    private final AppConversationService appConversationService = mock(AppConversationService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskFileStorage taskFileStorage = mock(TaskFileStorage.class);

    private final ApplicationProperties applicationProperties = new ApplicationProperties();

    private AppChatAnswerFinisher appChatAnswerFinisher;
    private ApplicationProperties.App.Chat chat;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.App app = applicationProperties.getApp();

        chat = app.getChat();

        chat.setMaxAnswerLength(20);

        appChatAnswerFinisher = new AppChatAnswerFinisher(
            appChatAnswerRegistry, appChatFileStore, appConversationRequestService, appConversationService,
            applicationProperties, taskExecutionService, taskFileStorage);

        answer.setId(ANSWER_ID);
        answer.setConversationId(CONVERSATION_ID);
        answer.setText("written so far");
    }

    @ParameterizedTest
    @CsvSource({
        "FAILED, FAILED, ", "STOPPED, STOPPED, PERSON", "CANCELLED, STOPPED, PERSON",
        "PAYMENT_REQUIRED, FAILED, PAYMENT_REQUIRED"
    })
    void testEachJobStateGivesItsEnd(
        Job.Status status, AppConversationMessageState state, @Nullable AppConversationEndReason endReason) {

        appChatAnswerFinisher.finish(answer, newJob(status));

        if (endReason == null) {
            verify(appConversationService, never()).updateEndReason(anyLong(), any());
        } else {
            InOrder inOrder = inOrder(appConversationService);

            inOrder.verify(appConversationService)
                .updateEndReason(ANSWER_ID, endReason);
            inOrder.verify(appConversationService)
                .finishAnswer(ANSWER_ID, state);
        }

        InOrder endOrder = inOrder(appConversationService, appChatFileStore);

        endOrder.verify(appConversationService)
            .finishAnswer(ANSWER_ID, state);
        endOrder.verify(appChatFileStore)
            .deleteRunFiles(CONVERSATION_ID, ANSWER_ID);
        verifyNoInteractions(taskFileStorage);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
        "One. Two.|5|Two.|One. Two.", "'One. '|5|Two.|One. Two.", "One. Tw|5|Two.|One. Two.",
        "One. Two.|5|One. Two.|One. Two.", "One. Two.|null|Three.|Three."
    })
    void testTextBeforeAPauseStays(String liveText, @Nullable Integer pausedTextLength, String reply, String text) {
        answer.setPausedTextLength(pausedTextLength);

        when(appConversationService.fetchAnswer(ANSWER_ID)).thenReturn(Optional.of(answer));
        when(appChatAnswerRegistry.fetchText(ANSWER_ID)).thenReturn(Optional.of(liveText));

        stubOutput(Map.of("message", reply));

        appChatAnswerFinisher.finish(answer, newJob(Job.Status.COMPLETED));

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.COMPLETED, text);
    }

    @Test
    void testExpiredRequestStopsTheAnswerWithItsReason() {
        Job job = newJob(Job.Status.FAILED);

        job.setMetadata(
            Map.of(
                MetadataConstants.EXPIRED_JOB_RESUME_ID, "resume-1", MetadataConstants.JOB_RESUME_ID, "resume-1"));

        appChatAnswerFinisher.finish(answer, job);

        verify(appConversationService).updateEndReason(ANSWER_ID, AppConversationEndReason.EXPIRED);
        verify(appConversationRequestService).closeOpenRequests(ANSWER_ID, AppConversationRequestState.EXPIRED);
        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.STOPPED);
    }

    @Test
    void testOpenRequestIsClosedWithTheAnswer() {
        appChatAnswerFinisher.finish(answer, newJob(Job.Status.STOPPED));

        verify(appConversationRequestService).closeOpenRequests(ANSWER_ID, AppConversationRequestState.CLOSED);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED", "STARTED", "WAITING"
    })
    void testOpenJobEndsNothing(Job.Status status) {
        appChatAnswerFinisher.finish(answer, newJob(status));

        verifyNoInteractions(appChatFileStore, appConversationService);
    }

    @ParameterizedTest
    @MethodSource("replies")
    void testReplyShapes(@Nullable Object message, String expectedText) {
        Map<String, Object> output = new HashMap<>();

        output.put("attachments", List.of());
        output.put("message", message);

        stubOutput(output);

        appChatAnswerFinisher.finish(answer, newJob(Job.Status.COMPLETED));

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.COMPLETED, expectedText);
        verify(appConversationService, never()).updateEndReason(anyLong(), any());
    }

    static Stream<Arguments> replies() {
        return Stream.of(
            Arguments.of("Hello", "Hello"), Arguments.of("", ""), Arguments.of(null, ""),
            Arguments.of(Map.of("guardrail", Map.of("action", "masked"), "response", "Hidden"), "Hidden"),
            Arguments.of(Map.of("total", 42), "{\"total\":42}"), Arguments.of(List.of(1, 2), "[1,2]"),
            Arguments.of(Map.of("response", "kept"), "{\"response\":\"kept\"}"),
            Arguments.of("/file-entries/abc/content", "[file]"));
    }

    @Test
    void testCompletedJobWithoutAReplyFails() {
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.empty());

        appChatAnswerFinisher.finish(answer, newJob(Job.Status.COMPLETED));

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, -5
    })
    void testLimitBelowOneKeepsOneCharacter(int maxAnswerLength) {
        chat.setMaxAnswerLength(maxAnswerLength);

        stubOutput(Map.of("message", "Hello"));

        appChatAnswerFinisher.finish(answer, newJob(Job.Status.COMPLETED));

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.COMPLETED, "H");
    }

    @Test
    void testLongAnswerIsCutBetweenCharacters() {
        stubOutput(Map.of("message", "a".repeat(19) + "\uD83D\uDE00b"));

        appChatAnswerFinisher.finish(answer, newJob(Job.Status.COMPLETED));

        InOrder inOrder = inOrder(appConversationService);

        inOrder.verify(appConversationService)
            .updateEndReason(ANSWER_ID, AppConversationEndReason.TOO_LONG);
        inOrder.verify(appConversationService)
            .finishAnswer(ANSWER_ID, AppConversationMessageState.COMPLETED, "a".repeat(19));
    }

    @Test
    void testRawErrorIsNotStored() {
        Job job = newJob(Job.Status.FAILED);

        job.setError(new ExecutionError("password=1234", List.of()));

        appChatAnswerFinisher.finish(answer, job);

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED);
    }

    @Test
    void testAnswerWithoutAJob() {
        appChatAnswerFinisher.finishWithoutJob(answer);

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.FAILED);

        answer.setEndReason(AppConversationEndReason.PERSON);

        appChatAnswerFinisher.finishWithoutJob(answer);

        verify(appConversationService).finishAnswer(ANSWER_ID, AppConversationMessageState.STOPPED);
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "FAILED", "STOPPED", "CANCELLED", "PAYMENT_REQUIRED"
    })
    void testEndKeepsTextThatWasStoredAfterTheAnswerWasRead(Job.Status status) {
        AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);

        AppConversationMessage readAnswer = appChatAnswerTable.read();

        appChatAnswerTable.updateText("Let me", NOW);

        newFinisher(newRegistry(appChatAnswerTable), appChatAnswerTable).finish(readAnswer, newJob(status));

        AppConversationMessage endedAnswer = appChatAnswerTable.read();

        assertThat(endedAnswer.getText()).isEqualTo("Let me");
        assertThat(endedAnswer.getState()).isIn(
            AppConversationMessageState.FAILED, AppConversationMessageState.STOPPED);
    }

    @Test
    void testStopStoresTheLiveTextOfThisNode() {
        AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);

        AppChatAnswerRegistry registry = newRegistry(appChatAnswerTable);
        RecordingAppChatListener listener = new RecordingAppChatListener();

        SseStreamBridge sseStreamBridge = registry.open(ANSWER_ID);

        registry.listen(appChatAnswerTable.read(), 5L, listener);

        sseStreamBridge.onEvent("Let me h");

        newFinisher(registry, appChatAnswerTable).finish(appChatAnswerTable.read(), newJob(Job.Status.STOPPED));

        assertThat(appChatAnswerTable.read()
            .getText()).isEqualTo("Let me h");
        assertThat(listener.getEvents()).last()
            .isEqualTo("end STOPPED Let me h");
    }

    @Test
    void testCompletedAnswerKeepsTheLiveTextBeforeATool() {
        AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);

        chat.setMaxAnswerLength(200);

        AppChatAnswerRegistry registry = newRegistry(appChatAnswerTable);

        SseStreamBridge sseStreamBridge = registry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Let me add. ");
        sseStreamBridge.onEvent(REPLY);

        stubOutput(Map.of("message", REPLY));

        newFinisher(registry, appChatAnswerTable).finish(appChatAnswerTable.read(), newJob(Job.Status.COMPLETED));

        assertThat(appChatAnswerTable.read()
            .getText()).isEqualTo("Let me add. " + REPLY);
        assertThat(registry.fetchText(ANSWER_ID)).isEmpty();
    }

    @Test
    void testEndOnAnotherNodeKeepsTheTextBeforeATool() {
        AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);

        chat.setMaxAnswerLength(200);

        AppChatAnswerRegistry holdingRegistry = newRegistry(appChatAnswerTable);

        SseStreamBridge sseStreamBridge = holdingRegistry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Let me");

        holdingRegistry.saveTexts();

        sseStreamBridge.onEvent(" add. ");
        sseStreamBridge.onEvent(REPLY);

        AppChatAnswerRegistry endingRegistry = newRegistry(appChatAnswerTable);
        AppConversationMessage readAnswer = appChatAnswerTable.read();

        assertThat(readAnswer.getText()).isEqualTo("Let me");
        assertThat(endingRegistry.isTextPending(readAnswer)).isTrue();

        sseStreamBridge.onComplete();

        stubOutput(Map.of("message", REPLY));

        newFinisher(endingRegistry, appChatAnswerTable).finish(readAnswer, newJob(Job.Status.COMPLETED));

        assertThat(appChatAnswerTable.read()
            .getText()).isEqualTo("Let me add. " + REPLY);
    }

    @Test
    void testAddressInTheReplyMatchesTheLiveText() {
        AppChatAnswerTable appChatAnswerTable = new AppChatAnswerTable(NOW);

        chat.setMaxAnswerLength(200);

        AppChatAnswerRegistry registry = newRegistry(appChatAnswerTable);

        SseStreamBridge sseStreamBridge = registry.open(ANSWER_ID);

        sseStreamBridge.onEvent("Let me look. See https://bc.example/file-entries/abc/content");
        sseStreamBridge.onComplete();

        stubOutput(Map.of("message", "See https://bc.example/file-entries/abc/content"));

        newFinisher(registry, appChatAnswerTable).finish(appChatAnswerTable.read(), newJob(Job.Status.COMPLETED));

        assertThat(appChatAnswerTable.read()
            .getText()).isEqualTo("Let me look. See [file]");
    }

    private AppChatAnswerFinisher newFinisher(AppChatAnswerRegistry registry, AppChatAnswerTable appChatAnswerTable) {
        return new AppChatAnswerFinisher(
            registry, appChatFileStore, appConversationRequestService, appChatAnswerTable.getAppConversationService(),
            applicationProperties, taskExecutionService, taskFileStorage);
    }

    private AppChatAnswerRegistry newRegistry(AppChatAnswerTable appChatAnswerTable) {
        chat.setAnswerTimeLimit(Duration.ofMinutes(10));
        chat.setMaxOpenStreams(5);

        return new AppChatAnswerRegistry(
            Runnable::run, mock(AppChatJobStopper.class), new AppConversationMessageReader(
                mock(AppConversationRequestService.class), applicationProperties, mock(ApprovalTokens.class),
                mock(JobService.class)),
            appChatAnswerTable.getAppConversationService(),
            applicationProperties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Job newJob(Job.Status status) {
        Job job = new Job(JOB_ID);

        job.setStatus(status);

        assertThat(job.getStatus()).isEqualTo(status);

        return job;
    }

    private void stubOutput(Object output) {
        FileEntry fileEntry = mock(FileEntry.class);
        TaskExecution taskExecution = mock(TaskExecution.class);

        when(taskExecution.getMetadata()).thenAnswer(
            invocation -> Map.of(MetadataConstants.CALLABLE_RESPONSE, true));
        when(taskExecution.getOutput()).thenReturn(fileEntry);
        when(taskExecutionService.fetchLastJobTaskExecution(JOB_ID)).thenReturn(Optional.of(taskExecution));
        when(taskFileStorage.readTaskExecutionOutput(fileEntry)).thenAnswer(invocation -> Map.of("output", output));
    }
}
