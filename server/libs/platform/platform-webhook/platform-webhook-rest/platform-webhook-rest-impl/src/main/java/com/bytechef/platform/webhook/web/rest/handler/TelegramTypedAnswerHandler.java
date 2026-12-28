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
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Messenger;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Note;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.TypedAnswer;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class TelegramTypedAnswerHandler {

    private static final String COMPONENT_NAME = "telegram";
    private static final Duration MAX_RESEND_AGE = Duration.ofSeconds(60);
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(TelegramTypedAnswerHandler.class);

    private final ConnectionService connectionService;
    private final OpenQuestionService openQuestionService;
    private final Duration pauseTime;
    private final TelegramBotClient telegramBotClient;
    private final TypedAnswerResolver typedAnswerResolver;
    private final Duration waitTime;

    @SuppressFBWarnings("EI")
    public TelegramTypedAnswerHandler(
        ConnectionService connectionService, OpenQuestionService openQuestionService,
        TypedAnswerResolver typedAnswerResolver, RestClient restClient, Duration waitTime, Duration pauseTime) {

        this.connectionService = connectionService;
        this.openQuestionService = openQuestionService;
        this.pauseTime = pauseTime;
        this.telegramBotClient = new TelegramBotClient(restClient);
        this.typedAnswerResolver = typedAnswerResolver;
        this.waitTime = waitTime;
    }

    public Result handle(String rawBody, @Nullable String secretTokenHeader) {
        TypedMessage typedMessage = parseTypedMessage(rawBody);

        if (typedMessage == null) {
            return Result.PASSED_ON;
        }

        Instant startedAt = Instant.now();

        Instant waitUntil = startedAt.plus(waitTime);

        AtomicReference<OpenQuestion> failedOpenQuestionReference = new AtomicReference<>();

        Result result = resolve(typedMessage, secretTokenHeader, false, failedOpenQuestionReference);

        if (result == null) {
            return Result.PASSED_ON;
        }

        while (result == Result.RETRY && waitUntil.isAfter(Instant.now())) {
            if (!pause()) {
                return Result.RETRY;
            }

            result = Objects.requireNonNullElse(
                resolve(typedMessage, secretTokenHeader, false, failedOpenQuestionReference), Result.RETRY);
        }

        if (result != Result.RETRY || !typedMessage.isOlderThan(MAX_RESEND_AGE)) {
            return result;
        }

        result = resolve(typedMessage, secretTokenHeader, true, failedOpenQuestionReference);

        if (result != null) {
            return result == Result.RETRY ? Result.ANSWERED : result;
        }

        OpenQuestion failedOpenQuestion = failedOpenQuestionReference.get();

        if (failedOpenQuestion == null) {
            return Result.PASSED_ON;
        }

        log.warn(
            "This was the last attempt, so the open question {} of job {} did not get the message typed in Telegram",
            failedOpenQuestion.getId(), failedOpenQuestion.getJobId());

        release(failedOpenQuestion, typedMessage);

        return Result.ANSWERED;
    }

    private @Nullable Connection fetchVerifiedConnection(
        OpenQuestion openQuestion, @Nullable String secretTokenHeader) {

        Optional<Connection> connectionOptional = connectionService.fetchConnection(openQuestion.getConnectionId());

        return connectionOptional
            .filter(connection -> TelegramRequestVerifier.isSentToTrigger(connection, secretTokenHeader))
            .orElse(null);
    }

    private static @Nullable Map<String, ?> fetchMap(Map<String, ?> map, String key) {
        return asMap(map.get(key));
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, ?> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, ?>) map : null;
    }

    private static boolean isCommand(Map<String, ?> message) {
        return message.get("entities") instanceof List<?> entities && entities.stream()
            .anyMatch(
                entityObject -> entityObject instanceof Map<?, ?> entity &&
                    Objects.equals(entity.get("type"), "bot_command") &&
                    entity.get("offset") instanceof Number offset && offset.intValue() == 0);
    }

    private static @Nullable TypedMessage parseTypedMessage(String rawBody) {
        Map<String, ?> update;

        try {
            update = JsonUtils.readMap(rawBody);
        } catch (Exception exception) {
            return null;
        }

        Map<String, ?> message = update == null ? null : fetchMap(update, "message");

        if (message == null || message.get("sender_chat") != null || isCommand(message)) {
            return null;
        }

        Map<String, ?> chat = fetchMap(message, "chat");
        Map<String, ?> from = fetchMap(message, "from");

        if (chat == null || from == null || Objects.equals(from.get("is_bot"), true) ||
            !(chat.get("id") instanceof Number chatId) || !(from.get("id") instanceof Number userId) ||
            !(message.get("message_id") instanceof Number messageId) ||
            !(message.get("date") instanceof Number date) ||
            !(message.get("text") instanceof String text) || text.isBlank()) {

            return null;
        }

        Map<String, ?> repliedMessage = fetchMap(message, "reply_to_message");

        Map<String, ?> repliedFrom = repliedMessage == null ? null : fetchMap(repliedMessage, "from");
        Long repliedMessageId = repliedMessage != null && repliedMessage.get("message_id") instanceof Number number
            ? number.longValue() : null;

        return new TypedMessage(
            String.valueOf(chatId), Instant.ofEpochSecond(date.longValue()), messageId.longValue(),
            Objects.equals(chat.get("type"), "private"), repliedMessageId,
            repliedFrom != null && Objects.equals(repliedFrom.get("is_bot"), true),
            TelegramBotClient.getResponderName(from), text, String.valueOf(userId));
    }

    private boolean pause() {
        try {
            Thread.sleep(pauseTime);

            return true;
        } catch (InterruptedException interruptedException) {
            Thread thread = Thread.currentThread();

            thread.interrupt();

            return false;
        }
    }

    private void release(OpenQuestion openQuestion, TypedMessage typedMessage) {
        try {
            openQuestionService.release(openQuestion.getId(), String.valueOf(typedMessage.messageId()));
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Could not release the open question {} of job {}: {}", openQuestion.getId(), openQuestion.getJobId(),
                exceptionClass.getName());
        }
    }

    private @Nullable Result resolve(
        TypedMessage typedMessage, @Nullable String secretTokenHeader, boolean lastAttempt,
        AtomicReference<OpenQuestion> failedOpenQuestionReference) {

        List<OpenQuestion> openQuestions;
        Map<Long, Connection> verifiedConnections = new HashMap<>();

        try {
            openQuestions = openQuestionService.getConversationOpenQuestions(
                COMPONENT_NAME, typedMessage.conversationId());

            for (OpenQuestion openQuestion : openQuestions) {
                Connection connection = fetchVerifiedConnection(openQuestion, secretTokenHeader);

                if (connection != null) {
                    verifiedConnections.put(openQuestion.getConnectionId(), connection);
                }
            }
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn("Could not look up the open questions of a Telegram chat: {}", exceptionClass.getName());

            return null;
        }

        List<OpenQuestion> verifiedOpenQuestions = openQuestions.stream()
            .filter(openQuestion -> verifiedConnections.containsKey(openQuestion.getConnectionId()))
            .toList();

        List<OpenQuestion> repliedOpenQuestions = verifiedOpenQuestions.stream()
            .filter(typedMessage::repliesTo)
            .toList();

        return typedAnswerResolver.resolve(
            new TypedAnswer(
                COMPONENT_NAME, typedMessage.conversationId(), String.valueOf(typedMessage.messageId()),
                typedMessage.text(), typedMessage.userId(), lastAttempt),
            repliedOpenQuestions.isEmpty() ? verifiedOpenQuestions : repliedOpenQuestions,
            new TelegramMessenger(failedOpenQuestionReference, typedMessage, verifiedConnections));
    }

    private final class TelegramMessenger implements Messenger {

        private final AtomicReference<OpenQuestion> failedOpenQuestionReference;
        private final TypedMessage typedMessage;
        private final Map<Long, Connection> verifiedConnections;

        private TelegramMessenger(
            AtomicReference<OpenQuestion> failedOpenQuestionReference, TypedMessage typedMessage,
            Map<Long, Connection> verifiedConnections) {

            this.failedOpenQuestionReference = failedOpenQuestionReference;
            this.typedMessage = typedMessage;
            this.verifiedConnections = verifiedConnections;
        }

        @Override
        public boolean isAskedBefore(OpenQuestion openQuestion) {
            String questionMessageId = openQuestion.getMessageId();

            if (questionMessageId == null) {
                return false;
            }

            try {
                return typedMessage.messageId() > Long.parseLong(questionMessageId);
            } catch (NumberFormatException numberFormatException) {
                return false;
            }
        }

        @Override
        public boolean isAskedInPlace(OpenQuestion openQuestion) {
            return typedMessage.repliesTo(openQuestion) ||
                typedMessage.privateChat() && !typedMessage.repliesToBot();
        }

        @Override
        public boolean isBeingSentInPlace(OpenQuestion openQuestion) {
            return typedMessage.privateChat() || typedMessage.repliesToBot();
        }

        @Override
        public void markAnswered(OpenQuestion openQuestion) {
            String responderName = typedMessage.userName();

            telegramBotClient.call(
                getConnection(openQuestion), "editMessageText",
                Map.of(
                    "chat_id", typedMessage.conversationId(), "link_preview_options", Map.of("is_disabled", true),
                    "message_id", Long.parseLong(openQuestion.getMessageId()), "text",
                    responderName == null ? "Answered." : "Answered by " + responderName + "."));
        }

        @Override
        public void onResumeFailed(OpenQuestion openQuestion) {
            failedOpenQuestionReference.set(openQuestion);
        }

        @Override
        public void postNote(OpenQuestion openQuestion, Note note) {
            String text = switch (note) {
                case MORE_THAN_ONE_QUESTION -> MORE_THAN_ONE_QUESTION_TEXT;
                case WAITING_FOR_ANOTHER_STEP -> WAITING_FOR_ANOTHER_STEP_TEXT;
            };

            telegramBotClient.call(
                getConnection(openQuestion), "sendMessage",
                Map.of(
                    "chat_id", typedMessage.conversationId(), "reply_parameters",
                    Map.of("message_id", typedMessage.messageId()), "text", text));
        }

        @Override
        public Responder toResponder(OpenQuestion openQuestion) {
            return Responder.telegram(
                typedMessage.userId(), typedMessage.userName(), Set.of(openQuestion.getConnectionId()));
        }

        private Connection getConnection(OpenQuestion openQuestion) {
            return verifiedConnections.get(openQuestion.getConnectionId());
        }
    }

    private record TypedMessage(
        String conversationId, Instant date, long messageId, boolean privateChat, @Nullable Long repliedMessageId,
        boolean repliesToBot, @Nullable String userName, String text, String userId) {

        private boolean isOlderThan(Duration age) {
            Instant now = Instant.now();

            return date.isBefore(now.minus(age));
        }

        private boolean repliesTo(OpenQuestion openQuestion) {
            return repliedMessageId != null &&
                Objects.equals(openQuestion.getMessageId(), String.valueOf(repliedMessageId));
        }
    }
}
