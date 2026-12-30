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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Invalid;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class MicrosoftTeamsBotTypedAnswerHandlerTest {

    private static final String APP_ID = "app-1";
    private static final String AUTHORIZATION = "Bearer a.b.c";
    private static final String CONVERSATION_ID = "C";
    private static final String MORE_THAN_ONE_TEXT =
        "There is more than one open question here. Quote the question you want to answer, or answer on its card.";
    private static final String PERSON_ID = "29:ana";
    private static final String QUEUED_TEXT = "Another step of this run is waiting first. Please answer again later.";
    private static final Responder RESPONDER = Responder.microsoftTeamsBot("aad-1", "Ana", Set.of(10L));
    private static final String SERVICE_URL = "https://smba.trafficmanager.net/emea/";
    private static final String TENANT_ID = "11111111-2222-3333-4444-aaaaaaaaaaaa";
    private static final String ACTIVITIES_URL = SERVICE_URL + "v3/conversations/C/activities";

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final BotFrameworkTokenVerifier botFrameworkTokenVerifier = mock(BotFrameworkTokenVerifier.class);
    private final BotFrameworkTokens botFrameworkTokens = mock(BotFrameworkTokens.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final Instant createdDate = Instant.now()
        .minusSeconds(20);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final InMemoryOpenQuestionService openQuestionService = spy(new InMemoryOpenQuestionService());

    private MicrosoftTeamsBotCardUpdater cardUpdater;
    private MicrosoftTeamsBotTypedAnswerHandler handler;
    private MockRestServiceServer mockRestServiceServer;
    private RestClient restClient;

    @BeforeEach
    void beforeEach() {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .ignoreExpectOrder(true)
            .build();
        restClient = restClientBuilder.build();
        handler = createHandler(Duration.ZERO, Runnable::run);

        when(botFrameworkTokenVerifier.verify(AUTHORIZATION, SERVICE_URL, "msteams"))
            .thenReturn(new Valid(APP_ID, SERVICE_URL));
        when(botFrameworkTokens.getToken(any(), any(), any())).thenReturn("bot-token");
        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, APP_ID, TENANT_ID)));
    }

    @ParameterizedTest
    @MethodSource("otherActivities")
    void testAnotherActivityPassesOnWithoutALookup(String rawBody) {
        openQuestionService.add(question(1));

        assertThat(handler.handle(rawBody, AUTHORIZATION)).isEqualTo(Result.PASSED_ON);

        verify(openQuestionService, never()).getConversationOpenQuestions(any(), any());
        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "personal", "groupChat", "channel"
    })
    void testALaterMessageOfThePersonIsTheAnswer(String conversationType) {
        openQuestionService.add(question(1));

        expectAnsweredCard("Answered by Ana");
        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(inConversation(conversationType))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);

        mockRestServiceServer.verify();
    }

    @Test
    void testTheMentionOfTheBotIsNotPartOfTheAnswer() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> activity = changed("text", "<at>Helper</at> Graz");

        activity.put(
            "entities",
            List.of(Map.of("type", "mention", "text", "<at>Helper</at>", "mentioned", Map.of("id", "28:bot"))));

        assertThat(handle(activity)).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);
    }

    @Test
    void testAFormattedMessageIsTheAnswer() {
        assertAnswers(changed("attachments", List.of(Map.of("contentType", "text/html", "content", "<p>Graz</p>"))));
    }

    @Test
    void testAPersonWithoutAnEntraIdCanAnswer() {
        openQuestionService.add(question(1));

        expectAnsweredCard("Answered");
        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(changed("from", Map.of("id", PERSON_ID)))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply(
            "resume-1", "Graz", Responder.microsoftTeamsBot("", null, Set.of(10L)));

        mockRestServiceServer.verify();
    }

    @Test
    void testAMentionInAnotherThreadPassesOn() {
        openQuestionService.add(question(1));

        assertThat(handle(changed("conversation", conversation("C;messageid=2", "channel"))))
            .isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAMessageOfAnotherPersonPassesOn() {
        openQuestionService.add(question(1));

        assertThat(handle(changed("from", Map.of("id", "29:bob", "name", "Bob")))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @ParameterizedTest
    @CsvSource({
        "-1, PASSED_ON", "0, PASSED_ON", "1, ANSWERED"
    })
    void testOnlyALaterMessageIsTheAnswer(long milliseconds, Result result) {
        OpenQuestion openQuestion = question(1);
        Instant askedAt = Instant.ofEpochMilli(createdDate.toEpochMilli());

        ReflectionTestUtils.setField(openQuestion, "createdDate", askedAt);

        openQuestionService.add(openQuestion);

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(changed("timestamp", String.valueOf(askedAt.plusMillis(milliseconds))))).isEqualTo(result);

        assertRow(1, result == Result.ANSWERED, result == Result.ANSWERED ? "answer-1" : null);
    }

    @Test
    void testATimestampWithAnOffsetIsRead() {
        Instant answeredAt = createdDate.plusSeconds(5);

        assertAnswers(changed("timestamp", String.valueOf(answeredAt.atOffset(ZoneOffset.ofHours(-2)))));
    }

    @Test
    void testAMessageJustBeforeTheQuestionIsLogged(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        handle(changed("timestamp", String.valueOf(createdDate.minusSeconds(60))));

        assertThat(capturedOutput.getAll()).doesNotContain("the clock of the server is ahead");

        handle(changed("timestamp", String.valueOf(createdDate.minusSeconds(5))));

        assertThat(capturedOutput.getAll()).contains("open question 1 of job 5", "the clock of the server is ahead");

        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testAQuoteOfTheQuestionNeedsNoLaterTime() {
        Map<String, Object> activity = quote("card-1");

        activity.put("timestamp", String.valueOf(createdDate.minusSeconds(5)));

        assertAnswers(activity);
    }

    @ParameterizedTest
    @CsvSource({
        "personal, PASSED_ON", "groupChat, PASSED_ON", "channel, ANSWERED"
    })
    void testAQuoteOfAnotherMessageStartsARunOutsideAChannel(String conversationType, Result result) {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> activity = quote("other");

        activity.put("conversation", conversation(CONVERSATION_ID, conversationType));

        assertThat(handle(activity)).isEqualTo(result);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "personal", "groupChat", "channel"
    })
    void testAQuoteNarrowsTwoQuestionsToOne(String conversationType) {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> activity = quote("card-1");

        activity.put("conversation", conversation(CONVERSATION_ID, conversationType));

        assertThat(handle(activity)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");
        assertRow(2, false, null);
    }

    @ParameterizedTest
    @CsvSource({
        "card-1, ANSWERED", "other, PASSED_ON"
    })
    void testAQuoteNextToAMentionIsRead(String quotedMessageId, Result result) {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> activity = inConversation("groupChat");

        activity.put(
            "entities",
            List.of(
                Map.of("type", "mention", "text", "<at>Helper</at>", "mentioned", Map.of("id", "28:bot")),
                Map.of("type", "quotedReply", "quotedReply", Map.of("messageId", quotedMessageId))));

        assertThat(handle(activity)).isEqualTo(result);

        assertRow(1, result == Result.ANSWERED, result == Result.ANSWERED ? "answer-1" : null);
        assertRow(2, false, null);
    }

    @Test
    void testAQuoteThatMatchesNoOpenQuestionIsLogged(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        assertThat(handle(quote("other"))).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("quotes another message than the open question 1 of job 5");

        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testAQuoteOfAnotherPersonIsNotLogged(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        Map<String, Object> activity = quote("other");

        activity.put("from", Map.of("id", "29:bob", "name", "Bob"));

        assertThat(handle(activity)).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).doesNotContain("quotes another message");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "personal", "groupChat", "channel"
    })
    void testAQuoteOfAnAnsweredQuestionDoesNotAnswerAnotherOne(String conversationType) {
        OpenQuestion answeredOpenQuestion = question(2);

        ReflectionTestUtils.setField(answeredOpenQuestion, "answerMessageId", "earlier");
        ReflectionTestUtils.setField(answeredOpenQuestion, "closed", true);

        openQuestionService.add(question(1));
        openQuestionService.add(answeredOpenQuestion);

        Map<String, Object> activity = quote("card-2");

        activity.put("conversation", conversation(CONVERSATION_ID, conversationType));

        assertThat(handle(activity)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTwoQuestionsWithoutAQuoteGetANote() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        expectNote(MORE_THAN_ONE_TEXT);

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testAQuestionBehindAnotherStepGetsANoteAndStaysOpen() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.checkQueued("resume-1")).thenReturn(true);
        expectNote(QUEUED_TEXT);

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testAFailedNoteIsLoggedWithoutPrivateContent(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        mockRestServiceServer.expect(requestTo(ACTIVITIES_URL))
            .andRespond(withServerError());

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);
        assertThat(capturedOutput.getAll()).contains(
            "Could not send a Microsoft Teams message with the connections [10]: status 500");

        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testARejectedNoteIsLogged(CapturedOutput capturedOutput) {
        handler = createHandler(Duration.ZERO, command -> {
            throw new RejectedExecutionException();
        });

        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);
        assertThat(capturedOutput.getAll()).contains(
            "Could not send a Microsoft Teams message with the connections [10]");
    }

    @Test
    void testTheSameMessageAgainIsAnsweredWithoutAnotherResume() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);
        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade, times(1)).resumeJobWithReply(any(), any(), any());
    }

    @Test
    void testAnInvalidSignaturePassesOn() {
        openQuestionService.add(question(1));

        when(botFrameworkTokenVerifier.verify(AUTHORIZATION, SERVICE_URL, "msteams"))
            .thenReturn(new Invalid("reason"));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTheAppIdIsComparedWithoutItsLetterCase() {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, " APP-1 ", TENANT_ID)));

        assertAnswers(activity());
    }

    @Test
    void testAQuestionOfAnotherBotPassesOnWithoutAWarning(CapturedOutput capturedOutput) {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, "app-2", TENANT_ID)));

        openQuestionService.add(question(1));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).doesNotContain("cannot answer the open question");

        assertUntouched();
    }

    @Test
    void testAQuestionOfAnotherMicrosoftTenantPassesOn() {
        when(connectionService.fetchConnection(10))
            .thenReturn(Optional.of(connection(10, APP_ID, "99999999-2222-3333-4444-aaaaaaaaaaaa")));

        openQuestionService.add(question(1));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAQuestionOfADeletedConnectionPassesOnWithAWarning(CapturedOutput capturedOutput) {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        openQuestionService.add(question(1));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("cannot answer the open question 1 of job 5");

        assertUntouched();
        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testAMessageWaitsForAQuestionThatIsBeingSent() {
        handler = createHandler(Duration.ofSeconds(10), Runnable::run);

        openQuestionService.add(beingSent(question(1)));

        when(openQuestionService.getConversationOpenQuestions("microsoftTeamsBot", CONVERSATION_ID))
            .thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "card-1");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");
    }

    @Test
    void testAQuoteWaitsForAQuestionThatIsBeingSent() {
        handler = createHandler(Duration.ofSeconds(10), Runnable::run);

        openQuestionService.add(beingSent(question(1)));

        when(openQuestionService.getConversationOpenQuestions("microsoftTeamsBot", CONVERSATION_ID))
            .thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "card-1");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> activity = quote("card-1");

        activity.put("timestamp", String.valueOf(createdDate.minusSeconds(5)));

        assertThat(handle(activity)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");
    }

    @Test
    void testAQuoteDoesNotWaitForAnotherQuestionThatIsBeingSent() {
        handler = createHandler(Duration.ofSeconds(10), Runnable::run);

        openQuestionService.add(question(1));
        openQuestionService.add(beingSent(question(2)));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(quote("card-1"))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");

        verify(openQuestionService, times(1)).getConversationOpenQuestions(any(), any());
    }

    @Test
    void testAQuestionThatIsNeverSentPassesOn() {
        openQuestionService.add(beingSent(question(1)));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAStepThatIsSuspendedWithinTheWaitIsAnswered() {
        handler = createHandler(Duration.ofSeconds(10), Runnable::run);

        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK);
        allowCardUpdates();

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade, times(2)).resumeJobWithReply(any(), any(), any());
    }

    @Test
    void testAStepThatIsNeverSuspendedPassesOn() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    @Test
    void testAFailedResumeDropsTheMessageAndReleasesTheQuestion(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("Graz of Ana"));

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);
        assertThat(capturedOutput.getAll()).contains("This was the last attempt, so the open question 1 of job 5");

        assertRow(1, false, null);
        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testAFailedLookupAfterAFailedResumeStartsNoRun(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("unavailable"));
        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, APP_ID, TENANT_ID)))
            .thenThrow(new IllegalStateException("unavailable"));

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        verify(connectionService, times(2)).fetchConnection(10);

        assertThat(capturedOutput.getAll()).contains("This was the last attempt, so the open question 1 of job 5");
    }

    @Test
    void testAConnectionOfSeveralQuestionsIsLookedUpOnce() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(quote("card-1"))).isEqualTo(Result.ANSWERED);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAMissingConnectionOfSeveralQuestionsIsLookedUpOnce(CapturedOutput capturedOutput) {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains(
            "cannot answer the open question 1 of job 5", "cannot answer the open question 2 of job 5");

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAFailedConnectionLookupPassesOn(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(connectionService.fetchConnection(10)).thenThrow(new IllegalStateException("password=secret"));

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll())
            .contains("Could not look up the open questions of a Microsoft Teams conversation");

        assertUntouched();
        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testALaterPressDoesNotReplaceTheAnsweredCard() {
        openQuestionService.add(question(1));

        expectAnsweredCard("Answered by Ana");

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(JobResumeOutcome.OK);

        assertThat(handle(activity())).isEqualTo(Result.ANSWERED);

        cardUpdater.scheduleUpdate(
            SERVICE_URL, CONVERSATION_ID, "card-1", List.of(connection(10, APP_ID, TENANT_ID)), Map.of(), false);

        mockRestServiceServer.verify();
    }

    @Test
    void testAFailedLookupPassesOn(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("password=secret")).when(openQuestionService)
            .getConversationOpenQuestions(any(), any());

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll())
            .contains("Could not look up the open questions of a Microsoft Teams conversation");

        assertNothingPrivate(capturedOutput);
    }

    @Test
    void testAPersonWhoMayNotAnswerPassesOn() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.NOT_ALLOWED);

        assertThat(handle(activity())).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    private static Stream<String> otherActivities() {
        Map<String, Object> activityWithoutTimestamp = activity();

        activityWithoutTimestamp.remove("timestamp");

        return Stream.of(
            "", "no json", "[]", "{}", write(changed("type", "invoke")), write(changed("type", "conversationUpdate")),
            write(changed("text", " ")), write(changed("id", "")), write(changed("timestamp", "today")),
            write(changed("conversation", Map.of())), write(changed("from", Map.of("id", "28:other"))),
            write(changed("attachments", List.of(Map.of("contentType", "image/png")))),
            write(
                changed(
                    "attachments",
                    List.of(Map.of("contentType", "application/vnd.microsoft.teams.file.download.info")))),
            write(activityWithoutTimestamp));
    }

    private static Map<String, Object> activity() {
        Map<String, Object> activity = new HashMap<>();

        activity.put("channelId", "msteams");
        activity.put("conversation", conversation(CONVERSATION_ID, "personal"));
        activity.put("from", Map.of("aadObjectId", "aad-1", "id", PERSON_ID, "name", "Ana"));
        activity.put("id", "answer-1");
        activity.put("recipient", Map.of("id", "28:bot", "name", "Helper"));
        activity.put("serviceUrl", SERVICE_URL);
        activity.put("text", "Graz");
        activity.put("timestamp", String.valueOf(Instant.now()));
        activity.put("type", "message");

        return activity;
    }

    private void allowCardUpdates() {
        mockRestServiceServer.expect(ExpectedCount.between(0, 5), requestTo(ACTIVITIES_URL + "/card-1"))
            .andExpect(method(HttpMethod.PUT))
            .andRespond(withSuccess());
    }

    private void assertAnswers(Map<String, Object> activity) {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(activity)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "answer-1");
    }

    private static void assertNothingPrivate(CapturedOutput capturedOutput) {
        assertThat(capturedOutput.getAll()).doesNotContain(
            "Graz", "Ana", "aad-1", PERSON_ID, "resume-1", "bot-token", "app-secret", "password=secret",
            "trafficmanager");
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
        Map<String, Object> activity = activity();

        activity.put(name, value);

        return activity;
    }

    private static Connection connection(long id, String clientId, String tenantId) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(Map.of("clientId", clientId, "clientSecret", "app-secret", "tenantId", tenantId));

        return connection;
    }

    private static Map<String, Object> conversation(String id, String conversationType) {
        return Map.of("conversationType", conversationType, "id", id, "tenantId", TENANT_ID);
    }

    private MicrosoftTeamsBotTypedAnswerHandler createHandler(Duration waitTime, Executor noteExecutor) {
        MicrosoftTeamsBotClient microsoftTeamsBotClient = new MicrosoftTeamsBotClient(botFrameworkTokens, restClient);

        cardUpdater = new MicrosoftTeamsBotCardUpdater(microsoftTeamsBotClient, Clock.systemUTC(), Runnable::run);

        return new MicrosoftTeamsBotTypedAnswerHandler(
            botFrameworkTokenVerifier, cardUpdater, connectionService, microsoftTeamsBotClient, openQuestionService,
            new TypedAnswerResolver(approvalResolutionLookup, jobResumeFacade, openQuestionService), noteExecutor,
            waitTime, Duration.ofMillis(1));
    }

    private void expectAnsweredCard(String text) {
        mockRestServiceServer.expect(requestTo(ACTIVITIES_URL + "/card-1"))
            .andExpect(method(HttpMethod.PUT))
            .andExpect(header("Authorization", "Bearer bot-token"))
            .andExpect(jsonPath("$.attachments[0].content.body[0].text").value(text))
            .andRespond(withSuccess());
    }

    private void expectNote(String text) {
        mockRestServiceServer.expect(requestTo(ACTIVITIES_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer bot-token"))
            .andExpect(content().json(write(Map.of("text", text, "type", "message")), JsonCompareMode.STRICT))
            .andRespond(withSuccess());
    }

    private void givenOutcome(JobResumeOutcome jobResumeOutcome) {
        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(jobResumeOutcome);

        if (jobResumeOutcome == JobResumeOutcome.OK) {
            allowCardUpdates();
        }
    }

    private Result handle(Map<String, Object> activity) {
        return handler.handle(write(activity), AUTHORIZATION);
    }

    private static Map<String, Object> inConversation(String conversationType) {
        return changed("conversation", conversation(CONVERSATION_ID, conversationType));
    }

    private OpenQuestion question(long id) {
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("microsoftTeamsBot");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId(CONVERSATION_ID);
        openQuestion.setExpiresAt(createdDate.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(5);
        openQuestion.setMessageId("card-" + id);
        openQuestion.setPersonId(PERSON_ID);
        openQuestion.setResumeId("resume-" + id);

        ReflectionTestUtils.setField(openQuestion, "createdDate", createdDate);

        return openQuestion;
    }

    private static Map<String, Object> quote(String messageId) {
        return changed(
            "entities", List.of(Map.of("type", "quotedReply", "quotedReply", Map.of("messageId", messageId))));
    }

    private static String write(Map<String, Object> activity) {
        return JsonUtils.write(activity);
    }
}
