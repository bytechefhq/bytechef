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

import com.bytechef.platform.botframework.BotFrameworkMessages;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier;
import com.bytechef.platform.botframework.BotFrameworkTokenVerifier.Valid;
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
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotTypedAnswerHandler {

    private static final String COMPONENT_NAME = "microsoftTeamsBot";
    private static final List<String> FILE_CONTENT_TYPE_PREFIXES = List.of(
        "application/vnd.microsoft.teams.file", "image/");
    private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofSeconds(30);
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Quote the question you want to answer, or answer on its card.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotTypedAnswerHandler.class);

    private final BotFrameworkTokenVerifier botFrameworkTokenVerifier;
    private final MicrosoftTeamsBotCardUpdater cardUpdater;
    private final ConnectionService connectionService;
    private final MicrosoftTeamsBotClient microsoftTeamsBotClient;
    private final Executor noteExecutor;
    private final OpenQuestionService openQuestionService;
    private final TypedAnswerResolver typedAnswerResolver;
    private final TypedAnswerRetry typedAnswerRetry;

    @SuppressFBWarnings("EI")
    public MicrosoftTeamsBotTypedAnswerHandler(
        BotFrameworkTokenVerifier botFrameworkTokenVerifier, MicrosoftTeamsBotCardUpdater cardUpdater,
        ConnectionService connectionService, MicrosoftTeamsBotClient microsoftTeamsBotClient,
        OpenQuestionService openQuestionService, TypedAnswerResolver typedAnswerResolver, Executor noteExecutor,
        Duration waitTime, Duration pauseTime) {

        this.botFrameworkTokenVerifier = botFrameworkTokenVerifier;
        this.cardUpdater = cardUpdater;
        this.connectionService = connectionService;
        this.microsoftTeamsBotClient = microsoftTeamsBotClient;
        this.noteExecutor = noteExecutor;
        this.openQuestionService = openQuestionService;
        this.typedAnswerResolver = typedAnswerResolver;
        this.typedAnswerRetry = new TypedAnswerRetry(
            "Microsoft Teams", openQuestionService, Duration.ZERO, waitTime, pauseTime);
    }

    public Result handle(String rawBody, String authorizationHeader) {
        Map<String, ?> activity = MicrosoftTeamsBotInteractivityHandler.parse(rawBody);

        TypedMessage typedMessage = activity == null ? null : parseTypedMessage(activity);

        if (typedMessage == null) {
            return Result.PASSED_ON;
        }

        if (!(botFrameworkTokenVerifier.verify(
            authorizationHeader, getString(activity, "serviceUrl"),
            getString(activity, "channelId")) instanceof Valid valid)) {

            return Result.PASSED_ON;
        }

        return typedAnswerRetry.resolve(
            typedMessage.messageId(), Instant.EPOCH,
            (lastAttempt, failedResumeConsumer) -> resolve(typedMessage, valid, lastAttempt, failedResumeConsumer));
    }

    private static Map<?, ?> getMap(Map<?, ?> map, String key) {
        return map.get(key) instanceof Map<?, ?> value ? value : Map.of();
    }

    private static @Nullable String getQuotedMessageId(Map<String, ?> activity) {
        if (activity.get("entities") instanceof List<?> entities) {
            for (Object entity : entities) {
                if (entity instanceof Map<?, ?> quote && "quotedReply".equals(quote.get("type"))) {
                    return getString(getMap(quote, "quotedReply"), "messageId");
                }
            }
        }

        return null;
    }

    private static @Nullable String getString(Map<?, ?> map, String key) {
        return map.get(key) instanceof String value && !value.isBlank() ? value : null;
    }

    private static boolean hasFile(Map<String, ?> activity) {
        if (!(activity.get("attachments") instanceof List<?> attachments)) {
            return false;
        }

        for (Object attachment : attachments) {
            if (attachment instanceof Map<?, ?> map && map.get("contentType") instanceof String contentType &&
                FILE_CONTENT_TYPE_PREFIXES.stream()
                    .anyMatch(contentType::startsWith)) {

                return true;
            }
        }

        return false;
    }

    private static boolean isJustBefore(TypedMessage typedMessage, OpenQuestion openQuestion) {
        Instant createdDate = openQuestion.getCreatedDate();
        Instant date = typedMessage.date();

        return !openQuestion.isClosed() && !typedMessage.isWrittenAfter(openQuestion) &&
            date.isAfter(createdDate.minus(MAX_CLOCK_DIFFERENCE));
    }

    private static @Nullable Instant parseDate(@Nullable String timestamp) {
        try {
            return timestamp == null ? null : OffsetDateTime.parse(timestamp)
                .toInstant();
        } catch (DateTimeParseException dateTimeParseException) {
            return null;
        }
    }

    private static @Nullable TypedMessage parseTypedMessage(Map<String, ?> activity) {
        if (!BotFrameworkMessages.isPersonMessage(activity) || hasFile(activity)) {
            return null;
        }

        Map<?, ?> conversation = getMap(activity, "conversation");

        String conversationId = getString(conversation, "id");
        Instant date = parseDate(getString(activity, "timestamp"));
        String messageId = getString(activity, "id");
        String personId = getString(getMap(activity, "from"), "id");
        String text = BotFrameworkMessages.getText(activity);

        if (conversationId == null || date == null || messageId == null || personId == null || text.isBlank()) {
            return null;
        }

        return new TypedMessage(
            "channel".equals(conversation.get("conversationType")), conversationId, date, messageId,
            MicrosoftTeamsBotInteractivityHandler.getMicrosoftTenantId(activity), personId,
            MicrosoftTeamsBotInteractivityHandler.getResponderName(activity), getQuotedMessageId(activity),
            MicrosoftTeamsBotInteractivityHandler.getResponderId(activity), text);
    }

    private @Nullable Result resolve(
        TypedMessage typedMessage, Valid valid, boolean lastAttempt, Consumer<OpenQuestion> failedResumeConsumer) {

        List<OpenQuestion> openQuestions;
        List<OpenQuestion> unconnectedOpenQuestions = new ArrayList<>();
        Map<Long, Connection> botConnections = new HashMap<>();
        Map<Long, Optional<Connection>> connections = new HashMap<>();

        try {
            openQuestions = openQuestionService.getConversationOpenQuestions(
                COMPONENT_NAME, typedMessage.conversationId());

            for (OpenQuestion openQuestion : openQuestions) {
                Optional<Connection> connectionOptional = connections.computeIfAbsent(
                    openQuestion.getConnectionId(), connectionService::fetchConnection);

                Connection connection = connectionOptional.orElse(null);

                if (connection == null) {
                    if (!openQuestion.isClosed()) {
                        unconnectedOpenQuestions.add(openQuestion);
                    }
                } else if (MicrosoftTeamsBotInteractivityHandler.isOfBot(
                    connection, valid.audience(), typedMessage.microsoftTenantId())) {

                    botConnections.put(openQuestion.getConnectionId(), connection);
                }
            }
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn(
                "Could not look up the open questions of a Microsoft Teams conversation: {}",
                exceptionClass.getName());

            return null;
        }

        List<OpenQuestion> botOpenQuestions = openQuestions.stream()
            .filter(openQuestion -> botConnections.containsKey(openQuestion.getConnectionId()))
            .toList();

        List<OpenQuestion> quotedOpenQuestions = botOpenQuestions.stream()
            .filter(typedMessage::quotes)
            .toList();

        Result result = typedAnswerResolver.resolve(
            new TypedAnswer(
                COMPONENT_NAME, typedMessage.conversationId(), typedMessage.messageId(), typedMessage.text(),
                typedMessage.personId(), lastAttempt),
            quotedOpenQuestions.isEmpty() ? botOpenQuestions : quotedOpenQuestions,
            new MicrosoftTeamsMessenger(botConnections, failedResumeConsumer, valid.serviceUrl(), typedMessage));

        if (result == Result.PASSED_ON) {
            unconnectedOpenQuestions.forEach(openQuestion -> log.warn(
                "A Microsoft Teams message cannot answer the open question {} of job {}, because its connection {} " +
                    "does not exist",
                openQuestion.getId(), openQuestion.getJobId(), openQuestion.getConnectionId()));

            botOpenQuestions.stream()
                .filter(openQuestion -> isJustBefore(typedMessage, openQuestion))
                .forEach(openQuestion -> log.info(
                    "A Microsoft Teams message written just before the open question {} of job {} starts a run. If " +
                        "it was the answer, the clock of the server is ahead",
                    openQuestion.getId(), openQuestion.getJobId()));

            if (quotedOpenQuestions.isEmpty()) {
                botOpenQuestions.stream()
                    .filter(typedMessage::quotesAnotherMessageThan)
                    .forEach(openQuestion -> log.info(
                        "A Microsoft Teams message that quotes another message than the open question {} of job {} " +
                            "starts a run",
                        openQuestion.getId(), openQuestion.getJobId()));
            }
        }

        return result;
    }

    private final class MicrosoftTeamsMessenger implements Messenger {

        private final Map<Long, Connection> botConnections;
        private final Consumer<OpenQuestion> failedResumeConsumer;
        private final String serviceUrl;
        private final TypedMessage typedMessage;

        private MicrosoftTeamsMessenger(
            Map<Long, Connection> botConnections, Consumer<OpenQuestion> failedResumeConsumer, String serviceUrl,
            TypedMessage typedMessage) {

            this.botConnections = botConnections;
            this.failedResumeConsumer = failedResumeConsumer;
            this.serviceUrl = serviceUrl;
            this.typedMessage = typedMessage;
        }

        @Override
        public boolean isAskedBefore(OpenQuestion openQuestion) {
            return openQuestion.getMessageId() != null &&
                (typedMessage.quotes(openQuestion) || typedMessage.isWrittenAfter(openQuestion));
        }

        @Override
        public boolean isAskedInPlace(OpenQuestion openQuestion) {
            return typedMessage.channel() || typedMessage.quotedMessageId() == null ||
                typedMessage.quotes(openQuestion);
        }

        @Override
        public boolean isBeingSentInPlace(OpenQuestion openQuestion) {
            return typedMessage.quotedMessageId() != null || typedMessage.isWrittenAfter(openQuestion);
        }

        @Override
        public void markAnswered(OpenQuestion openQuestion) {
            cardUpdater.scheduleUpdate(
                serviceUrl, typedMessage.conversationId(), openQuestion.getMessageId(), getConnections(openQuestion),
                MicrosoftTeamsBotInteractivityHandler.toResolvedCard("Answered", typedMessage.personName()), true);
        }

        @Override
        public void onResumeFailed(OpenQuestion openQuestion) {
            failedResumeConsumer.accept(openQuestion);
        }

        @Override
        public void postNote(OpenQuestion openQuestion, Note note) {
            String text = switch (note) {
                case MORE_THAN_ONE_QUESTION -> MORE_THAN_ONE_QUESTION_TEXT;
                case WAITING_FOR_ANOTHER_STEP -> WAITING_FOR_ANOTHER_STEP_TEXT;
            };

            List<Connection> connections = getConnections(openQuestion);

            try {
                noteExecutor.execute(
                    () -> microsoftTeamsBotClient.sendText(
                        serviceUrl, typedMessage.conversationId(), connections, text));
            } catch (RejectedExecutionException rejectedExecutionException) {
                log.warn(
                    "{}: {}",
                    MicrosoftTeamsBotClient.toFailure("Could not send a Microsoft Teams message", connections),
                    MicrosoftTeamsBotCardUpdater.getFailureName(rejectedExecutionException));
            }
        }

        @Override
        public Responder toResponder(OpenQuestion openQuestion) {
            return Responder.microsoftTeamsBot(
                typedMessage.responderId(), typedMessage.personName(), Set.of(openQuestion.getConnectionId()));
        }

        private List<Connection> getConnections(OpenQuestion openQuestion) {
            return List.of(botConnections.get(openQuestion.getConnectionId()));
        }
    }

    private record TypedMessage(
        boolean channel, String conversationId, Instant date, String messageId, @Nullable String microsoftTenantId,
        String personId, @Nullable String personName, @Nullable String quotedMessageId, String responderId,
        String text) {

        private boolean isWrittenAfter(OpenQuestion openQuestion) {
            return date.isAfter(openQuestion.getCreatedDate());
        }

        private boolean quotes(OpenQuestion openQuestion) {
            return quotedMessageId != null && quotedMessageId.equals(openQuestion.getMessageId());
        }

        private boolean quotesAnotherMessageThan(OpenQuestion openQuestion) {
            return !channel && quotedMessageId != null && !quotes(openQuestion) && !openQuestion.isClosed() &&
                personId.equals(openQuestion.getPersonId());
        }
    }
}
