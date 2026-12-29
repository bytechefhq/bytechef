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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler.Result;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.stubbing.Answer;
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
@ExtendWith(ObjectMapperSetupExtension.class)
class SlackTypedAnswerHandlerTest {

    private static final String ANSWER_ID = "1700000002.000200";
    private static final String BOT_TOKEN = "xoxb-token";
    private static final String CHANNEL = "C1";
    private static final String MORE_THAN_ONE_TEXT =
        "There is more than one open question here. Please use the button under the question.";
    private static final String QUESTION_ID = "1700000001.000100";
    private static final String QUEUED_TEXT =
        "Another step of this run is waiting first. Please answer again later.";
    private static final Responder RESPONDER = Responder.slack("U1", "<@U1>", Set.of(10L));
    private static final String RESUME_ID = "signed-resume-token";
    private static final String SIGNING_SECRET = "test-signing-secret";
    private static final String THREAD_ID = "1700000000.000000";

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final InMemoryOpenQuestionService openQuestionService = spy(new InMemoryOpenQuestionService());

    private MockRestServiceServer mockRestServiceServer;
    private SlackTypedAnswerHandler slackTypedAnswerHandler;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();
        slackTypedAnswerHandler = new SlackTypedAnswerHandler(
            approvalResolutionLookup, connectionService, jobResumeFacade, openQuestionService,
            restClientBuilder.build());

        givenConnections(connection(10, SIGNING_SECRET));
    }

    @ParameterizedTest
    @MethodSource("otherPayloads")
    void testAnotherPayloadPassesOnWithoutALookup(String rawBody) throws Exception {
        openQuestionService.add(threadQuestion(1));

        assertThat(handle(rawBody)).isEqualTo(Result.PASSED_ON);

        verify(openQuestionService, never()).getConversationOpenQuestions(any(), any());
        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    @Test
    void testAMessageSharedWithTheChannelIsAnAnswer() throws Exception {
        assertAnswers(threadQuestion(1), changedEvent("subtype", "thread_broadcast"));
    }

    @ParameterizedTest
    @CsvSource({
        "R&amp;D, R&D", "&lt;b&gt;, <b>", "&amp;lt;, &lt;", "<@U2> knows, <@U2> knows",
        "<https://example.com|label>, <https://example.com|label>"
    })
    void testAReplyIsReadAsThePersonTypedIt(String text, String reply) throws Exception {
        openQuestionService.add(threadQuestion(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(JobResumeOutcome.OK);

        expectAnsweredMessage();

        assertThat(handle(body(changedEvent("text", text)))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply(RESUME_ID, reply, RESPONDER);
    }

    @Test
    void testAReplyInTheThreadOfTheQuestionIsTheAnswer() throws Exception {
        assertAnswers(threadQuestion(1), threadReply());
    }

    @Test
    void testAReplyToTheQuestionMessageIsTheAnswer() throws Exception {
        assertAnswers(question(1, null, "U1"), changedEvent("thread_ts", QUESTION_ID));
    }

    @Test
    void testADirectMessageIsTheAnswer() throws Exception {
        Map<String, Object> event = threadReply();

        event.remove("thread_ts");
        event.put("channel_type", "im");

        assertAnswers(question(1, null, "U1"), event);
    }

    @Test
    void testAQuestionWithoutAPersonLeavesTheCheckToTheRun() throws Exception {
        assertAnswers(question(1, THREAD_ID, null), threadReply());
    }

    @Test
    void testAReplyOfAnotherPersonPassesOn() throws Exception {
        openQuestionService.add(threadQuestion(1));

        assertPassesOnUntouched(changedEvent("user", "U2"));
    }

    @Test
    void testAMessageOutsideTheThreadPassesOn() throws Exception {
        openQuestionService.add(threadQuestion(1));

        Map<String, Object> event = threadReply();

        event.remove("thread_ts");

        assertPassesOnUntouched(event);
        assertPassesOnUntouched(changedEvent("thread_ts", "1690000000.000000"));
        assertPassesOnUntouched(changedEvent("thread_ts", QUESTION_ID));
    }

    @Test
    void testAMessageInAnotherConversationPassesOn() throws Exception {
        openQuestionService.add(threadQuestion(1));

        assertPassesOnUntouched(changedEvent("channel", "C2"));
    }

    @ParameterizedTest
    @CsvSource({
        "1700000000.000900, 1700000001.000100", "1700000001.000100, 1700000001.000100",
        "999999999.000100, 1700000001.000100", "later, 1700000001.000100", "1700000002.000200, question"
    })
    void testAMessageThatIsNotLaterThanTheQuestionPassesOn(String messageId, String questionMessageId)
        throws Exception {

        OpenQuestion openQuestion = threadQuestion(1);

        openQuestion.setMessageId(questionMessageId);

        openQuestionService.add(openQuestion);

        Map<String, Object> threadEvent = changedEvent("ts", messageId);

        assertPassesOnUntouched(threadEvent);

        Map<String, Object> directEvent = new HashMap<>(threadEvent);

        directEvent.remove("thread_ts");
        directEvent.put("channel_type", "im");

        assertPassesOnUntouched(directEvent);
    }

    @Test
    void testALaterMessageWithMoreDigitsIsTheAnswer() throws Exception {
        OpenQuestion openQuestion = threadQuestion(1);

        openQuestion.setMessageId("999999999.000100");

        openQuestionService.add(openQuestion);

        givenOutcome(JobResumeOutcome.OK);

        expectSlackCall(
            "chat.update",
            Map.of(
                "blocks", List.of(), "channel", CHANNEL, "text", "Answered by <@U1>", "ts", "999999999.000100"));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, ANSWER_ID);
    }

    @Test
    void testAnOlderMessageDoesNotCountAQuestionAskedAfterIt() throws Exception {
        OpenQuestion laterOpenQuestion = threadQuestion(2);

        laterOpenQuestion.setMessageId("1700000003.000300");

        openQuestionService.add(laterOpenQuestion);

        assertAnswers(threadQuestion(1), threadReply());

        assertRow(2, false, null);
    }

    @Test
    void testARepeatOfTheAnswerIsAnsweredWhileALaterQuestionIsOpen() throws Exception {
        OpenQuestion laterOpenQuestion = threadQuestion(2);

        laterOpenQuestion.setMessageId("1700000003.000300");

        openQuestionService.add(closed(threadQuestion(1), ANSWER_ID));
        openQuestionService.add(laterOpenQuestion);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        assertUntouched();
    }

    @Test
    void testARepeatOfTheAnswerIsAnsweredAfterTheQuestionExpired() throws Exception {
        openQuestionService.add(expired(closed(threadQuestion(1), ANSWER_ID)));

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        assertUntouched();
    }

    @Test
    void testARepeatOfAClaimedAnswerStartsNoRunAfterTheQuestionExpired() throws Exception {
        openQuestionService.add(expired(claimed(threadQuestion(1), ANSWER_ID)));

        givenOutcome(JobResumeOutcome.GONE);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        assertRow(1, false, ANSWER_ID);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, 1, 2
    })
    void testAReplyWhileTheQuestionIsBeingSentIsTriedAgain(int retryNumber) throws Exception {
        openQuestionService.add(beingSent(question(1, "1700000000.000001", "U1")));

        assertThat(handle(body(changedEvent("thread_ts", "1700000000.000001")), SIGNING_SECRET, retryNumber))
            .isEqualTo(Result.RETRY);

        assertUntouched();
    }

    @Test
    void testAThreadReplyWhileAQuestionOutsideAThreadIsBeingSentIsTriedAgain() throws Exception {
        openQuestionService.add(beingSent(question(1, null, "U1")));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);
        assertThat(handle(body(withoutField("thread_ts")))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testADirectMessageWhileTheQuestionIsBeingSentIsTriedAgain() throws Exception {
        openQuestionService.add(beingSent(question(1, null, "U1")));

        Map<String, Object> event = withoutField("thread_ts");

        event.put("channel_type", "im");

        assertThat(handle(body(event))).isEqualTo(Result.RETRY);

        assertUntouched();
    }

    @Test
    void testAReplyWhileTheQuestionIsBeingSentPassesOnAtTheLastRepeat() throws Exception {
        openQuestionService.add(beingSent(threadQuestion(1)));

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 3)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyIsTakenOnceTheQuestionIsConfirmed() throws Exception {
        openQuestionService.add(beingSent(threadQuestion(1)));

        expectAnsweredMessage();

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);

        openQuestionService.confirmSent(1, QUESTION_ID);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, ANSWER_ID);

        verify(jobResumeFacade).resumeJobWithReply(any(), any(), any());

        mockRestServiceServer.verify();
    }

    @Test
    void testAReplyWrittenBeforeTheConfirmedQuestionStartsARun() throws Exception {
        openQuestionService.add(beingSent(threadQuestion(1)));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);

        openQuestionService.confirmSent(1, "1700000003.000100");

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAnyoneIsTriedAgainWhileAQuestionForAListIsBeingSent() throws Exception {
        openQuestionService.add(beingSent(question(1, THREAD_ID, null)));

        assertThat(handle(body(changedEvent("user", "U2")))).isEqualTo(Result.RETRY);

        assertUntouched();
    }

    @Test
    void testAFailedQueueLookupKeepsTheQuestionOpen() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.INVALID_ID);

        when(approvalResolutionLookup.checkQueued(RESUME_ID)).thenThrow(new IllegalStateException("unavailable"));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);

        assertRow(1, false, ANSWER_ID);
    }

    @Test
    void testAQuestionThatWasNeverConfirmedDoesNotHoldBackMessages() throws Exception {
        OpenQuestion openQuestion = beingSent(threadQuestion(1));

        setCreatedDate(openQuestion, Duration.ofSeconds(61));

        openQuestionService.add(openQuestion);

        assertPassesOnUntouched(threadReply());
    }

    @Test
    void testAReplyOfAnotherPersonPassesOnWhileTheQuestionIsBeingSent() throws Exception {
        openQuestionService.add(beingSent(threadQuestion(1)));

        assertPassesOnUntouched(changedEvent("user", "U2"));
    }

    @Test
    void testAWronglySignedReplyPassesOnWhileTheQuestionIsBeingSent() throws Exception {
        openQuestionService.add(beingSent(threadQuestion(1)));

        assertThat(handle(body(threadReply()), "wrong-secret", 0)).isEqualTo(Result.PASSED_ON);
    }

    @Test
    void testAnExpiredQuestionPassesOn() throws Exception {
        openQuestionService.add(expired(threadQuestion(1)));

        assertPassesOnUntouched(threadReply());
    }

    @Test
    void testAnExpiredQuestionThatAnotherMessageClaimedPassesOn() throws Exception {
        openQuestionService.add(expired(claimed(threadQuestion(1), "1700000001.500000")));

        assertPassesOnUntouched(threadReply());
    }

    @Test
    void testAnExpiredQuestionThatAnotherMessageClaimedDoesNotHoldBackTheNextAnswer() throws Exception {
        openQuestionService.add(expired(claimed(threadQuestion(2), "1700000001.500000")));

        assertAnswers(threadQuestion(1), threadReply());
    }

    @Test
    void testAConversationWithoutAQuestionPassesOnWithoutReadingConnections() throws Exception {
        assertPassesOnUntouched(threadReply());

        verifyNoInteractions(connectionService);
    }

    @Test
    void testASignatureOfAnotherConnectionPassesOn() throws Exception {
        givenConnections(connection(66, "other-secret"), connection(10, SIGNING_SECRET));

        openQuestionService.add(threadQuestion(1));

        assertThat(handle(body(threadReply()), "other-secret", 0)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAnUnsignedOrWronglySignedOrOldEventPassesOn() throws Exception {
        openQuestionService.add(threadQuestion(1));

        String rawBody = body(threadReply());
        String now = timestamp(Duration.ZERO);
        String old = timestamp(Duration.ofSeconds(400));

        assertThat(slackTypedAnswerHandler.handle(rawBody, now, null, 0)).isEqualTo(Result.PASSED_ON);
        assertThat(slackTypedAnswerHandler.handle(rawBody, now, "v0=abc", 0)).isEqualTo(Result.PASSED_ON);
        assertThat(slackTypedAnswerHandler.handle(rawBody, null, sign(now, rawBody, SIGNING_SECRET), 0))
            .isEqualTo(Result.PASSED_ON);
        assertThat(slackTypedAnswerHandler.handle(rawBody, old, sign(old, rawBody, SIGNING_SECRET), 0))
            .isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAWronglySignedRepeatOfAnAnswerPassesOn() throws Exception {
        openQuestionService.add(closed(threadQuestion(1), ANSWER_ID));

        assertThat(handle(body(threadReply()), "wrong-secret", 0)).isEqualTo(Result.PASSED_ON);
    }

    @Test
    void testAQuestionOfADeletedConnectionDoesNotHoldBackMessages() throws Exception {
        givenConnections(connection(66, SIGNING_SECRET));

        openQuestionService.add(threadQuestion(1));

        assertPassesOnUntouched(threadReply());
    }

    @Test
    void testTwoOpenQuestionsAreNotAnswered() throws Exception {
        openQuestionService.add(threadQuestion(1));
        openQuestionService.add(threadQuestion(2));

        expectNote(MORE_THAN_ONE_TEXT);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testTwoOpenQuestionsInADirectMessageAreExplainedOutsideAThread() throws Exception {
        openQuestionService.add(question(1, null, "U1"));
        openQuestionService.add(question(2, null, "U1"));

        expectSlackCall("chat.postMessage", Map.of("channel", CHANNEL, "text", MORE_THAN_ONE_TEXT));

        Map<String, Object> event = threadReply();

        event.remove("thread_ts");
        event.put("channel_type", "im");

        assertThat(handle(body(event))).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testAQuestionAnsweredByAnotherMessagePassesOn() throws Exception {
        openQuestionService.add(threadQuestion(1));
        openQuestionService.claim(1, "1700000002.000999");

        assertThat(handle(body(threadReply()))).isEqualTo(Result.PASSED_ON);

        verifyNoInteractions(jobResumeFacade);
        assertRow(1, false, "1700000002.000999");
    }

    @Test
    void testNotYetSuspendedAsksSlackToSendTheMessageAgain() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 2)).isEqualTo(Result.RETRY);

        assertRow(1, false, null);
    }

    @Test
    void testNotYetSuspendedPassesOnAtTheLastRepeat() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 3)).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    @Test
    void testNotYetSuspendedPassesOnForAnOldQuestion() throws Exception {
        OpenQuestion openQuestion = threadQuestion(1);

        setCreatedDate(openQuestion, Duration.ofMinutes(11));

        openQuestionService.add(openQuestion);

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    @Test
    void testNotYetSuspendedIsTriedAgainForAQuestionOfNineMinutes() throws Exception {
        OpenQuestion openQuestion = threadQuestion(1);

        setCreatedDate(openQuestion, Duration.ofMinutes(9));

        openQuestionService.add(openQuestion);

        givenOutcome(JobResumeOutcome.NOT_YET_SUSPENDED);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);
    }

    @Test
    void testAQueuedQuestionStaysOpenAndIsExplained() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.INVALID_ID);

        when(approvalResolutionLookup.checkQueued(RESUME_ID)).thenReturn(true);

        expectNote(QUEUED_TEXT);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testAPersonWhoMayNotAnswerPassesOn() throws Exception {
        openQuestionService.add(question(1, THREAD_ID, null));

        givenOutcome(JobResumeOutcome.NOT_ALLOWED);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.PASSED_ON);

        assertRow(1, false, null);
    }

    @ParameterizedTest
    @EnumSource(
        value = JobResumeOutcome.class,
        names = {
            "GONE", "INVALID_ID", "JOB_FAILED", "REVIEWER_REQUIRED", "STREAMING_NOT_ALLOWED"
        })
    void testAClosedQuestionPassesOnAndIsClosed(JobResumeOutcome jobResumeOutcome) throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(jobResumeOutcome);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.PASSED_ON);

        assertRow(1, true, null);
    }

    @ParameterizedTest
    @EnumSource(
        value = JobResumeOutcome.class,
        names = {
            "GONE", "INVALID_ID", "JOB_FAILED", "REVIEWER_REQUIRED", "STREAMING_NOT_ALLOWED"
        })
    void testAClosedQuestionThatThisMessageClaimedIsAnswered(JobResumeOutcome jobResumeOutcome) throws Exception {
        openQuestionService.add(threadQuestion(1));
        openQuestionService.claim(1, ANSWER_ID);

        givenOutcome(jobResumeOutcome);

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        assertRow(1, false, ANSWER_ID);

        verify(openQuestionService, never()).close(anyLong(), any());
        verify(openQuestionService, never()).release(anyLong(), any());
    }

    @Test
    void testAFailedResumeKeepsTheClaim() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenFailure(new IllegalStateException("connection reset"));

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 2)).isEqualTo(Result.RETRY);

        assertRow(1, false, ANSWER_ID);
    }

    @Test
    void testAFailedResumeReleasesTheClaimAtTheLastRepeat() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenFailure(new ApprovalInputException(List.of("Answer at least one question")));

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 3)).isEqualTo(Result.RETRY);

        assertRow(1, false, null);
    }

    @Test
    void testAnAnswerThatGotLostAfterTheResumeStartsNoRun() throws Exception {
        openQuestionService.add(threadQuestion(1));

        when(jobResumeFacade.resumeJobWithReply(RESUME_ID, "Graz", RESPONDER))
            .thenThrow(new IllegalStateException("read timed out"))
            .thenReturn(JobResumeOutcome.GONE);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);
        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);
    }

    @Test
    void testAFailedClaimIsTriedAgain() throws Exception {
        openQuestionService.add(threadQuestion(1));

        doThrow(new IllegalStateException("database unavailable")).when(openQuestionService)
            .claim(1, ANSWER_ID);

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAFailedLookupIsTriedAgain() throws Exception {
        givenFailedLookup();

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);
        assertThat(Result.RETRY.getStatus()).isEqualTo(503);
    }

    @Test
    void testAFailedLookupDoesNotLoseTheMessageAtTheLastRepeat() throws Exception {
        givenFailedLookup();

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 3)).isEqualTo(Result.PASSED_ON);
    }

    @Test
    void testAFailedLookupForAWronglySignedEventPassesOn() throws Exception {
        givenFailedLookup();

        assertThat(handle(body(threadReply()), "wrong-secret", 0)).isEqualTo(Result.PASSED_ON);
    }

    @Test
    void testAFailedConnectionLookupIsTriedAgain() throws Exception {
        openQuestionService.add(threadQuestion(1));

        when(connectionService.getConnections(eq("slack"), anyInt(), any()))
            .thenThrow(new IllegalStateException("database unavailable"));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);
        assertThat(handle(body(threadReply()), SIGNING_SECRET, 3)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAFailedCloseAfterTheResumeIsStillAnswered() throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.OK);

        doThrow(new IllegalStateException("database unavailable")).when(openQuestionService)
            .close(1, ANSWER_ID);

        expectAnsweredMessage();

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, ANSWER_ID);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testAFailedSlackCallAfterTheResumeIsLoggedWithoutSecrets(CapturedOutput capturedOutput) throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo("https://slack.com/api/chat.update"))
            .andRespond(withServerError());

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, ANSWER_ID);

        assertThat(capturedOutput.getAll()).contains("chat.update")
            .doesNotContain(RESUME_ID, BOT_TOKEN, SIGNING_SECRET, "Graz");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testARefusedSlackCallIsLogged(CapturedOutput capturedOutput) throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenOutcome(JobResumeOutcome.OK);

        mockRestServiceServer.expect(requestTo("https://slack.com/api/chat.update"))
            .andRespond(withSuccess("{\"ok\":false,\"error\":\"message_not_found\"}", MediaType.APPLICATION_JSON));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.ANSWERED);

        assertThat(capturedOutput.getAll()).contains("message_not_found");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testAFailureThatNamesTheRowIsLoggedWithoutIt(CapturedOutput capturedOutput) throws Exception {
        openQuestionService.add(threadQuestion(1));

        givenFailure(new IllegalStateException("Failing row contains (" + RESUME_ID + ")"));

        assertThat(handle(body(threadReply()))).isEqualTo(Result.RETRY);

        assertThat(capturedOutput.getAll()).contains("IllegalStateException")
            .doesNotContain(RESUME_ID);
    }

    @Test
    void testARepeatedAnswerResumesOnce() throws Exception {
        assertAnswers(threadQuestion(1), threadReply());

        assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testParallelRepeatsAreBothAnswered(boolean firstDeliveryResumes) throws Exception {
        CountDownLatch firstEnteredLatch = new CountDownLatch(1);
        CountDownLatch repeatFinishedLatch = new CountDownLatch(1);
        AtomicInteger callCounter = new AtomicInteger();

        openQuestionService.add(threadQuestion(1));

        expectAnsweredMessage();

        givenOutcome(invocation -> {
            boolean firstDelivery = callCounter.getAndIncrement() == 0;

            if (firstDelivery) {
                firstEnteredLatch.countDown();

                await(repeatFinishedLatch);
            }

            return firstDelivery == firstDeliveryResumes ? JobResumeOutcome.OK : JobResumeOutcome.GONE;
        });

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<Result> firstFuture = executorService.submit(() -> handle(body(threadReply())));

            try {
                await(firstEnteredLatch);

                assertThat(handle(body(threadReply()), SIGNING_SECRET, 1)).isEqualTo(Result.ANSWERED);
            } finally {
                repeatFinishedLatch.countDown();
            }

            assertThat(firstFuture.get(10, TimeUnit.SECONDS)).isEqualTo(Result.ANSWERED);
        }

        assertThat(callCounter).hasValue(2);

        assertRow(1, true, ANSWER_ID);

        mockRestServiceServer.verify();
    }

    @Test
    void testAParallelRepeatThatCameTooEarlyKeepsTheAnswerId() throws Exception {
        CountDownLatch firstEnteredLatch = new CountDownLatch(1);
        CountDownLatch firstFinishedLatch = new CountDownLatch(1);
        CountDownLatch repeatEnteredLatch = new CountDownLatch(1);
        AtomicInteger callCounter = new AtomicInteger();

        openQuestionService.add(threadQuestion(1));

        expectAnsweredMessage();

        givenOutcome(invocation -> {
            if (callCounter.getAndIncrement() == 0) {
                firstEnteredLatch.countDown();

                await(repeatEnteredLatch);

                return JobResumeOutcome.OK;
            }

            repeatEnteredLatch.countDown();

            await(firstFinishedLatch);

            return JobResumeOutcome.NOT_YET_SUSPENDED;
        });

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Result> firstFuture = executorService.submit(() -> handle(body(threadReply())));

            await(firstEnteredLatch);

            Future<Result> repeatFuture = executorService.submit(
                () -> handle(body(threadReply()), SIGNING_SECRET, 1));

            try {
                assertThat(firstFuture.get(10, TimeUnit.SECONDS)).isEqualTo(Result.ANSWERED);
            } finally {
                firstFinishedLatch.countDown();
            }

            assertThat(repeatFuture.get(10, TimeUnit.SECONDS)).isEqualTo(Result.RETRY);
        }

        verify(openQuestionService).release(1, ANSWER_ID);

        assertRow(1, true, ANSWER_ID);
        assertThat(handle(body(threadReply()), SIGNING_SECRET, 2)).isEqualTo(Result.ANSWERED);
    }

    static Stream<String> otherPayloads() {
        return Stream.of(
            "not json",
            "[]",
            "{}",
            JsonUtils.write(Map.of("type", "url_verification", "challenge", "abc")),
            JsonUtils.write(Map.of("type", "url_verification", "event", threadReply())),
            JsonUtils.write(Map.of("type", "event_callback")),
            body(changedEvent("type", "app_mention")),
            body(changedEvent("bot_id", "B1")),
            body(changedEvent("subtype", "message_changed")),
            body(changedEvent("subtype", "file_share")),
            body(changedEvent("text", "  ")),
            body(withoutField("text")),
            body(withoutField("user")),
            body(changedEvent("user", "")),
            body(withoutField("channel")),
            body(withoutField("ts")));
    }

    private void assertAnswers(OpenQuestion openQuestion, Map<String, Object> event) throws Exception {
        openQuestionService.add(openQuestion);

        givenOutcome(JobResumeOutcome.OK);

        expectAnsweredMessage();

        assertThat(handle(body(event))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply(RESUME_ID, "Graz", RESPONDER);

        assertRow(openQuestion.getId(), true, ANSWER_ID);

        mockRestServiceServer.verify();
    }

    private void assertPassesOnUntouched(Map<String, Object> event) throws Exception {
        assertThat(handle(body(event))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    private void assertRow(long id, boolean closed, @Nullable String answerMessageId) {
        OpenQuestion openQuestion = openQuestionService.get(id);

        assertThat(openQuestion.isClosed()).isEqualTo(closed);
        assertThat(openQuestion.getAnswerMessageId()).isEqualTo(answerMessageId);
    }

    private void assertUntouched() {
        verify(openQuestionService, never()).claim(anyLong(), anyString());
        verify(openQuestionService, never()).close(anyLong(), any());
        verify(openQuestionService, never()).release(anyLong(), anyString());
        verifyNoMoreInteractions(jobResumeFacade);
    }

    private static void await(CountDownLatch countDownLatch) throws InterruptedException {
        assertThat(countDownLatch.await(10, TimeUnit.SECONDS)).isTrue();
    }

    private static String body(Map<String, Object> event) {
        return JsonUtils.write(Map.of("type", "event_callback", "event", event));
    }

    private static Map<String, Object> changedEvent(String name, Object value) {
        Map<String, Object> event = threadReply();

        event.put(name, value);

        return event;
    }

    private static OpenQuestion beingSent(OpenQuestion openQuestion) {
        openQuestion.setMessageId(null);

        return openQuestion;
    }

    private static OpenQuestion claimed(OpenQuestion openQuestion, String answerMessageId) {
        ReflectionTestUtils.setField(openQuestion, "answerMessageId", answerMessageId);

        return openQuestion;
    }

    private static OpenQuestion closed(OpenQuestion openQuestion, @Nullable String answerMessageId) {
        ReflectionTestUtils.setField(openQuestion, "answerMessageId", answerMessageId);
        ReflectionTestUtils.setField(openQuestion, "closed", true);

        return openQuestion;
    }

    private static Connection connection(long id, String signingSecret) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setParameters(Map.of("access_token", BOT_TOKEN, "signingSecret", signingSecret));

        return connection;
    }

    private void expectAnsweredMessage() {
        expectSlackCall(
            "chat.update",
            Map.of("blocks", List.of(), "channel", CHANNEL, "text", "Answered by <@U1>", "ts", QUESTION_ID));
    }

    private void expectNote(String text) {
        expectSlackCall("chat.postMessage", Map.of("channel", CHANNEL, "text", text, "thread_ts", THREAD_ID));
    }

    private void expectSlackCall(String slackMethod, Map<String, Object> body) {
        mockRestServiceServer.expect(requestTo("https://slack.com/api/" + slackMethod))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer " + BOT_TOKEN))
            .andExpect(content().json(JsonUtils.write(body), JsonCompareMode.STRICT))
            .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));
    }

    private static OpenQuestion expired(OpenQuestion openQuestion) {
        Instant now = Instant.now();

        openQuestion.setExpiresAt(now.minusSeconds(1));

        return openQuestion;
    }

    private void givenConnections(Connection... connections) {
        when(connectionService.getConnections("slack", 1, PlatformType.AUTOMATION)).thenReturn(List.of(connections));
        when(connectionService.getConnections("slack", 1, PlatformType.EMBEDDED)).thenReturn(List.of());
    }

    private void givenFailedLookup() {
        doThrow(new IllegalStateException("database unavailable")).when(openQuestionService)
            .getConversationOpenQuestions("slack", CHANNEL);
    }

    private void givenFailure(RuntimeException runtimeException) {
        when(jobResumeFacade.resumeJobWithReply(RESUME_ID, "Graz", RESPONDER)).thenThrow(runtimeException);
    }

    private void givenOutcome(Answer<JobResumeOutcome> answer) {
        when(jobResumeFacade.resumeJobWithReply(RESUME_ID, "Graz", RESPONDER)).thenAnswer(answer);
    }

    private void givenOutcome(JobResumeOutcome jobResumeOutcome) {
        when(jobResumeFacade.resumeJobWithReply(RESUME_ID, "Graz", RESPONDER)).thenReturn(jobResumeOutcome);
    }

    private Result handle(String rawBody) throws Exception {
        return handle(rawBody, SIGNING_SECRET, 0);
    }

    private Result handle(String rawBody, String signingSecret, int retryNumber) throws Exception {
        String timestamp = timestamp(Duration.ZERO);

        return slackTypedAnswerHandler.handle(
            rawBody, timestamp, sign(timestamp, rawBody, signingSecret), retryNumber);
    }

    private static OpenQuestion question(long id, @Nullable String threadId, @Nullable String personId) {
        Instant now = Instant.now();
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("slack");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId(CHANNEL);
        openQuestion.setExpiresAt(now.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(42);
        openQuestion.setMessageId(QUESTION_ID);
        openQuestion.setPersonId(personId);
        openQuestion.setResumeId(RESUME_ID);
        openQuestion.setThreadId(threadId);

        setCreatedDate(openQuestion, Duration.ZERO);

        return openQuestion;
    }

    private static void setCreatedDate(OpenQuestion openQuestion, Duration age) {
        Instant now = Instant.now();

        ReflectionTestUtils.setField(openQuestion, "createdDate", now.minus(age));
    }

    private static String sign(String timestamp, String rawBody, String signingSecret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        String baseString = "v0:" + timestamp + ":" + rawBody;
        HexFormat hexFormat = HexFormat.of();

        return "v0=" + hexFormat.formatHex(mac.doFinal(baseString.getBytes(StandardCharsets.UTF_8)));
    }

    private static OpenQuestion threadQuestion(long id) {
        return question(id, THREAD_ID, "U1");
    }

    private static Map<String, Object> threadReply() {
        Map<String, Object> event = new HashMap<>();

        event.put("channel", CHANNEL);
        event.put("channel_type", "channel");
        event.put("text", "Graz");
        event.put("thread_ts", THREAD_ID);
        event.put("ts", ANSWER_ID);
        event.put("type", "message");
        event.put("user", "U1");

        return event;
    }

    private static String timestamp(Duration age) {
        Instant now = Instant.now();
        Instant instant = now.minus(age);

        return String.valueOf(instant.getEpochSecond());
    }

    private static Map<String, Object> withoutField(String name) {
        Map<String, Object> event = threadReply();

        event.remove(name);

        return event;
    }

    static class InMemoryOpenQuestionService implements OpenQuestionService {

        private final List<OpenQuestion> openQuestions = new ArrayList<>();

        synchronized void add(OpenQuestion openQuestion) {
            openQuestions.add(openQuestion);
        }

        synchronized OpenQuestion get(long id) {
            return openQuestions.stream()
                .filter(openQuestion -> openQuestion.getId() == id)
                .findFirst()
                .orElseThrow();
        }

        @Override
        public OpenQuestion create(OpenQuestion openQuestion) {
            throw new UnsupportedOperationException();
        }

        @Override
        public synchronized List<OpenQuestion> getConversationOpenQuestions(
            String componentName, String conversationId) {

            return openQuestions.stream()
                .filter(openQuestion -> componentName.equals(openQuestion.getComponentName()))
                .filter(openQuestion -> conversationId.equals(openQuestion.getConversationId()))
                .filter(InMemoryOpenQuestionService::isFound)
                .map(InMemoryOpenQuestionService::copy)
                .toList();
        }

        @Override
        public List<OpenQuestion> getJobOpenQuestions(long jobId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public synchronized ClaimResult claim(long id, String answerMessageId) {
            OpenQuestion openQuestion = get(id);

            if (answerMessageId.equals(openQuestion.getAnswerMessageId())) {
                return ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE;
            }

            if (openQuestion.isClosed() || openQuestion.getAnswerMessageId() != null) {
                return ClaimResult.REFUSED;
            }

            ReflectionTestUtils.setField(openQuestion, "answerMessageId", answerMessageId);

            return ClaimResult.CLAIMED;
        }

        @Override
        public synchronized void release(long id, String answerMessageId) {
            OpenQuestion openQuestion = get(id);

            if (!openQuestion.isClosed() && Objects.equals(openQuestion.getAnswerMessageId(), answerMessageId)) {
                ReflectionTestUtils.setField(openQuestion, "answerMessageId", null);
            }
        }

        @Override
        public synchronized void close(long id, @Nullable String answerMessageId) {
            OpenQuestion openQuestion = get(id);

            if (answerMessageId != null || !openQuestion.isClosed()) {
                closed(openQuestion, answerMessageId);
            }
        }

        @Override
        public void closeKeepingAnswerMessage(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public synchronized void confirmSent(long id, String messageId) {
            OpenQuestion openQuestion = get(id);

            openQuestion.setMessageId(messageId);
        }

        @Override
        public void delete(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void closeJobOpenQuestions(long jobId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deleteExpiredBefore(Instant instant) {
            throw new UnsupportedOperationException();
        }

        private static OpenQuestion copy(OpenQuestion openQuestion) {
            return JsonUtils.read(JsonUtils.write(openQuestion), OpenQuestion.class);
        }

        private static boolean isFound(OpenQuestion openQuestion) {
            Instant expiresAt = openQuestion.getExpiresAt();

            return openQuestion.getAnswerMessageId() != null ||
                !openQuestion.isClosed() && expiresAt.isAfter(Instant.now());
        }
    }
}
