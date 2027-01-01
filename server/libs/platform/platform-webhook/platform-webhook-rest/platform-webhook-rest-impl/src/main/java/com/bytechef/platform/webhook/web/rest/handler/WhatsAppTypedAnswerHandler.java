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
import com.bytechef.platform.openquestion.domain.OpenQuestion;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Messenger;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Note;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.Result;
import com.bytechef.platform.webhook.web.rest.handler.TypedAnswerResolver.TypedAnswer;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppPayloadUtils.Message;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

/**
 * @author Ivica Cardic
 */
public class WhatsAppTypedAnswerHandler {

    private static final String COMPONENT_NAME = "whatsApp";
    private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofSeconds(30);
    private static final Duration MAX_RESEND_AGE = Duration.ofMinutes(10);
    private static final String MORE_THAN_ONE_QUESTION_TEXT =
        "There is more than one open question here. Please reply to the question you want to answer.";
    private static final String TEXT = "text";
    private static final String WAITING_FOR_ANOTHER_STEP_TEXT =
        "Another step of this run is waiting first. Please answer again later.";

    private static final Logger log = LoggerFactory.getLogger(WhatsAppTypedAnswerHandler.class);

    private final ConnectionService connectionService;
    private final OpenQuestionService openQuestionService;
    private final TypedAnswerResolver typedAnswerResolver;
    private final TypedAnswerRetry typedAnswerRetry;
    private final WhatsAppGraphClient whatsAppGraphClient;

    @SuppressFBWarnings("EI")
    public WhatsAppTypedAnswerHandler(
        ConnectionService connectionService, OpenQuestionService openQuestionService,
        TypedAnswerResolver typedAnswerResolver, RestClient restClient, Duration waitTime, Duration pauseTime) {

        this.connectionService = connectionService;
        this.openQuestionService = openQuestionService;
        this.typedAnswerResolver = typedAnswerResolver;
        this.typedAnswerRetry = new TypedAnswerRetry(
            "WhatsApp", openQuestionService, MAX_RESEND_AGE, waitTime, pauseTime);
        this.whatsAppGraphClient = new WhatsAppGraphClient(restClient);
    }

    public Result handle(String rawBody, @Nullable String signature) {
        TypedMessage typedMessage = signature == null ? null : parseTypedMessage(rawBody);

        if (typedMessage == null) {
            return Result.PASSED_ON;
        }

        return typedAnswerRetry.resolve(
            typedMessage.messageId(), typedMessage.date(),
            (lastAttempt, failedResumeConsumer) -> resolve(
                typedMessage, rawBody, signature, lastAttempt, failedResumeConsumer));
    }

    private static boolean isJustBefore(TypedMessage typedMessage, OpenQuestion openQuestion) {
        Instant createdDate = openQuestion.getCreatedDate();
        Instant date = typedMessage.date();

        return !openQuestion.isClosed() && !typedMessage.isWrittenAfter(openQuestion) &&
            date.isAfter(createdDate.minus(MAX_CLOCK_DIFFERENCE));
    }

    private static boolean isSentByBusiness(
        @Nullable Object quotedSenderId, @Nullable Object senderPhoneNumber, List<String> senderIds) {

        return quotedSenderId == null ? senderPhoneNumber != null : !senderIds.contains(quotedSenderId);
    }

    private static @Nullable Instant parseDate(@Nullable Object timestamp) {
        try {
            return timestamp == null ? null : Instant.ofEpochSecond(Long.parseLong(String.valueOf(timestamp)));
        } catch (RuntimeException runtimeException) {
            return null;
        }
    }

    private static @Nullable TypedMessage parseTypedMessage(String rawBody) {
        List<Message> messages = WhatsAppPayloadUtils.getMessages(rawBody);

        if (messages.size() != 1) {
            return null;
        }

        Message message = messages.getFirst();

        Map<String, ?> content = message.content();
        Map<String, ?> value = message.value();

        Instant date = parseDate(content.get("timestamp"));
        String phoneNumberId = WhatsAppPayloadUtils.fetchPhoneNumberId(value);
        Map<String, ?> text = WhatsAppPayloadUtils.asMap(content.get(TEXT));

        if (date == null || phoneNumberId == null || text == null || !Objects.equals(content.get("type"), TEXT) ||
            content.get("group_id") != null || !(text.get("body") instanceof String body) || body.isBlank() ||
            !(content.get("id") instanceof String messageId) || messageId.isBlank()) {

            return null;
        }

        List<String> senderIds = WhatsAppPayloadUtils.getSenderIds(content);

        if (senderIds.isEmpty()) {
            return null;
        }

        Map<String, ?> context = WhatsAppPayloadUtils.asMap(content.get("context"));

        String quotedMessageId = context != null && context.get("id") instanceof String id ? id : null;

        return new TypedMessage(
            date, messageId, phoneNumberId, quotedMessageId,
            quotedMessageId != null && isSentByBusiness(context.get("from"), content.get("from"), senderIds),
            senderIds, body, WhatsAppPayloadUtils.fetchContactName(value, senderIds.getFirst()));
    }

    private Conversation fetchConversation(List<String> senderIds) {
        Conversation conversation = null;

        for (String senderId : senderIds) {
            List<OpenQuestion> openQuestions = openQuestionService.getConversationOpenQuestions(
                COMPONENT_NAME, senderId);

            if (openQuestions.stream()
                .anyMatch(openQuestion -> !openQuestion.isClosed())) {

                return new Conversation(openQuestions, senderId);
            }

            if (conversation == null || conversation.isEmpty()) {
                conversation = new Conversation(openQuestions, senderId);
            }
        }

        return Objects.requireNonNull(conversation);
    }

    private @Nullable Result resolve(
        TypedMessage typedMessage, String rawBody, String signature, boolean lastAttempt,
        Consumer<OpenQuestion> failedResumeConsumer) {

        Conversation conversation;
        List<OpenQuestion> unverifiedOpenQuestions = new ArrayList<>();
        Map<Long, Optional<Connection>> connections = new HashMap<>();
        Map<Long, Connection> verifiedConnections = new HashMap<>();

        try {
            conversation = fetchConversation(typedMessage.senderIds());

            for (OpenQuestion openQuestion : conversation.openQuestions()) {
                Optional<Connection> connectionOptional = connections.computeIfAbsent(
                    openQuestion.getConnectionId(), connectionService::fetchConnection);

                Connection connection = connectionOptional.orElse(null);

                if (connection != null &&
                    !WhatsAppRequestVerifier.isSentTo(connection, typedMessage.phoneNumberId())) {

                    continue;
                }

                if (connection != null && WhatsAppRequestVerifier.isSigned(connection, rawBody, signature)) {
                    verifiedConnections.put(openQuestion.getConnectionId(), connection);
                } else if (!openQuestion.isClosed()) {
                    unverifiedOpenQuestions.add(openQuestion);
                }
            }
        } catch (Exception exception) {
            Class<? extends Exception> exceptionClass = exception.getClass();

            log.warn("Could not look up the open questions of a WhatsApp chat: {}", exceptionClass.getName());

            return null;
        }

        String senderId = conversation.senderId();

        List<OpenQuestion> verifiedOpenQuestions = conversation.openQuestions()
            .stream()
            .filter(openQuestion -> verifiedConnections.containsKey(openQuestion.getConnectionId()))
            .toList();

        List<OpenQuestion> quotedOpenQuestions = verifiedOpenQuestions.stream()
            .filter(typedMessage::quotes)
            .toList();

        Result result = typedAnswerResolver.resolve(
            new TypedAnswer(
                COMPONENT_NAME, senderId, typedMessage.messageId(), typedMessage.text(), senderId, lastAttempt),
            quotedOpenQuestions.isEmpty() ? verifiedOpenQuestions : quotedOpenQuestions,
            new WhatsAppMessenger(failedResumeConsumer, senderId, typedMessage, verifiedConnections));

        if (result == Result.PASSED_ON) {
            unverifiedOpenQuestions.forEach(openQuestion -> log.warn(
                "A WhatsApp message cannot answer the open question {} of job {}, because its connection {} does not " +
                    "exist or its App secret did not sign the message",
                openQuestion.getId(), openQuestion.getJobId(), openQuestion.getConnectionId()));
        }

        if (result == Result.PASSED_ON && !typedMessage.quotesBusiness()) {
            verifiedOpenQuestions.stream()
                .filter(openQuestion -> isJustBefore(typedMessage, openQuestion))
                .forEach(openQuestion -> log.info(
                    "A WhatsApp message written just before the open question {} of job {} starts a run. If it was " +
                        "the answer, the clock of the server is ahead",
                    openQuestion.getId(), openQuestion.getJobId()));
        }

        return result;
    }

    private final class WhatsAppMessenger implements Messenger {

        private final Consumer<OpenQuestion> failedResumeConsumer;
        private final String senderId;
        private final TypedMessage typedMessage;
        private final Map<Long, Connection> verifiedConnections;

        private WhatsAppMessenger(
            Consumer<OpenQuestion> failedResumeConsumer, String senderId, TypedMessage typedMessage,
            Map<Long, Connection> verifiedConnections) {

            this.failedResumeConsumer = failedResumeConsumer;
            this.senderId = senderId;
            this.typedMessage = typedMessage;
            this.verifiedConnections = verifiedConnections;
        }

        @Override
        public boolean isAskedBefore(OpenQuestion openQuestion) {
            return openQuestion.getMessageId() != null &&
                (typedMessage.quotes(openQuestion) || typedMessage.isWrittenAfter(openQuestion));
        }

        @Override
        public boolean isAskedInPlace(OpenQuestion openQuestion) {
            return typedMessage.quotes(openQuestion) || !typedMessage.quotesBusiness();
        }

        @Override
        public boolean isBeingSentInPlace(OpenQuestion openQuestion) {
            return typedMessage.quotesBusiness() || typedMessage.isWrittenAfter(openQuestion);
        }

        @Override
        public void markAnswered(OpenQuestion openQuestion) {
            log.debug("A WhatsApp message answered the open question {}", openQuestion.getId());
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

            whatsAppGraphClient.sendText(
                verifiedConnections.get(openQuestion.getConnectionId()), senderId, text);
        }

        @Override
        public Responder toResponder(OpenQuestion openQuestion) {
            return Responder.whatsApp(
                senderId, typedMessage.userName(), Set.of(openQuestion.getConnectionId()));
        }
    }

    private record Conversation(List<OpenQuestion> openQuestions, String senderId) {

        private boolean isEmpty() {
            return openQuestions.isEmpty();
        }
    }

    private record TypedMessage(
        Instant date, String messageId, String phoneNumberId, @Nullable String quotedMessageId,
        boolean quotesBusiness, List<String> senderIds, String text, @Nullable String userName) {

        private boolean isWrittenAfter(OpenQuestion openQuestion) {
            Instant createdDate = openQuestion.getCreatedDate();

            return date.getEpochSecond() > createdDate.getEpochSecond();
        }

        private boolean quotes(OpenQuestion openQuestion) {
            return quotedMessageId != null && quotedMessageId.equals(openQuestion.getMessageId());
        }
    }
}
