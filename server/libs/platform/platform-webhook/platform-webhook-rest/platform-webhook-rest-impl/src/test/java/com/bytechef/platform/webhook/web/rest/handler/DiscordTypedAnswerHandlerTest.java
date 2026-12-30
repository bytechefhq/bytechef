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
import static org.mockito.Mockito.doAnswer;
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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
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
class DiscordTypedAnswerHandlerTest {

    private static final String BOT_TOKEN = "MTIzNDU2Nzg5.abc.def";
    private static final String CHANNEL_ID = "500";
    private static final DiscordBot DISCORD_BOT = new DiscordBot("tenant1", "123456789", "workflow", 1, null, true);
    private static final String MORE_THAN_ONE_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String OTHER_BOT_TOKEN = "OTg3NjU0MzIx.abc.def";
    private static final String QUEUED_TEXT = "Another step of this run is waiting first. Please answer again later.";
    private static final Responder RESPONDER = Responder.discord("7", "Ana");

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final InMemoryOpenQuestionService openQuestionService = spy(new InMemoryOpenQuestionService());

    private DiscordTypedAnswerHandler discordTypedAnswerHandler;
    private MockRestServiceServer mockRestServiceServer;
    private RestClient restClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("https://discord.test");

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();
        restClient = restClientBuilder.build();
        discordTypedAnswerHandler = createHandler(Duration.ZERO);

        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, BOT_TOKEN)));
        when(connectionService.fetchConnection(11)).thenReturn(Optional.of(connection(11, OTHER_BOT_TOKEN)));
    }

    @Test
    void testAMessageInADirectMessageOrThreadIsTheAnswer() {
        assertAnswers(message(null, false, false));

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);
    }

    @Test
    void testAReplyToTheQuestionInADirectMessageOrThreadIsTheAnswer() {
        assertAnswers(message("42", true, false));
    }

    @Test
    void testAReplyToAPersonInADirectMessageOrThreadIsTheAnswer() {
        assertAnswers(message("40", false, false));
    }

    @Test
    void testAReplyToTheQuestionInAChannelIsTheAnswer() {
        assertAnswers(message("42", true, true));
    }

    @Test
    void testAReplyToAnotherMessageOfTheBotPassesOn() {
        assertPassesOn(message("40", true, false));
        assertPassesOn(message("40", true, true));
    }

    @Test
    void testAChannelMessageWithoutAReplyPassesOn() {
        assertPassesOn(message(null, false, true));
        assertPassesOn(message("40", false, true));
    }

    @ParameterizedTest
    @CsvSource({
        "42, 42, PASSED_ON", "41, 42, PASSED_ON", "99, 100, PASSED_ON", "100, 99, ANSWERED",
        "9223372036854775808, 9223372036854775807, ANSWERED", "x, 42, PASSED_ON", "43, x, PASSED_ON"
    })
    void testOnlyAMessageAfterTheQuestionIsTheAnswer(String messageId, String questionMessageId, Result result) {
        openQuestionService.add(question(1, questionMessageId));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, questionMessageId, "Answered by Ana.");

        assertThat(handle(new DiscordTypedMessage(CHANNEL_ID, messageId, "7", "Ana", "Graz", null, false, false)))
            .isEqualTo(result);

        assertRow(1, result == Result.ANSWERED, result == Result.ANSWERED ? messageId : null);
    }

    @Test
    void testAMessageOfAnotherPersonPassesOn() {
        assertPassesOn(new DiscordTypedMessage(CHANNEL_ID, "43", "8", "Bob", "Graz", "42", true, false));
    }

    @Test
    void testAMessageToAnotherBotPassesOn() {
        openQuestionService.add(question(1, "42"));

        DiscordBot otherDiscordBot = new DiscordBot("tenant1", "987654321", "workflow", 1, null, true);

        assertThat(discordTypedAnswerHandler.handle(otherDiscordBot, message("42", true, false)))
            .isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testABotAnswersOnlyItsOwnQuestion() {
        OpenQuestion otherOpenQuestion = question(2, "42");

        otherOpenQuestion.setConnectionId(11);

        openQuestionService.add(question(1, "41"));
        openQuestionService.add(otherOpenQuestion);

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "41", "Answered by Ana.");

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
        assertRow(2, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testTheQuestionsOfTheTenantOfTheBotAreRead() {
        List<String> tenantIds = new ArrayList<>();

        when(openQuestionService.getConversationOpenQuestions(any(), any())).thenAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            return List.of();
        });

        assertThat(handle(message(null, false, false))).isEqualTo(Result.PASSED_ON);
        assertThat(tenantIds).containsOnly("tenant1");
    }

    @Test
    void testAReplyNarrowsTwoQuestionsToOne() {
        openQuestionService.add(question(1, "41"));
        openQuestionService.add(question(2, "42"));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "41", "Answered by Ana.");

        assertThat(handle(message("41", true, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
        assertRow(2, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testTwoQuestionsWithoutAReplyGetANote() {
        openQuestionService.add(question(1, "41"));
        openQuestionService.add(question(2, "42"));

        expectNote(MORE_THAN_ONE_TEXT);

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testAQuestionBehindAnotherStepGetsANoteAndStaysOpen() {
        openQuestionService.add(question(1, "42"));

        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.checkQueued("resume-1")).thenReturn(true);
        expectNote(QUEUED_TEXT);

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testTheSameMessageAgainIsAnsweredWithoutAnotherResume() {
        assertAnswers(message(null, false, false));

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade, times(1)).resumeJobWithReply(any(), any(), any());
    }

    @Test
    void testAMessageWaitsForAQuestionThatIsBeingSent() {
        discordTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1, null));

        when(openQuestionService.getConversationOpenQuestions("discord", CHANNEL_ID)).thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "42");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "42", "Answered by Ana.");

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
    }

    @Test
    void testAReplyInAChannelWaitsForAQuestionThatIsBeingSent() {
        discordTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1, null));

        when(openQuestionService.getConversationOpenQuestions("discord", CHANNEL_ID)).thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "42");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "42", "Answered by Ana.");

        assertThat(handle(message("42", true, true))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");
    }

    @Test
    void testAReplyDoesNotWaitForAnotherQuestionThatIsBeingSent() {
        openQuestionService.add(question(1, "41"));
        openQuestionService.add(question(2, null));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "41", "Answered by Ana.");

        assertThat(handle(message("41", true, false))).isEqualTo(Result.ANSWERED);

        verify(openQuestionService, times(1)).getConversationOpenQuestions(any(), any());

        assertRow(1, true, "43");
        assertRow(2, false, null);
    }

    @Test
    void testAMessagePassesOnWhenTheQuestionIsNeverSent() {
        openQuestionService.add(question(1, null));

        assertThat(handle(message(null, false, false))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAChannelMessageWithoutAReplyDoesNotWaitForAQuestionThatIsBeingSent() {
        discordTypedAnswerHandler = createHandler(Duration.ofMinutes(5));

        openQuestionService.add(question(1, null));

        assertThat(handle(message(null, false, true))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAStepThatIsSuspendedWithinTheWaitIsAnsweredInOneCall() {
        discordTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1, "42"));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "42", "Answered by Ana.");

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        verify(jobResumeFacade, times(3)).resumeJobWithReply(any(), any(), any());
    }

    @Test
    void testAFailedResumeIsTriedAgainAndThenReleased(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1, "42"));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("password=secret"));

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        verify(jobResumeFacade, times(2)).resumeJobWithReply(any(), any(), any());

        assertThat(capturedOutput.getAll())
            .contains("This was the last attempt, so the open question 1 of job 5 did not get the message")
            .doesNotContain("password=secret", "resume-1", "Graz", "Ana");
    }

    @Test
    void testAnInterruptedRetryReleasesTheQuestion(CapturedOutput capturedOutput) {
        discordTypedAnswerHandler = createHandler(Duration.ofMinutes(5));

        openQuestionService.add(question(1, "42"));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("password=secret"));

        List<Boolean> interruptedStates = new ArrayList<>();

        doAnswer(invocation -> {
            Thread currentThread = Thread.currentThread();

            interruptedStates.add(currentThread.isInterrupted());

            return invocation.callRealMethod();
        }).when(openQuestionService)
            .release(1, "43");

        Thread thread = Thread.currentThread();

        thread.interrupt();

        Result result = handle(message(null, false, false));

        assertThat(Thread.interrupted()).isTrue();
        assertThat(result.isFinal()).isTrue();
        assertThat(interruptedStates).containsExactly(false);

        assertRow(1, false, null);

        assertThat(capturedOutput.getAll())
            .contains("so the open question 1 of job 5 did not get the message typed in Discord")
            .doesNotContain("password=secret", "resume-1", "Graz", "Ana");
    }

    @Test
    void testAFailedLookupPassesOn(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("password=secret")).when(openQuestionService)
            .getConversationOpenQuestions(any(), any());

        assertThat(handle(message(null, false, false))).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("Could not look up the open questions of a Discord channel")
            .doesNotContain("password=secret");
    }

    @Test
    void testAConnectionOfSeveralQuestionsIsLookedUpOnce() {
        openQuestionService.add(question(1, "41"));
        openQuestionService.add(question(2, "42"));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "41", "Answered by Ana.");

        assertThat(handle(message("41", true, false))).isEqualTo(Result.ANSWERED);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAMissingConnectionOfSeveralQuestionsIsLookedUpOnce() {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        openQuestionService.add(question(1, "41"));
        openQuestionService.add(question(2, "42"));

        assertThat(handle(message(null, false, false))).isEqualTo(Result.PASSED_ON);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAQuestionOfADeletedConnectionPassesOn() {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        assertPassesOn(message("42", true, false));
    }

    @ParameterizedTest
    @EnumSource(value = JobResumeOutcome.class, names = {
        "GONE", "NOT_ALLOWED"
    })
    void testAnAnswerThatTheRunDoesNotTakePassesOn(JobResumeOutcome jobResumeOutcome) {
        openQuestionService.add(question(1, "42"));

        givenOutcome(jobResumeOutcome);

        assertThat(handle(message(null, false, false))).isEqualTo(Result.PASSED_ON);

        assertRow(1, jobResumeOutcome == JobResumeOutcome.GONE, null);
    }

    @Test
    void testAFailedMarkStillAnswers(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1, "42"));

        givenOutcome(JobResumeOutcome.OK);
        mockRestServiceServer.expect(requestTo("https://discord.test/channels/500/messages/42"))
            .andRespond(withServerError());

        assertThat(handle(message(null, false, false))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        assertThat(capturedOutput.getAll()).contains("Discord PATCH call with connection 10 failed with status 500")
            .doesNotContain(BOT_TOKEN);
    }

    @ParameterizedTest
    @CsvSource({
        "'', Answered.", "*Ana*, Answered by \\*Ana\\*."
    })
    void testTheNameOfThePersonIsShownAsPlainText(String personName, String text) {
        openQuestionService.add(question(1, "42"));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "42", text);

        assertThat(handle(new DiscordTypedMessage(CHANNEL_ID, "43", "7", personName, "Graz", null, false, false)))
            .isEqualTo(Result.ANSWERED);

        mockRestServiceServer.verify();
    }

    private void assertAnswers(DiscordTypedMessage discordTypedMessage) {
        openQuestionService.add(question(1, "42"));

        givenOutcome(JobResumeOutcome.OK);
        expectMark(BOT_TOKEN, "42", "Answered by Ana.");

        assertThat(handle(discordTypedMessage)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "43");

        mockRestServiceServer.verify();
    }

    private void assertPassesOn(DiscordTypedMessage discordTypedMessage) {
        openQuestionService.add(question(1, "42"));

        assertThat(handle(discordTypedMessage)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    private void assertRow(long id, boolean closed, @Nullable String answerMessageId) {
        OpenQuestion openQuestion = openQuestionService.get(id);

        assertThat(openQuestion.isClosed()).isEqualTo(closed);
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo(answerMessageId);
    }

    private void assertUntouched() {
        assertRow(1, false, null);

        verify(openQuestionService, never()).claim(anyLong(), any());
        verifyNoInteractions(jobResumeFacade);
    }

    private static Connection connection(long id, String token) {
        Connection connection = new Connection();

        connection.setComponentName("discord");
        connection.setId(id);
        connection.setParameters(Map.of("token", token));
        connection.setType(PlatformType.AUTOMATION);

        return connection;
    }

    private DiscordTypedAnswerHandler createHandler(Duration waitTime) {
        return new DiscordTypedAnswerHandler(
            connectionService, openQuestionService,
            new TypedAnswerResolver(approvalResolutionLookup, jobResumeFacade, openQuestionService), restClient,
            waitTime, Duration.ofMillis(1));
    }

    private void expectCall(String token, HttpMethod httpMethod, String path, Map<String, ?> body) {
        mockRestServiceServer.expect(requestTo("https://discord.test/channels/500/messages" + path))
            .andExpect(method(httpMethod))
            .andExpect(header("Authorization", "Bot " + token))
            .andExpect(content().json(JsonUtils.write(body), JsonCompareMode.STRICT))
            .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    }

    private void expectMark(String token, String messageId, String text) {
        expectCall(
            token, HttpMethod.PATCH, "/" + messageId,
            Map.of("allowed_mentions", Map.of("parse", List.of()), "components", List.of(), "content", text));
    }

    private void expectNote(String text) {
        expectCall(
            BOT_TOKEN, HttpMethod.POST, "",
            Map.of(
                "allowed_mentions", Map.of("parse", List.of()), "content", text, "message_reference",
                Map.of("fail_if_not_exists", false, "message_id", "43")));
    }

    private void givenOutcome(JobResumeOutcome jobResumeOutcome) {
        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(jobResumeOutcome);
    }

    private Result handle(DiscordTypedMessage discordTypedMessage) {
        return discordTypedAnswerHandler.handle(DISCORD_BOT, discordTypedMessage);
    }

    private static DiscordTypedMessage message(
        @Nullable String repliedMessageId, boolean repliesToBot, boolean channel) {

        return new DiscordTypedMessage(
            CHANNEL_ID, "43", "7", "Ana", "Graz", repliedMessageId, repliesToBot, channel);
    }

    private static OpenQuestion question(long id, @Nullable String messageId) {
        Instant now = Instant.now();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("discord");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId(CHANNEL_ID);
        openQuestion.setExpiresAt(now.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(5);
        openQuestion.setMessageId(messageId);
        openQuestion.setPersonId("7");
        openQuestion.setResumeId("resume-" + id);

        ReflectionTestUtils.setField(openQuestion, "createdDate", now);

        return openQuestion;
    }
}
