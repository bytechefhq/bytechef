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

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBotToken;
import com.bytechef.platform.discord.gateway.domain.DiscordTypedMessage;
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Messenger;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Note;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.TypedAnswer;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class DiscordTypedAnswerHandler {

    private static final Map<String, Object> NO_MENTIONS = Map.of("parse", List.of());
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(DiscordTypedAnswerHandler.class);

    private final ConnectionService connectionService;
    private final DiscordBotClient discordBotClient;
    private final OpenQuestionService openQuestionService;
    private final TypedAnswerResolver typedAnswerResolver;
    private final TypedAnswerRetry typedAnswerRetry;

    @SuppressFBWarnings("EI")
    public DiscordTypedAnswerHandler(
        ConnectionService connectionService, OpenQuestionService openQuestionService,
        TypedAnswerResolver typedAnswerResolver, RestClient restClient, Duration waitTime, Duration pauseTime) {

        this.connectionService = connectionService;
        this.discordBotClient = new DiscordBotClient(restClient);
        this.openQuestionService = openQuestionService;
        this.typedAnswerResolver = typedAnswerResolver;
        this.typedAnswerRetry = new TypedAnswerRetry(
            "Discord", openQuestionService, Duration.ZERO, waitTime, pauseTime);
    }

    public Result handle(DiscordBot discordBot, DiscordTypedMessage discordTypedMessage) {
        return TenantContext.callWithTenantId(
            discordBot.tenantId(),
            () -> typedAnswerRetry.resolve(
                discordTypedMessage.messageId(), Instant.EPOCH,
                (lastAttempt, failedResumeConsumer) -> resolve(
                    discordBot, discordTypedMessage, lastAttempt, failedResumeConsumer)));
    }

    private @Nullable Connection fetchBotConnection(
        OpenQuestion openQuestion, DiscordBot discordBot, Map<Long, Optional<Connection>> connections) {

        Optional<Connection> connectionOptional = connections.computeIfAbsent(
            openQuestion.getConnectionId(), connectionService::fetchConnection);

        return connectionOptional
            .filter(connection -> isOfBot(connection, discordBot))
            .orElse(null);
    }

    private static boolean isOfBot(Connection connection, DiscordBot discordBot) {
        Map<String, ?> parameters = connection.getParameters();

        return Objects.equals(DiscordBotToken.getBotId(parameters.get(DiscordBot.TOKEN)), discordBot.botId());
    }

    private static boolean repliesTo(DiscordTypedMessage discordTypedMessage, OpenQuestion openQuestion) {
        String repliedMessageId = discordTypedMessage.repliedMessageId();

        return repliedMessageId != null && repliedMessageId.equals(openQuestion.getMessageId());
    }

    private @Nullable Result resolve(
        DiscordBot discordBot, DiscordTypedMessage discordTypedMessage, boolean lastAttempt,
        Consumer<OpenQuestion> failedResumeConsumer) {

        List<OpenQuestion> openQuestions;
        Map<Long, Connection> botConnections = new HashMap<>();
        Map<Long, Optional<Connection>> connections = new HashMap<>();

        try {
            openQuestions = openQuestionService.getConversationOpenQuestions(
                DiscordBot.COMPONENT_NAME, discordTypedMessage.channelId());

            for (OpenQuestion openQuestion : openQuestions) {
                Connection connection = fetchBotConnection(openQuestion, discordBot, connections);

                if (connection != null) {
                    botConnections.put(openQuestion.getConnectionId(), connection);
                }
            }
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn("Could not look up the open questions of a Discord channel: {}", exceptionClass.getName());

            return null;
        }

        List<OpenQuestion> botOpenQuestions = openQuestions.stream()
            .filter(openQuestion -> botConnections.containsKey(openQuestion.getConnectionId()))
            .toList();

        List<OpenQuestion> repliedOpenQuestions = botOpenQuestions.stream()
            .filter(openQuestion -> repliesTo(discordTypedMessage, openQuestion))
            .toList();

        return typedAnswerResolver.resolve(
            new TypedAnswer(
                DiscordBot.COMPONENT_NAME, discordTypedMessage.channelId(), discordTypedMessage.messageId(),
                discordTypedMessage.text(), discordTypedMessage.personId(), lastAttempt),
            repliedOpenQuestions.isEmpty() ? botOpenQuestions : repliedOpenQuestions,
            new DiscordMessenger(botConnections, discordTypedMessage, failedResumeConsumer));
    }

    private final class DiscordMessenger implements Messenger {

        private final Map<Long, Connection> botConnections;
        private final DiscordTypedMessage discordTypedMessage;
        private final Consumer<OpenQuestion> failedResumeConsumer;

        private DiscordMessenger(
            Map<Long, Connection> botConnections, DiscordTypedMessage discordTypedMessage,
            Consumer<OpenQuestion> failedResumeConsumer) {

            this.botConnections = botConnections;
            this.discordTypedMessage = discordTypedMessage;
            this.failedResumeConsumer = failedResumeConsumer;
        }

        @Override
        public boolean isAskedBefore(OpenQuestion openQuestion) {
            String questionMessageId = openQuestion.getMessageId();

            if (questionMessageId == null) {
                return false;
            }

            try {
                long messageId = Long.parseUnsignedLong(discordTypedMessage.messageId());

                return Long.compareUnsigned(messageId, Long.parseUnsignedLong(questionMessageId)) > 0;
            } catch (NumberFormatException numberFormatException) {
                return false;
            }
        }

        @Override
        public boolean isAskedInPlace(OpenQuestion openQuestion) {
            return repliesTo(discordTypedMessage, openQuestion) ||
                !discordTypedMessage.channel() && !discordTypedMessage.repliesToBot();
        }

        @Override
        public boolean isBeingSentInPlace(OpenQuestion openQuestion) {
            return !discordTypedMessage.channel() || discordTypedMessage.repliesToBot();
        }

        @Override
        public void markAnswered(OpenQuestion openQuestion) {
            String personName = discordTypedMessage.personName();

            String text = personName.isBlank()
                ? "Answered." : "Answered by " + DiscordInteractivityHandler.escapeMarkdown(personName) + ".";

            discordBotClient.editMessage(
                getConnection(openQuestion), discordTypedMessage.channelId(), openQuestion.getMessageId(),
                Map.of("allowed_mentions", NO_MENTIONS, "components", List.of(), "content", text));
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

            discordBotClient.sendMessage(
                getConnection(openQuestion), discordTypedMessage.channelId(),
                Map.of(
                    "allowed_mentions", NO_MENTIONS, "content", text, "message_reference",
                    Map.of("fail_if_not_exists", false, "message_id", discordTypedMessage.messageId())));
        }

        @Override
        public Responder toResponder(OpenQuestion openQuestion) {
            String personName = discordTypedMessage.personName();

            return Responder.discord(discordTypedMessage.personId(), personName.isBlank() ? null : personName);
        }

        private Connection getConnection(OpenQuestion openQuestion) {
            return botConnections.get(openQuestion.getConnectionId());
        }
    }
}
