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
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
class WhatsAppTypedAnswerHandlerTest {

    private static final String ACCESS_TOKEN = "graph-access-token";
    private static final String APP_SECRET = "app-secret";
    private static final String BUSINESS_NUMBER = "15559999";
    private static final String MORE_THAN_ONE_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String PERSON_NUMBER = "15550001";
    private static final String PHONE_NUMBER_ID = "1234";
    private static final String PERSON_USER_ID = "US.13491208655302741918";
    private static final String QUEUED_TEXT = "Another step of this run is waiting first. Please answer again later.";
    private static final Responder RESPONDER = Responder.whatsApp(PERSON_NUMBER, "Jane", Set.of(10L));

    private final ApprovalResolutionLookup approvalResolutionLookup = mock(ApprovalResolutionLookup.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final Instant createdDate = Instant.now()
        .truncatedTo(ChronoUnit.SECONDS)
        .minusSeconds(20)
        .plusMillis(400);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final InMemoryOpenQuestionService openQuestionService = spy(new InMemoryOpenQuestionService());

    private MockRestServiceServer mockRestServiceServer;
    private RestClient restClient;
    private WhatsAppTypedAnswerHandler whatsAppTypedAnswerHandler;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();

        mockRestServiceServer = MockRestServiceServer.bindTo(restClientBuilder)
            .build();
        restClient = restClientBuilder.build();
        whatsAppTypedAnswerHandler = createHandler(Duration.ZERO);

        when(connectionService.fetchConnection(10))
            .thenReturn(Optional.of(connection(10, APP_SECRET, PHONE_NUMBER_ID)));
        when(connectionService.fetchConnection(11)).thenReturn(Optional.of(connection(11, APP_SECRET, "5678")));
    }

    @ParameterizedTest
    @MethodSource("otherPayloads")
    void testAnotherPayloadPassesOnWithoutALookup(String rawBody) {
        openQuestionService.add(question(1));

        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, sign(rawBody, APP_SECRET))).isEqualTo(Result.PASSED_ON);

        verify(openQuestionService, never()).getConversationOpenQuestions(any(), any());
        verifyNoInteractions(connectionService, jobResumeFacade);
    }

    @Test
    void testAMessageIsTheAnswer() {
        assertAnswers(message());

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "Graz", RESPONDER);
    }

    @Test
    void testAMessageWithoutAPhoneNumberIsTheAnswer() {
        openQuestionService.add(question(1, PERSON_USER_ID));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(hiddenNumberMessage())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");

        verify(jobResumeFacade).resumeJobWithReply(
            "resume-1", "Graz", Responder.whatsApp(PERSON_USER_ID, "Jane", Set.of(10L)));
    }

    @Test
    void testAMessageWithBothIdsAnswersTheQuestionOfEither() {
        openQuestionService.add(question(1, PERSON_USER_ID));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(changed("from_user_id", PERSON_USER_ID))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");

        openQuestionService.add(question(2));

        Map<String, Object> message = changed("from_user_id", PERSON_USER_ID);

        message.put("id", "wamid.next");

        assertThat(handle(message)).isEqualTo(Result.ANSWERED);

        assertRow(2, true, "wamid.next");
    }

    @Test
    void testAMessageOfAnotherPersonWithoutAPhoneNumberPassesOn() {
        openQuestionService.add(question(1, PERSON_USER_ID));

        Map<String, Object> message = hiddenNumberMessage();

        message.put("from_user_id", "US.2");

        assertThat(handle(message)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyOfAPersonWithoutAPhoneNumberToTheirOwnMessageIsTheAnswer() {
        openQuestionService.add(question(1, PERSON_USER_ID));

        givenOutcome(JobResumeOutcome.OK);

        Map<String, Object> message = hiddenNumberMessage();

        message.put("context", Map.of("id", "wamid.own"));

        assertThat(handle(message)).isEqualTo(Result.ANSWERED);
    }

    @Test
    void testAReplyOfAPersonWithoutAPhoneNumberToAnotherMessageOfTheBusinessPassesOn() {
        openQuestionService.add(question(1, PERSON_USER_ID));

        Map<String, Object> message = hiddenNumberMessage();

        message.put("context", Map.of("from", BUSINESS_NUMBER, "id", "wamid.other"));

        assertThat(handle(message)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTheNoteToAPersonWithoutAPhoneNumberGoesToTheirUserId() {
        openQuestionService.add(question(1, PERSON_USER_ID));
        openQuestionService.add(question(2, PERSON_USER_ID));

        expectNote("recipient", PERSON_USER_ID, MORE_THAN_ONE_TEXT);

        assertThat(handle(hiddenNumberMessage())).isEqualTo(Result.ANSWERED);

        mockRestServiceServer.verify();
    }

    @Test
    void testAForwardedMessageIsTheAnswer() {
        assertAnswers(changed("context", Map.of("forwarded", true)));
    }

    @Test
    void testAReplyToAMessageOfThePersonIsTheAnswer() {
        assertAnswers(quote("wamid.own", PERSON_NUMBER));
    }

    @ParameterizedTest
    @CsvSource({
        "'Graz \uD83D\uDE00 \u010Da\u010Dak'", "'a/b \"c\" \\ d'"
    })
    void testTheSignatureCoversTheBodyAsItWasSent(String text) {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(changed("text", Map.of("body", text)))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply("resume-1", text, RESPONDER);
    }

    @Test
    void testAnEscapedBodyIsVerifiedBeforeItIsParsed() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        String rawBody = payload(changed("text", Map.of("body", "MARK"))).replace(
            "MARK", "\\ud83d\\ude00 a\\/b \\u010d");

        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, sign(rawBody, APP_SECRET))).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade).resumeJobWithReply("resume-1", "\uD83D\uDE00 a/b \u010D", RESPONDER);
    }

    @Test
    void testAMessageWithAWrongOrMissingSignaturePassesOn() {
        openQuestionService.add(question(1));

        String rawBody = payload(message());

        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, null)).isEqualTo(Result.PASSED_ON);
        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, "")).isEqualTo(Result.PASSED_ON);
        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, sign(rawBody, "wrong"))).isEqualTo(Result.PASSED_ON);
        assertThat(whatsAppTypedAnswerHandler.handle(rawBody + " ", sign(rawBody, APP_SECRET)))
            .isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAConnectionWithoutAnAppSecretPassesOn() {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.of(connection(10, "", PHONE_NUMBER_ID)));

        openQuestionService.add(question(1));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTwoNumbersOfOneAppAnswerOnlyTheirOwnQuestion() {
        OpenQuestion otherOpenQuestion = question(2);

        otherOpenQuestion.setConnectionId(11);

        openQuestionService.add(question(1));
        openQuestionService.add(otherOpenQuestion);

        givenOutcome(JobResumeOutcome.OK);

        String rawBody = payload(message(), "5678");

        assertThat(whatsAppTypedAnswerHandler.handle(rawBody, sign(rawBody, APP_SECRET))).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);
        assertRow(2, true, "wamid.answer");

        verify(jobResumeFacade).resumeJobWithReply(
            "resume-2", "Graz", Responder.whatsApp(PERSON_NUMBER, "Jane", Set.of(11L)));
    }

    @ParameterizedTest
    @CsvSource({
        "-1, PASSED_ON", "0, PASSED_ON", "1, ANSWERED"
    })
    void testOnlyAMessageOfALaterSecondIsTheAnswer(long seconds, Result result) {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(changed("timestamp", timestamp(seconds)))).isEqualTo(result);

        assertRow(1, result == Result.ANSWERED, result == Result.ANSWERED ? "wamid.answer" : null);
    }

    @Test
    void testAMessageJustBeforeTheQuestionIsLoggedWithoutItsContent(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        handle(changed("timestamp", timestamp(-60)));

        assertThat(capturedOutput.getAll()).doesNotContain("the clock of the server is ahead");

        handle(changed("timestamp", timestamp(-5)));

        assertThat(capturedOutput.getAll()).contains("open question 1 of job 5", "the clock of the server is ahead")
            .doesNotContain("Graz", PERSON_NUMBER, "resume-1", APP_SECRET);
    }

    @Test
    void testAReplyToTheQuestionNeedsNoLaterTime() {
        Map<String, Object> message = quote("wamid.1", BUSINESS_NUMBER);

        message.put("timestamp", timestamp(-15));

        assertAnswers(message);
    }

    @Test
    void testAReplyToAnotherMessageOfTheBusinessPassesOn() {
        openQuestionService.add(question(1));

        assertThat(handle(quote("wamid.other", BUSINESS_NUMBER))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyNarrowsTwoQuestionsToOne() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(quote("wamid.1", BUSINESS_NUMBER))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");
        assertRow(2, false, null);
    }

    @Test
    void testAReplyDoesNotWaitForAnotherQuestionThatIsBeingSent() {
        openQuestionService.add(question(1));
        openQuestionService.add(beingSent(question(2)));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(quote("wamid.1", BUSINESS_NUMBER))).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");
        assertRow(2, false, null);
    }

    @Test
    void testAQuestionThatWasNeverConfirmedPassesOn() {
        OpenQuestion openQuestion = beingSent(question(1));

        ReflectionTestUtils.setField(openQuestion, "createdDate", createdDate.minusSeconds(120));

        openQuestionService.add(openQuestion);

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAReplyToAnAnsweredQuestionDoesNotAnswerAnotherOne() {
        OpenQuestion answeredOpenQuestion = question(2);

        ReflectionTestUtils.setField(answeredOpenQuestion, "answerMessageId", "wamid.earlier");
        ReflectionTestUtils.setField(answeredOpenQuestion, "closed", true);

        openQuestionService.add(question(1));
        openQuestionService.add(answeredOpenQuestion);

        assertThat(handle(quote("wamid.2", BUSINESS_NUMBER))).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testTwoQuestionsWithoutAReplyGetANote() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        expectNote(MORE_THAN_ONE_TEXT);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertUntouched();

        mockRestServiceServer.verify();
    }

    @Test
    void testAQuestionBehindAnotherStepGetsANoteAndStaysOpen() {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.INVALID_ID);
        when(approvalResolutionLookup.checkQueued("resume-1")).thenReturn(true);
        expectNote(QUEUED_TEXT);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, false, null);

        mockRestServiceServer.verify();
    }

    @Test
    void testAFailedNoteIsLoggedWithoutTheTokenAndTheNumber(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        mockRestServiceServer.expect(requestTo("https://graph.facebook.com/v25.0/1234/messages"))
            .andRespond(withServerError());

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);
        assertThat(capturedOutput.getAll()).contains("Could not reply in WhatsApp with the connection 10")
            .doesNotContain(ACCESS_TOKEN, PERSON_NUMBER, "Graz");
    }

    @Test
    void testARepeatOfTheAnswerIsAnsweredWithoutAnotherResume() {
        OpenQuestion openQuestion = question(1);

        ReflectionTestUtils.setField(openQuestion, "answerMessageId", "wamid.answer");
        ReflectionTestUtils.setField(openQuestion, "closed", true);

        openQuestionService.add(openQuestion);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAQuestionForAnotherPersonPassesOn() {
        OpenQuestion openQuestion = question(1);

        openQuestion.setPersonId("15550002");

        openQuestionService.add(openQuestion);

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAMessageWaitsForAQuestionThatIsBeingSent() {
        whatsAppTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(beingSent(question(1)));

        when(openQuestionService.getConversationOpenQuestions("whatsApp", PERSON_NUMBER)).thenCallRealMethod()
            .thenAnswer(invocation -> {
                openQuestionService.confirmSent(1, "wamid.1");

                return invocation.callRealMethod();
            });
        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");
    }

    @Test
    void testAReplyToAMessageOfTheBusinessWaitsForAQuestionThatIsBeingSent() {
        openQuestionService.add(beingSent(question(1)));

        Map<String, Object> businessQuote = quote("wamid.1", BUSINESS_NUMBER);
        Map<String, Object> earlierMessage = changed("timestamp", timestamp(0));

        businessQuote.put("timestamp", timestamp(0));

        assertThat(handle(businessQuote)).isEqualTo(Result.RETRY);
        assertThat(handle(earlierMessage)).isEqualTo(Result.PASSED_ON);

        assertUntouched();
    }

    @Test
    void testAStepThatIsSuspendedWithinTheWaitIsAnsweredInOneCall() {
        whatsAppTypedAnswerHandler = createHandler(Duration.ofSeconds(10));

        openQuestionService.add(question(1));

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenReturn(JobResumeOutcome.NOT_YET_SUSPENDED, JobResumeOutcome.OK);

        assertThat(handle(message())).isEqualTo(Result.ANSWERED);

        verify(jobResumeFacade, times(2)).resumeJobWithReply(any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({
        "500, RETRY, wamid.answer", "700, ANSWERED,"
    })
    void testAFailedResumeIsResentForTenMinutes(
        long age, Result result, String answerMessageId, CapturedOutput capturedOutput) {

        Instant now = Instant.now();
        OpenQuestion openQuestion = question(1);

        ReflectionTestUtils.setField(openQuestion, "createdDate", now.minusSeconds(age + 10));

        openQuestionService.add(openQuestion);

        when(jobResumeFacade.resumeJobWithReply(any(), any(), any()))
            .thenThrow(new IllegalStateException("Graz of " + PERSON_NUMBER));

        assertThat(handle(changed("timestamp", String.valueOf(now.getEpochSecond() - age)))).isEqualTo(result);
        assertThat(capturedOutput.getAll()).contains("open question 1")
            .doesNotContain("Graz", PERSON_NUMBER, "resume-1", APP_SECRET);

        assertRow(1, false, answerMessageId);
    }

    @Test
    void testAFailedLookupPassesOn(CapturedOutput capturedOutput) {
        doThrow(new IllegalStateException("password=secret")).when(openQuestionService)
            .getConversationOpenQuestions(any(), any());

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("Could not look up the open questions of a WhatsApp chat")
            .doesNotContain("password=secret", PERSON_NUMBER, "Graz");
    }

    @Test
    void testAConnectionOfSeveralQuestionsIsLookedUpOnce() {
        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(quote("wamid.1", BUSINESS_NUMBER))).isEqualTo(Result.ANSWERED);

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAMissingConnectionOfSeveralQuestionsIsLookedUpOnce(CapturedOutput capturedOutput) {
        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        openQuestionService.add(question(1));
        openQuestionService.add(question(2));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains(
            "cannot answer the open question 1 of job 5", "cannot answer the open question 2 of job 5");

        verify(connectionService, times(1)).fetchConnection(10);
    }

    @Test
    void testAFailedConnectionLookupPassesOn(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(connectionService.fetchConnection(10)).thenThrow(new IllegalStateException("password=secret"));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).doesNotContain("password=secret");

        assertUntouched();
    }

    @Test
    void testAQuestionWhoseConnectionHasAnotherSecretPassesOnWithAWarning(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(connectionService.fetchConnection(10))
            .thenReturn(Optional.of(connection(10, "rotated-secret", PHONE_NUMBER_ID)));

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).containsOnlyOnce("cannot answer the open question 1 of job 5")
            .doesNotContain("rotated-secret", PERSON_NUMBER, "Graz");

        assertUntouched();
    }

    @Test
    void testAQuestionFromAnotherNumberPassesOnWithoutAWarning(CapturedOutput capturedOutput) {
        OpenQuestion openQuestion = question(1);

        openQuestion.setConnectionId(11);

        openQuestionService.add(openQuestion);

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).doesNotContain("cannot answer the open question");

        assertUntouched();
    }

    @Test
    void testAQuestionOfADeletedConnectionPassesOn(CapturedOutput capturedOutput) {
        openQuestionService.add(question(1));

        when(connectionService.fetchConnection(10)).thenReturn(Optional.empty());

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);
        assertThat(capturedOutput.getAll()).contains("cannot answer the open question 1 of job 5");

        assertUntouched();
    }

    @ParameterizedTest
    @EnumSource(value = JobResumeOutcome.class, names = {
        "GONE", "NOT_ALLOWED"
    })
    void testAnAnswerThatTheRunDoesNotTakePassesOn(JobResumeOutcome jobResumeOutcome) {
        openQuestionService.add(question(1));

        givenOutcome(jobResumeOutcome);

        assertThat(handle(message())).isEqualTo(Result.PASSED_ON);

        assertRow(1, jobResumeOutcome == JobResumeOutcome.GONE, null);
    }

    private static Stream<String> otherPayloads() {
        Map<String, Object> captionedImage = changed("type", "image");

        captionedImage.remove("text");
        captionedImage.put("image", Map.of("caption", "Graz", "id", "media-1"));

        Map<String, Object> reaction = changed("type", "reaction");

        reaction.remove("text");
        reaction.put("reaction", Map.of("emoji", "+", "message_id", "wamid.1"));

        Map<String, Object> buttonReply = changed("type", "interactive");

        buttonReply.remove("text");
        buttonReply.put(
            "interactive", Map.of("type", "button_reply", "button_reply", Map.of("id", "x", "title", "Graz")));

        Map<String, Object> metadata = Map.of("phone_number_id", PHONE_NUMBER_ID);

        return Stream.of(
            "", "no json", "[]", "{}", "{\"entry\":7}",
            payloadOf(List.of(Map.of("metadata", metadata, "statuses", List.of(Map.of("status", "read"))))),
            payloadOf(List.of(Map.of("metadata", metadata, "messages", List.of(message(), message())))),
            payloadOf(
                List.of(
                    Map.of("metadata", metadata, "messages", List.of(message())),
                    Map.of("metadata", metadata, "messages", List.of(message())))),
            JsonUtils.write(
                Map.of(
                    "entry",
                    List.of(
                        Map.of("changes", List.of(Map.of("value", valueOf(message())))),
                        Map.of("changes", List.of(Map.of("value", valueOf(message()))))))),
            payloadOf(List.of(Map.of("messages", List.of(message())))), payload(captionedImage), payload(reaction),
            payload(buttonReply), payload(changed("text", Map.of("body", " "))), payload(changed("group_id", "g-1")),
            payload(changed("from", "")), payload(changed("id", "")), payload(changed("timestamp", "today")));
    }

    private void assertAnswers(Map<String, Object> message) {
        openQuestionService.add(question(1));

        givenOutcome(JobResumeOutcome.OK);

        assertThat(handle(message)).isEqualTo(Result.ANSWERED);

        assertRow(1, true, "wamid.answer");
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

    private static Connection connection(long id, String appSecret, String phoneNumberId) {
        Connection connection = new Connection();

        connection.setComponentName("whatsApp");
        connection.setId(id);
        connection.setParameters(
            Map.of("appSecret", appSecret, "phoneNumberId", phoneNumberId, "systemUserAccessToken", ACCESS_TOKEN));
        connection.setType(PlatformType.AUTOMATION);

        return connection;
    }

    private WhatsAppTypedAnswerHandler createHandler(Duration waitTime) {
        return new WhatsAppTypedAnswerHandler(
            connectionService, openQuestionService,
            new TypedAnswerResolver(approvalResolutionLookup, jobResumeFacade, openQuestionService), restClient,
            waitTime, Duration.ofMillis(1));
    }

    private void expectNote(String text) {
        expectNote("to", PERSON_NUMBER, text);
    }

    private void expectNote(String recipientField, String recipient, String text) {
        mockRestServiceServer.expect(requestTo("https://graph.facebook.com/v25.0/1234/messages"))
            .andExpect(header("Authorization", "Bearer " + ACCESS_TOKEN))
            .andExpect(
                content().json(
                    JsonUtils.write(
                        Map.of(
                            "messaging_product", "whatsapp", "recipient_type", "individual", recipientField,
                            recipient, "type", "text", "text", Map.of("body", text))),
                    JsonCompareMode.STRICT))
            .andRespond(withSuccess());
    }

    private void givenOutcome(JobResumeOutcome jobResumeOutcome) {
        when(jobResumeFacade.resumeJobWithReply(any(), any(), any())).thenReturn(jobResumeOutcome);
    }

    private Result handle(Map<String, Object> message) {
        String rawBody = payload(message);

        return whatsAppTypedAnswerHandler.handle(rawBody, sign(rawBody, APP_SECRET));
    }

    private static Map<String, Object> hiddenNumberMessage() {
        Map<String, Object> message = changed("from_user_id", PERSON_USER_ID);

        message.remove("from");

        return message;
    }

    private static Map<String, Object> message() {
        Instant now = Instant.now();

        return new HashMap<>(
            Map.of(
                "from", PERSON_NUMBER, "id", "wamid.answer", "text", Map.of("body", "Graz"), "timestamp",
                String.valueOf(now.getEpochSecond()), "type", "text"));
    }

    private static String payload(Map<String, Object> message) {
        return payload(message, PHONE_NUMBER_ID);
    }

    private static String payload(Map<String, Object> message, String phoneNumberId) {
        return payloadOf(
            List.of(
                Map.of(
                    "contacts", List.of(Map.of("profile", Map.of("name", "Jane"), "wa_id", PERSON_NUMBER)),
                    "messages", List.of(message), "metadata", Map.of("phone_number_id", phoneNumberId))));
    }

    private static String payloadOf(List<Map<String, Object>> values) {
        List<Map<String, Object>> changes = values.stream()
            .map(value -> Map.<String, Object>of("field", "messages", "value", value))
            .toList();

        return JsonUtils.write(Map.of("entry", List.of(Map.of("changes", changes))));
    }

    private OpenQuestion question(long id) {
        return question(id, PERSON_NUMBER);
    }

    private OpenQuestion question(long id, String senderId) {
        OpenQuestion openQuestion = new OpenQuestion();

        openQuestion.setComponentName("whatsApp");
        openQuestion.setConnectionId(10);
        openQuestion.setConversationId(senderId);
        openQuestion.setExpiresAt(createdDate.plusSeconds(3600));
        openQuestion.setId(id);
        openQuestion.setJobId(5);
        openQuestion.setMessageId("wamid." + id);
        openQuestion.setPersonId(senderId);
        openQuestion.setResumeId("resume-" + id);

        ReflectionTestUtils.setField(openQuestion, "createdDate", createdDate);

        return openQuestion;
    }

    private static Map<String, Object> quote(String messageId, String from) {
        return changed("context", Map.of("from", from, "id", messageId));
    }

    private static String sign(String rawBody, String appSecret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

            HexFormat hexFormat = HexFormat.of();

            return "sha256=" + hexFormat.formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException generalSecurityException) {
            throw new IllegalStateException(generalSecurityException);
        }
    }

    private String timestamp(long seconds) {
        return String.valueOf(createdDate.getEpochSecond() + seconds);
    }

    private static Map<String, Object> valueOf(Map<String, Object> message) {
        return Map.of("metadata", Map.of("phone_number_id", PHONE_NUMBER_ID), "messages", List.of(message));
    }
}
