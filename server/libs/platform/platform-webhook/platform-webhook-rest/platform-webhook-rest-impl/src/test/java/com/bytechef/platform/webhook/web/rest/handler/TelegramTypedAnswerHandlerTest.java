/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class TelegramTypedAnswerHandlerTest {

    private static final String BOT_TOKEN = "123:ABC";
    private static final String GROUP_ID = "-1001234567890";
    private static final String MORE_THAN_ONE_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String OTHER_BOT_TOKEN = "456:DEF";
    private static final String QUEUED_TEXT = "Another step of this run is waiting first. Please answer again later.";
    private static final Responder RESPONDER = Responder.telegram("7", "@ann", Set.of(10L));
    private static final String SECRET = TelegramRequestVerifier.getTriggerSecretToken(BOT_TOKEN);

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final InMemoryOpenQuestionService openQuestionService = spy(new InMemoryOpenQuestionService());

    private MockRestServiceServer mockRestServiceServer;
    private RestClient restClient;
    private TelegramTypedAnswerHandler telegramTypedAnswerHandler;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();
        restClient = restClientBuilder.build();
        telegramTypedAnswerHandler = createHandler(Duration.ZERO);

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, BOT_TOKEN)));
        when(connectionService.fetchConnection(11)).thenReturn(Optional.of(connection(11, OTHER_BOT_TOKEN)));
    }

    @ParameterizedTest
    @MethodSource("otherPayloads")
    void testAnotherPayloadPassesOnWithoutALookup(String rawBody) {
        openQuestionService.add(question(1, 42));

        assertThat(telegramTypedAnswerHandler.handle(rawBody, SECRET)).isEqualTo(Result.PASSED_ON);

        verify(openQuestionService, never()).getConversationOpenQuestions(any(), any());
        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    @Test
    void testAPrivateMessageIsTheAnswer() {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 42);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        mockRestServiceServer.verify();

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);
    }

    @Test
    void testACommandInsideTheTextIsTheAnswer() {
        assertAnswers(
            changed("entities", List.of(Map.of("type", "bot_command", "offset", 5, "length", 5))));
    }

    @Test
    void testATextThatStartsWithALinkIsTheAnswer() {
        assertAnswers(changed("entities", List.of(Map.of("type", "url", "offset", 0, "length", 4))));
    }

    @Test
    void testAPrivateReplyToAMessageOfAPersonIsTheAnswer() {
        assertAnswers(changed("reply_to_message", repliedMessage(40, false)));
    }

    @Test
    void testAPrivateReplyToAnotherMessageOfTheBotPassesOn() {
        openQuestionService.add(question(1, 42));

        assertThat(handle(changed("reply_to_message", repliedMessage(40, true)))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyToAQuestionAnsweredWithAButtonDoesNotAnswerAnotherOne() {
        OpenQuestion answeredOpenQuestion = question(2, 41);

        ReflectionTestUtils.setField(answeredOpenQuestion, "closed", true);

        openQuestionService.add(question(1, 42));
        openQuestionService.add(answeredOpenQuestion);

        assertThat(handle(changed("reply_to_message", repliedMessage(41, true)))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testATextThatStartsWithASlashIsTheAnswer() {
        Map<String, Object> message = changed("text", "/etc/hosts");

        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 42);

        assertThat(handle(message)).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "/etc/hosts", RESPONDER);
    }

    @Test
    void testARepeatOfTheAnswerIsAnsweredWithoutAnotherResume() {
        OpenQuestion openQuestion = question(1, 42);

        ReflectionTestUtils.setField(openQuestion, "answerMessageId", "43");
        ReflectionTestUtils.setField(openQuestion, "closed", true);

        Instant now = Instant.now();

        openQuestion.setExpiresAt(now.minusSeconds(10));

        openQuestionService.add(openQuestion);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        verifyNoInteractions(jobResumeFacade);
    }

    @ParameterizedTest
    @CsvSource({
        "wrong", "''"
    })
    void testAnotherSecretTokenPassesOn(String secretToken) {
        openQuestionService.add(question(1, 42));

        assertThat(telegramTypedAnswerHandler.handle(update(message()), secretToken)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testNoSecretTokenPassesOn() {
        openQuestionService.add(question(1, 42));

        assertThat(telegramTypedAnswerHandler.handle(update(message()), null)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTheWebhookSecretTokenOfTheConnectionPassesOn() {
        Connection connection = connection(10, BOT_TOKEN);

        connection.setParameters(Map.of("botToken", BOT_TOKEN, "webhookSecretToken", "own-secret"));

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection));

        openQuestionService.add(question(1, 42));

        assertThat(telegramTypedAnswerHandler.handle(update(message()), "own-secret")).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAMessageOfAnotherPersonPassesOn() {
        openQuestionService.add(question(1, 42));

        assertThat(handle(changed("from", Map.of("id", 8, "is_bot", false)))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @ParameterizedTest
    @CsvSource({
        "42, 42, PASSED_ON", "41, 42, PASSED_ON", "99, 100, PASSED_ON", "100, 99, ANSWERED"
    })
    void testOnlyAMessageAfterTheQuestionIsTheAnswer(long messageId, long questionMessageId, Result result) {
        openQuestionService.add(question(1, questionMessageId));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", questionMessageId);

        assertThat(handle(changed("message_id", messageId))).isEqualTo(result);

        assertRow(1, result == Result.ANSWERED, result == Result.ANSWERED ? String.valueOf(messageId) : null);
    }

    @Test
    void testAReplyToTheQuestionInAGroupIsTheAnswer() {
        openQuestionService.add(groupQuestion(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, GROUP_ID, 42);

        assertThat(handle(groupReply(42, true))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        mockRestServiceServer.verify();
    }

    @Test
    void testAGroupMessageThatRepliesToNoQuestionPassesOn() {
        openQuestionService.add(groupQuestion(1, 42));

        Map<String, Object> message = groupReply(42, true);

        message.remove("reply_to_message");

        assertThat(handle(message)).isEqualTo(Result.PASSED_ON);
        assertThat(handle(groupReply(40, true))).isEqualTo(Result.PASSED_ON);
        assertThat(handle(groupReply(40, false))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAMessageInAForumTopicThatRepliesOnlyToTheTopicPassesOn() {
        openQuestionService.add(groupQuestion(1, 42));

        Map<String, Object> message = groupReply(3, false);

        message.put("is_topic_message", true);
        message.put("message_thread_id", 3);

        assertThat(handle(message)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyNarrowsTwoQuestionsToOne() {
        openQuestionService.add(question(1, 41));
        openQuestionService.add(question(2, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 41);

        assertThat(handle(changed("reply_to_message", repliedMessage(41, true)))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
        assertRow(2, false, null);

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);
    }

    @Test
    void testAReplyToAnAnsweredQuestionDoesNotAnswerAnotherOne() {
        OpenQuestion answeredOpenQuestion = question(2, 41);

        ReflectionTestUtils.setField(answeredOpenQuestion, "answerMessageId", "40");
        ReflectionTestUtils.setField(answeredOpenQuestion, "closed", true);

        openQuestionService.add(question(1, 42));
        openQuestionService.add(answeredOpenQuestion);

        assertThat(handle(changed("reply_to_message", repliedMessage(41, true)))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTwoQuestionsWithoutAReplyGetANote() {
        openQuestionService.add(question(1, 41));
        openQuestionService.add(question(2, 42));

        expectNote(MORE_THAN_ONE_TEXT);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testAQuestionBehindAnotherStepGetsANoteAndStaysOpen() {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.checkQueued("resume-1")).thenReturn(true);
        expectNote(QUEUED_TEXT);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testTwoBotsInTheSamePrivateChatAnswerOnlyTheirOwnQuestion() {
        OpenQuestion otherOpenQuestion = question(2, 42);

        otherOpenQuestion.setConnectionId(11);

        openQuestionService.add(question(1, 42));
        openQuestionService.add(otherOpenQuestion);

        givenOutcome(JobResumeOutcome.OK);
        expectMark(OTHER_BOT_TOKEN, "7", 42);

        assertThat(
            telegramTypedAnswerHandler.handle(
                update(message()), TelegramRequestVerifier.getTriggerSecretToken(OTHER_BOT_TOKEN)))
                    .isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);
        assertRow(2, true, "43");

        verify(jobResumeFacade).resumeJobWithReply("resume-2", "Graz", Responder.telegram("7", "@ann", Set.of(11L)));

        mockRestServiceServer.verify();
    }

    @Test
    void testAStepThatIsSuspendedWithinTheWaitIsAnsweredInOneCall() {
        telegramTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1, 42));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 42);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        verify(jobResumeFacade, times(3)).resumeJobWithReply(any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "-30, RETRY", "0, RETRY", "50, RETRY", "70, PASSED_ON"
    })
    void testAStepThatStaysUnsuspendedIsResentOnlyWhileTheMessageIsYoung(long age, Result result) {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(sentBefore(age))).isEqualTo(result);

        assertRow(1, false, null);
    }

    @Test
    void testAMessageWaitsForAQuestionThatIsBeingSent() {
        telegramTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(beingSent(question(1, 42)));

        when(openQuestionService.getConversationOpenQuestions("telegram", "7")).thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "42");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 42);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
    }

    @Test
    void testAnOldMessagePassesOnWhileTheQuestionHasNoMessageId() {
        openQuestionService.add(beingSent(question(1, 42)));

        assertThat(handle(sentBefore(70))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testInAGroupOnlyAReplyToABotWaitsForAQuestionThatIsBeingSent() {
        openQuestionService.add(beingSent(groupQuestion(1, 42)));

        assertThat(handle(groupReply(42, true))).isEqualTo(Result.RETRY);
        assertThat(handle(groupReply(42, false))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAFailedResumeOfAYoungMessageKeepsTheClaim() {
        givenFailedResume();

        assertThat(handle(message())).isEqualTo(Result.RETRY);

        assertRow(1, false, "43");
    }

    @Test
    void testAFailedResumeOfAnOldMessageReleasesTheClaimAndEndsTheResending() {
        givenFailedResume();

        assertThat(handle(sentBefore(70))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);
    }

    @Test
    void testAFailedLookupPassesOn(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("password=secret")).when(openQuestionService)
            .getConversationOpenQuestions(any(), any());

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("Could not look up the open questions of a Telegram chat")
            .doesNotContain("password=secret");
    }

    @Test
    void testAConnectionOfSeveralQuestionsIsLookedUpOnce() {
        openQuestionService.add(question(1, 41));
        openQuestionService.add(question(2, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 41);

        assertThat(handle(changed("reply_to_message", repliedMessage(41, true)))).isEqualTo(Result.ANSWERED);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAMissingConnectionOfSeveralQuestionsIsLookedUpOnce() {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        openQuestionService.add(question(1, 41));
        openQuestionService.add(question(2, 42));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAFailedConnectionLookupPassesOn() {
        openQuestionService.add(question(1, 42));

        when(connectionService.fetchConnection(anyLong())).thenThrow(new IllegalStateException("unavailable"));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAFailedLookupAfterAFailedResumeStartsNoRun() {
        telegramTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1, 42));

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, BOT_TOKEN)))
            .thenThrow(new IllegalStateException("unavailable"))
            .thenReturn(Optional.of(connection(10, BOT_TOKEN)));
        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("unavailable"))
            .thenReturn(JobResumeOutcome.GONE);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        verify(connectionService, times(3)).fetchConnection(10);
    }

    @Test
    void testAFailedLookupOnTheLastAttemptAfterAFailedResumeStartsNoRun(CapturedOutput capturedOutput) {
        givenFailedResume();

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, BOT_TOKEN)))
            .thenThrow(new IllegalStateException("unavailable"));

        assertThat(handle(sentBefore(70))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        verify(connectionService, times(2)).fetchConnection(10);

        assertThat(capturedOutput.getAll()).contains("This was the last attempt, so the open question 1 of job 5");
    }

    @Test
    void testAFailedLookupOnTheLastAttemptPassesOnWhenNoResumeFailed() {
        openQuestionService.add(question(1, 42));

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, BOT_TOKEN)))
            .thenThrow(new IllegalStateException("unavailable"));
        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(sentBefore(70))).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    @Test
    void testAQuestionOfADeletedConnectionPassesOn() {
        openQuestionService.add(question(1, 42));

        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @ParameterizedTest
    @EnumSource(value = JobResumeOutcome.class, names = {
        "GONE", "NOT_ALLOWED"
    })
    void testAnAnswerThatTheRunDoesNotTakePassesOn(JobResumeOutcome jobResumeOutcome) {
        openQuestionService.add(question(1, 42));

        givenOutcome(jobResumeOutcome);

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertRow(1, jobResumeOutcome == JobResumeOutcome.GONE, null);
    }

    @Test
    void testAFailedMarkStillAnswers(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        mockRestServiceServer.expect(requestTo(url(BOT_TOKEN, "editMessageText")))
            .andRespond(withServerError());

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        assertThat(capturedOutput.getAll()).contains("editMessageText")
            .doesNotContain(BOT_TOKEN);
    }

    @Test
    void testAPersonWithoutANameIsNotNamed() {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectCall(
            BOT_TOKEN, "editMessageText",
            Map.of(
                "chat_id", "7", "link_preview_options", Map.of("is_disabled", true), "message_id", 42, "text",
                "Answered."));

        assertThat(handle(changed("from", Map.of("id", 7, "is_bot", false)))).isEqualTo(Result.ANSWERED);

        mockRestServiceServer.verify();
    }

    @Test
    void testAnInterruptEndsTheWaitAndKeepsTheFlag() {
        telegramTypedAnswerHandler = createHandler(Duration.ofMinutes(5));

        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        Thread thread = Thread.currentThread();

        thread.interrupt();

        Result result = handle(message());

        assertThat(Thread.interrupted()).isTrue();
        assertThat(result).isEqualTo(Result.RETRY);
    }

    private static Stream<String> otherPayloads() {
        Map<String, Object> photo = changed("caption", "Graz");

        photo.remove("text");

        return Stream.of(
            "", "no json", "[]", "{}", "{\"message\":7}", JsonUtils.write(Map.of("edited_message", message())),
            JsonUtils.write(Map.of("channel_post", message())), update(photo), update(changed("text", " ")),
            update(changed("entities", List.of(Map.of("type", "bot_command", "offset", 0, "length", 6)))),
            update(changed("from", Map.of("id", 7, "is_bot", true))),
            update(changed("sender_chat", Map.of("id", 9))), update(changed("chat", Map.of("type", "private"))),
            update(changed("date", "today")));
    }

    private void assertAnswers(Map<String, Object> message) {
        openQuestionService.add(question(1, 42));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "7", 42);

        assertThat(handle(message)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        mockRestServiceServer.verify();
    }

    private void assertRow(long id, boolean closed, String answerMessageId) {
        OpenQuestion openQuestion = openQuestionService.get(id);

        assertThat(openQuestion.isClosed()).isEqualTo(closed);
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo(answerMessageId);
    }

    private void assertUntouched() {
        assertRow(1, false, null);

        verify(openQuestionService, never()).claim(anyLong(), any());
        verifyNoInteractions(jobResumeFacade);
    }

    private static OpenQuestion beingSent(OpenQuestion openQuestion) {
        openQuestion.setMessageId(null);

        return openQuestion;
    }

    private static Map<String, Object> changed(String name, Object value) {
        Map<String, Object> message = message();

        message.put(name, value);

        return message;
    }

    private static Connection connection(long id, String botToken) {
        Connection connection = new Connection();

        connection.setComponentName("telegram");
        connection.setId(id);
        connection.setParameters(Map.of("botToken", botToken));
        connection.setType(PlatformType.AUTOMATION);

        return connection;
    }

    private TelegramTypedAnswerHandler createHandler(Duration waitTime) {
        return new TelegramTypedAnswerHandler(
            connectionService, openQuestionService,
            new TypedAnswerResolver(approvalResolutionLookup, jobResumeFacade, openQuestionService), restClient,
            waitTime, Duration.ofMillis(1));
    }

    private void expectCall(String botToken, String method, Map<String, ?> body) {
        mockRestServiceServer.expect(requestTo(url(botToken, method)))
            .andExpect(content().json(JsonUtils.write(body), JsonCompareMode.STRICT))
            .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));
    }

    private void expectMark(String botToken, String chatId, long messageId) {
        expectCall(
            botToken, "editMessageText",
            Map.of(
                "chat_id", chatId, "link_preview_options", Map.of("is_disabled", true), "message_id", messageId,
                "text", "Answered by @ann."));
    }

    private void expectNote(String text) {
        expectCall(
            BOT_TOKEN, "sendMessage",
            Map.of("chat_id", "7", "reply_parameters", Map.of("message_id", 43), "text", text));
    }

    private void givenFailedResume() {
        openQuestionService.add(question(1, 42));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("unavailable"));
    }

    private void givenOutcome(JobResumeOutcome jobResumeOutcome) {
        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(jobResumeOutcome);
    }

    private static OpenQuestion groupQuestion(long id, long messageId) {
        OpenQuestion openQuestion = question(id, messageId);

        openQuestion.setConversationId(GROUP_ID);

        return openQuestion;
    }

    private static Map<String, Object> groupReply(long repliedMessageId, boolean bot) {
        Map<String, Object> message = changed("chat", Map.of("id", Long.parseLong(GROUP_ID), "type", "supergroup"));

        message.put("reply_to_message", repliedMessage(repliedMessageId, bot));

        return message;
    }

    private Result handle(Map<String, Object> message) {
        return telegramTypedAnswerHandler.handle(update(message), SECRET);
    }

    private static Map<String, Object> message() {
        Instant now = Instant.now();

        return new HashMap<>(
            Map.of(
                "chat", Map.of("id", 7, "type", "private"), "date", now.getEpochSecond(), "from",
                Map.of("id", 7, "is_bot", false, "first_name", "Ann", "username", "ann"), "message_id", 43, "text",
                "Graz"));
    }

    private static OpenQuestion question(long id, long messageId) {
        Instant now = Instant.now();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("telegram");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId("7");
        openQuestion.setExpiresAt(now.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(5);
        openQuestion.setMessageId(String.valueOf(messageId));
        openQuestion.setPersonId("7");
        openQuestion.setResumeId("resume-" + id);

        ReflectionTestUtils.setField(openQuestion, "createdDate", now);

        return openQuestion;
    }

    private static Map<String, Object> repliedMessage(long messageId, boolean bot) {
        return Map.of("message_id", messageId, "from", Map.of("id", 123, "is_bot", bot));
    }

    private static Map<String, Object> sentBefore(long age) {
        Instant now = Instant.now();

        return changed("date", now.getEpochSecond() - age);
    }

    private static String update(Map<String, Object> message) {
        return JsonUtils.write(Map.of("message", message, "update_id", 1));
    }

    private static String url(String botToken, String method) {
        return "https://api.telegram.org/bot" + botToken + "/" + method;
    }
}
