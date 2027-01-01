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
import com.bytechef.platform.webhook.web.rest.handler.SlackRequestVerifier.Verification;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Messenger;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Note;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.TypedAnswer;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class SlackTypedAnswerHandler {

    private static final String AUTH_TEST = "auth.test";
    private static final String COMPONENT_NAME = "slack";
    private static final String DIRECT_MESSAGE = "im";
    private static final int LAST_RETRY_NUMBER = 3;
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Please use the button under the question.";
    private static final String POST_MESSAGE = "chat.postMessage";
    private static final String SLACK_API_URL = "https://slack.com/api/";
    private static final String THREAD_BROADCAST = "thread_broadcast";
    private static final String UPDATE_MESSAGE = "chat.update";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(SlackTypedAnswerHandler.class);

    private final OpenQuestionService openQuestionService;
    private final RestClient restClient;
    private final SlackRequestVerifier slackRequestVerifier;
    private final TypedAnswerResolver typedAnswerResolver;

    @SuppressFBWarnings("EI")
    public SlackTypedAnswerHandler(
        ApprovalResolutionLookup approvalResolutionLookup, ConnectionService connectionService,
        JobResumeFacade jobResumeFacade, OpenQuestionService openQuestionService, RestClient restClient) {

        this.openQuestionService = openQuestionService;
        this.restClient = restClient;
        this.slackRequestVerifier = new SlackRequestVerifier(connectionService);
        this.typedAnswerResolver = new TypedAnswerResolver(
            approvalResolutionLookup, jobResumeFacade, openQuestionService);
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

        String text = unescape(removeBotMention(typedMessage, verifiedOpenQuestions, verifiedConnections));

        if (text.isBlank()) {
            return Result.PASSED_ON;
        }

        return typedAnswerResolver.resolve(
            new TypedAnswer(
                COMPONENT_NAME, typedMessage.conversationId(), typedMessage.messageId(),
                text, typedMessage.userId(), retryNumber >= LAST_RETRY_NUMBER),
            verifiedOpenQuestions, new SlackMessenger(typedMessage, verifiedConnections));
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

    private @Nullable String fetchBotUserId(Connection connection) {
        String botToken = SlackRequestVerifier.fetchBotToken(connection);

        if (botToken == null) {
            return null;
        }

        try {
            Map<String, ?> response = asMap(
                restClient.post()
                    .uri(SLACK_API_URL + AUTH_TEST)
                    .header("Authorization", "Bearer " + botToken)
                    .retrieve()
                    .body(Map.class));

            if (response != null && Boolean.TRUE.equals(response.get("ok"))) {
                return fetchText(response, "user_id");
            }

            log.warn(
                "Slack refused {} for connection {}: {}", AUTH_TEST, connection.getId(),
                response == null ? "with an empty body" : response.get("error"));
        } catch (Exception exception) {
            log.warn(
                "Could not call Slack {} for connection {}: {}", AUTH_TEST, connection.getId(),
                getClassName(exception));
        }

        return null;
    }

    private static @Nullable String fetchText(Map<String, ?> map, String name) {
        return map.get(name) instanceof String text && !text.isBlank() ? text : null;
    }

    private static String getClassName(Exception exception) {
        Class<? extends Exception> exceptionClass = exception.getClass();

        return exceptionClass.getName();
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

    private static boolean isBeingSentInPlace(OpenQuestion openQuestion, TypedMessage typedMessage) {
        if (typedMessage.directMessage()) {
            return true;
        }

        String threadId = openQuestion.getThreadId();

        return threadId == null ? typedMessage.threadId() != null : threadId.equals(typedMessage.threadId());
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

    private String removeBotMention(
        TypedMessage typedMessage, List<OpenQuestion> openQuestions, Map<Long, Connection> connections) {

        String text = typedMessage.text();

        if (!text.contains("<@")) {
            return text;
        }

        return openQuestions.stream()
            .filter(openQuestion -> isAskedInPlace(openQuestion, typedMessage))
            .findFirst()
            .map(openQuestion -> fetchBotUserId(connections.get(openQuestion.getConnectionId())))
            .map(botUserId -> text.replaceAll("<@" + Pattern.quote(botUserId) + "(\\|[^>]*)?>", ""))
            .map(String::strip)
            .orElse(text);
    }

    private static Result toFailedLookupResult(int retryNumber) {
        return retryNumber >= LAST_RETRY_NUMBER ? Result.PASSED_ON : Result.RETRY;
    }

    private static String unescape(String text) {
        String unescapedText = text.replace("&lt;", "<");

        unescapedText = unescapedText.replace("&gt;", ">");

        return unescapedText.replace("&amp;", "&");
    }

    private record TypedMessage(
        String conversationId, boolean directMessage, String messageId, String text, @Nullable String threadId,
        String userId) {

        private String mention() {
            return "<@" + userId + ">";
        }
    }

    private final class SlackMessenger implements Messenger {

        private final TypedMessage typedMessage;
        private final Map<Long, Connection> verifiedConnections;

        private SlackMessenger(TypedMessage typedMessage, Map<Long, Connection> verifiedConnections) {
            this.typedMessage = typedMessage;
            this.verifiedConnections = verifiedConnections;
        }

        @Override
        public boolean isAskedBefore(OpenQuestion openQuestion) {
            return SlackTypedAnswerHandler.isAskedBefore(openQuestion, typedMessage);
        }

        @Override
        public boolean isAskedInPlace(OpenQuestion openQuestion) {
            return SlackTypedAnswerHandler.isAskedInPlace(openQuestion, typedMessage);
        }

        @Override
        public boolean isBeingSentInPlace(OpenQuestion openQuestion) {
            return SlackTypedAnswerHandler.isBeingSentInPlace(openQuestion, typedMessage);
        }

        @Override
        public void markAnswered(OpenQuestion openQuestion) {
            SlackTypedAnswerHandler.this.markAnswered(openQuestion, getConnection(openQuestion), typedMessage);
        }

        @Override
        public void postNote(OpenQuestion openQuestion, Note note) {
            String text = switch (note) {
                case MORE_THAN_ONE_QUESTION -> MORE_THAN_ONE_QUESTION_TEXT;
                case WAITING_FOR_ANOTHER_STEP -> WAITING_FOR_ANOTHER_STEP_TEXT;
            };

            SlackTypedAnswerHandler.this.postNote(openQuestion, getConnection(openQuestion), typedMessage, text);
        }

        @Override
        public Responder toResponder(OpenQuestion openQuestion) {
            return Responder.slack(
                typedMessage.userId(), typedMessage.mention(), Set.of(openQuestion.getConnectionId()));
        }

        private Connection getConnection(OpenQuestion openQuestion) {
            return verifiedConnections.get(openQuestion.getConnectionId());
        }
    }
}
