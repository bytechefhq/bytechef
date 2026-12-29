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

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.openquestion.service.OpenQuestionService.ClaimResult;
import com.bytechef.platform.webhook.web.rest.handler.SlackRequestVerifier.Verification;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class SlackTypedAnswerHandler {

    private static final String COMPONENT_NAME = "slack";
    private static final String DIRECT_MESSAGE = "im";
    private static final int LAST_RETRY_NUMBER = 3;
    private static final Duration MAX_SENDING_TIME = Duration.ofMinutes(1);
    private static final Duration MAX_SUSPEND_WAIT = Duration.ofMinutes(10);
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Please use the button under the question.";
    private static final String POST_MESSAGE = "chat.postMessage";
    private static final String SLACK_API_URL = "https://slack.com/api/";
    private static final String THREAD_BROADCAST = "thread_broadcast";
    private static final String UPDATE_MESSAGE = "chat.update";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(SlackTypedAnswerHandler.class);

    private final ApprovalResolutionLookup approvalResolutionLookup;
    private final JobResumeFacade jobResumeFacade;
    private final OpenQuestionService openQuestionService;
    private final RestClient restClient;
    private final SlackRequestVerifier slackRequestVerifier;

    @SuppressFBWarnings("EI")
    public SlackTypedAnswerHandler(
        ApprovalResolutionLookup approvalResolutionLookup, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, OpenQuestionService openQuestionService, RestClient restClient) {

        this.approvalResolutionLookup = approvalResolutionLookup;
        this.jobResumeFacade = jobResumeFacade;
        this.openQuestionService = openQuestionService;
        this.restClient = restClient;
        this.slackRequestVerifier = new SlackRequestVerifier(connectionService);
    }

    public Result handle(
        String rawBody, @Nullable String timestamp, @Nullable String signature, int retryNumber) {

        if (signature == null || !SlackRequestVerifier.isTimestampFresh(timestamp)) {
            return Result.PASSED_ON;
        }

        TypedMessage typedMessage = parseTypedMessage(rawBody);

        if (typedMessage == null) {
            return Result.PASSED_ON;
        }

        List<OpenQuestion> openQuestions;

        try {
            openQuestions = openQuestionService.getConversationOpenQuestions(
                COMPONENT_NAME, typedMessage.conversationId());
        } catch (Exception exception) {
            log.warn("Could not look up the open questions of the Slack conversation {}: {}",
                typedMessage.conversationId(),
                getClassName(exception));

            Verification verification = slackRequestVerifier.verify(rawBody, timestamp, signature);

            List<Connection> verifiedConnections = verification.connections();

            return verifiedConnections.isEmpty() && !verification.enumerationFailed()
                ? Result.PASSED_ON : toFailedLookupResult(retryNumber);
        }

        if (openQuestions.isEmpty()) {
            return Result.PASSED_ON;
        }

        Verification verification = slackRequestVerifier.verify(rawBody, timestamp, signature);

        Map<Long, Connection> verifiedConnections = verification.connections()
            .stream()
            .collect(Collectors.toMap(Connection::getId, Function.identity(), (first, second) -> first));

        List<OpenQuestion> verifiedOpenQuestions = openQuestions.stream()
            .filter(openQuestion -> verifiedConnections.containsKey(openQuestion.getConnectionId()))
            .toList();

        if (verifiedOpenQuestions.isEmpty()) {
            return verification.enumerationFailed() ? toFailedLookupResult(retryNumber) : Result.PASSED_ON;
        }

        if (isAnsweredBy(verifiedOpenQuestions, typedMessage)) {
            return Result.ANSWERED;
        }

        if (retryNumber < LAST_RETRY_NUMBER && isAnyBeingSent(verifiedOpenQuestions, typedMessage)) {
            return Result.RETRY;
        }

        List<OpenQuestion> askedOpenQuestions = verifiedOpenQuestions.stream()
            .filter(openQuestion -> !openQuestion.isClosed())
            .filter(openQuestion -> !isExpired(openQuestion) || isClaimedBy(openQuestion, typedMessage))
            .filter(openQuestion -> isAskedBefore(openQuestion, typedMessage))
            .filter(openQuestion -> isAskedInPlace(openQuestion, typedMessage))
            .filter(openQuestion -> isAskedPerson(openQuestion, typedMessage))
            .toList();

        if (askedOpenQuestions.isEmpty()) {
            return Result.PASSED_ON;
        }

        OpenQuestion openQuestion = askedOpenQuestions.getFirst();

        Connection connection = verifiedConnections.get(openQuestion.getConnectionId());

        if (askedOpenQuestions.size() > 1) {
            postNote(openQuestion, connection, typedMessage, MORE_THAN_ONE_QUESTION_TEXT);

            return Result.ANSWERED;
        }

        return answer(openQuestion, connection, typedMessage, retryNumber);
    }

    private Result answer(
        OpenQuestion openQuestion, Connection connection, TypedMessage typedMessage, int retryNumber) {

        ClaimResult claimResult;
        JobResumeOutcome jobResumeOutcome;
        boolean queued;

        try {
            claimResult = openQuestionService.claim(openQuestion.getId(), typedMessage.messageId());

            if (claimResult == ClaimResult.REFUSED) {
                return Result.PASSED_ON;
            }

            jobResumeOutcome = jobResumeFacade.resumeJobWithReply(
                openQuestion.getResumeId(), unescape(typedMessage.text()),
                Responder.slack(
                    typedMessage.userId(), typedMessage.mention(), Set.of(openQuestion.getConnectionId())));
            queued = jobResumeOutcome == JobResumeOutcome.INVALID_ID &&
                approvalResolutionLookup.checkQueued(openQuestion.getResumeId());
        } catch (Exception exception) {
            log.warn(
                "Could not answer the open question {} of job {} with a Slack message: {}", openQuestion.getId(),
                openQuestion.getJobId(), getClassName(exception));

            if (retryNumber >= LAST_RETRY_NUMBER) {
                log.warn(
                    "Slack does not send the message again, so the open question {} of job {} did not get this answer",
                    openQuestion.getId(), openQuestion.getJobId());

                release(openQuestion, typedMessage);
            }

            return Result.RETRY;
        }

        if (jobResumeOutcome == JobResumeOutcome.OK) {
            close(openQuestion, typedMessage.messageId());
            markAnswered(openQuestion, connection, typedMessage);

            return Result.ANSWERED;
        }

        if (jobResumeOutcome == JobResumeOutcome.NOT_YET_SUSPENDED) {
            release(openQuestion, typedMessage);

            return retryNumber >= LAST_RETRY_NUMBER || isOlderThan(openQuestion, MAX_SUSPEND_WAIT)
                ? Result.PASSED_ON : Result.RETRY;
        }

        if (jobResumeOutcome == JobResumeOutcome.NOT_ALLOWED) {
            release(openQuestion, typedMessage);

            return Result.PASSED_ON;
        }

        if (queued) {
            release(openQuestion, typedMessage);
            postNote(openQuestion, connection, typedMessage, WAITING_FOR_ANOTHER_STEP_TEXT);

            return Result.ANSWERED;
        }

        log.info(
            "A Slack message did not answer the open question {} of job {}: {}", openQuestion.getId(),
            openQuestion.getJobId(), jobResumeOutcome);

        if (claimResult == ClaimResult.ALREADY_CLAIMED_BY_THIS_MESSAGE ||
            isAnsweredByParallelDelivery(openQuestion, typedMessage)) {

            return Result.ANSWERED;
        }

        close(openQuestion, null);

        return Result.PASSED_ON;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    private void callSlack(
        OpenQuestion openQuestion, Connection connection, String slackMethod, Map<String, Object> body) {

        String botToken = SlackRequestVerifier.fetchBotToken(connection);

        if (botToken == null) {
            log.warn(
                "Could not call Slack {} for the open question {} of job {}: connection {} has no bot token",
                slackMethod, openQuestion.getId(), openQuestion.getJobId(), connection.getId());

            return;
        }

        try {
            Map<String, ?> response = restClient.post()
                .uri(SLACK_API_URL + slackMethod)
                .header("Authorization", "Bearer " + botToken)
                .body(body)
                .retrieve()
                .body(Map.class);

            if (response == null || !Boolean.TRUE.equals(response.get("ok"))) {
                log.warn(
                    "Slack refused {} for the open question {} of job {}: {}", slackMethod, openQuestion.getId(),
                    openQuestion.getJobId(),
                    response == null ? "with an empty body" : response.get("error"));
            }
        } catch (Exception exception) {
            log.warn(
                "Could not call Slack {} for the open question {} of job {}: {}", slackMethod, openQuestion.getId(),
                openQuestion.getJobId(), getClassName(exception));
        }
    }

    private void close(OpenQuestion openQuestion, @Nullable String answerMessageId) {
        try {
            openQuestionService.close(openQuestion.getId(), answerMessageId);
        } catch (Exception exception) {
            log.warn(
                "Could not close the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                getClassName(exception));
        }
    }

    private static @Nullable String fetchText(Map<String, ?> map, String name) {
        return map.get(name) instanceof String text && !text.isBlank() ? text : null;
    }

    private static String getClassName(Exception exception) {
        Class<? extends Exception> exceptionClass = exception.getClass();

        return exceptionClass.getName();
    }

    private static boolean isAnsweredBy(List<OpenQuestion> openQuestions, TypedMessage typedMessage) {
        return openQuestions.stream()
            .filter(OpenQuestion::isClosed)
            .anyMatch(openQuestion -> isClaimedBy(openQuestion, typedMessage));
    }

    private boolean isAnsweredByParallelDelivery(OpenQuestion openQuestion, TypedMessage typedMessage) {
        try {
            List<OpenQuestion> openQuestions = openQuestionService.getConversationOpenQuestions(
                COMPONENT_NAME, typedMessage.conversationId());

            return isAnsweredBy(
                openQuestions.stream()
                    .filter(curOpenQuestion -> Objects.equals(curOpenQuestion.getId(), openQuestion.getId()))
                    .toList(),
                typedMessage);
        } catch (Exception exception) {
            log.warn(
                "Could not read the open question {} of job {} again: {}", openQuestion.getId(),
                openQuestion.getJobId(), getClassName(exception));

            return false;
        }
    }

    private static boolean isAnyBeingSent(List<OpenQuestion> openQuestions, TypedMessage typedMessage) {
        return openQuestions.stream()
            .filter(openQuestion -> !openQuestion.isClosed() && openQuestion.getMessageId() == null)
            .filter(openQuestion -> !isOlderThan(openQuestion, MAX_SENDING_TIME))
            .filter(openQuestion -> isBeingSentInPlace(openQuestion, typedMessage))
            .anyMatch(openQuestion -> isAskedPerson(openQuestion, typedMessage));
    }

    private static boolean isAskedBefore(OpenQuestion openQuestion, TypedMessage typedMessage) {
        String questionMessageId = openQuestion.getMessageId();

        if (questionMessageId == null) {
            return false;
        }

        try {
            BigDecimal questionTimestamp = new BigDecimal(questionMessageId);
            BigDecimal messageTimestamp = new BigDecimal(typedMessage.messageId());

            return messageTimestamp.compareTo(questionTimestamp) > 0;
        } catch (NumberFormatException numberFormatException) {
            return false;
        }
    }

    private static boolean isAskedInPlace(OpenQuestion openQuestion, TypedMessage typedMessage) {
        if (typedMessage.directMessage()) {
            return true;
        }

        String threadId = openQuestion.getThreadId();

        if (threadId == null) {
            threadId = openQuestion.getMessageId();
        }

        return Objects.equals(threadId, typedMessage.threadId());
    }

    private static boolean isAskedPerson(OpenQuestion openQuestion, TypedMessage typedMessage) {
        String personId = openQuestion.getPersonId();

        return personId == null || personId.equals(typedMessage.userId());
    }

    private static boolean isBeingSentInPlace(OpenQuestion openQuestion, TypedMessage typedMessage) {
        if (typedMessage.directMessage()) {
            return true;
        }

        String threadId = openQuestion.getThreadId();

        return threadId == null ? typedMessage.threadId() != null : threadId.equals(typedMessage.threadId());
    }

    private static boolean isClaimedBy(OpenQuestion openQuestion, TypedMessage typedMessage) {
        return Objects.equals(openQuestion.getAnswerMessageId(), typedMessage.messageId());
    }

    private static boolean isExpired(OpenQuestion openQuestion) {
        Instant expiresAt = openQuestion.getExpiresAt();

        return !expiresAt.isAfter(Instant.now());
    }

    private static boolean isOlderThan(OpenQuestion openQuestion, Duration age) {
        Instant now = Instant.now();
        Instant createdDate = openQuestion.getCreatedDate();

        return createdDate.isBefore(now.minus(age));
    }

    private void markAnswered(OpenQuestion openQuestion, Connection connection, TypedMessage typedMessage) {
        callSlack(
            openQuestion, connection, UPDATE_MESSAGE,
            Map.of(
                "blocks", List.of(), "channel", openQuestion.getConversationId(), "text",
                "Answered by " + typedMessage.mention(), "ts", openQuestion.getMessageId()));
    }

    private static @Nullable TypedMessage parseTypedMessage(String rawBody) {
        Map<String, ?> payload;

        try {
            payload = JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return null;
        }

        if (payload == null || !Objects.equals(payload.get("type"), "event_callback")) {
            return null;
        }

        Map<String, ?> event = asMap(payload.get("event"));

        if (event == null || !Objects.equals(event.get("type"), "message") || event.get("bot_id") != null) {
            return null;
        }

        Object subtype = event.get("subtype");

        if (subtype != null && !subtype.equals(THREAD_BROADCAST)) {
            return null;
        }

        String conversationId = fetchText(event, "channel");
        String messageId = fetchText(event, "ts");
        String text = fetchText(event, "text");
        String userId = fetchText(event, "user");

        if (conversationId == null || messageId == null || text == null || userId == null) {
            return null;
        }

        return new TypedMessage(
            conversationId, Objects.equals(event.get("channel_type"), DIRECT_MESSAGE), messageId, text,
            fetchText(event, "thread_ts"), userId);
    }

    private void postNote(OpenQuestion openQuestion, Connection connection, TypedMessage typedMessage, String text) {
        Map<String, Object> body = new HashMap<>();

        body.put("channel", typedMessage.conversationId());
        body.put("text", text);

        if (typedMessage.threadId() != null) {
            body.put("thread_ts", typedMessage.threadId());
        }

        callSlack(
            openQuestion, connection, POST_MESSAGE, body);
    }

    private void release(OpenQuestion openQuestion, TypedMessage typedMessage) {
        try {
            openQuestionService.release(openQuestion.getId(), typedMessage.messageId());
        } catch (Exception exception) {
            log.warn(
                "Could not release the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                getClassName(exception));
        }
    }

    private static Result toFailedLookupResult(int retryNumber) {
        return retryNumber >= LAST_RETRY_NUMBER ? Result.PASSED_ON : Result.RETRY;
    }

    private static String unescape(String text) {
        String unescapedText = text.replace("&lt;", "<");

        unescapedText = unescapedText.replace("&gt;", ">");

        return unescapedText.replace("&amp;", "&");
    }

    public enum Result {
        ANSWERED(200, true), PASSED_ON(200, false), RETRY(503, true);

        private final boolean last;
        private final int status;

        Result(int status, boolean last) {
            this.last = last;
            this.status = status;
        }

        public int getStatus() {
            return status;
        }

        public boolean isFinal() {
            return last;
        }
    }

    private record TypedMessage(
        String conversationId, boolean directMessage, String messageId, String text, @Nullable String threadId,
        String userId) {

        private String mention() {
            return "<@" + userId + ">";
        }
    }
}
