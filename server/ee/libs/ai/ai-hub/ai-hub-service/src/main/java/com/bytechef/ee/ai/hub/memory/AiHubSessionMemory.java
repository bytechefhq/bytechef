/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.memory;

import com.bytechef.ee.ai.hub.advisor.AiHubTurnEndingToolResultAdvisor;
import com.bytechef.ee.ai.hub.advisor.ResentUserMessageAdvisor;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubSessionMemory implements AutoCloseable {

    public static final String SESSION_NAMESPACE = "ai-hub:";

    public static final String SESSION_USER_ID = "ai-hub";

    public static final String USER_MESSAGE_ID_PARAM = "ai_hub_user_message_id";

    public static final String USER_MESSAGE_RESOURCES_PARAM = "ai_hub_user_message_resources";

    public static final String REFERENCED_RESOURCES_METADATA_KEY = "referencedResources";

    private static final Logger log = LoggerFactory.getLogger(AiHubSessionMemory.class);

    private final UserEventMetadataSessionRepository sessionRepository;
    private final SessionService sessionService;
    private final @Nullable AutoCloseable closeable;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubSessionMemory(SessionRepository sessionRepository, @Nullable AutoCloseable closeable) {
        this.sessionRepository = new UserEventMetadataSessionRepository(sessionRepository);
        this.sessionService = DefaultSessionService.builder()
            .sessionRepository(this.sessionRepository)
            .build();
        this.closeable = closeable;
    }

    public SessionMemoryAdvisor createSessionMemoryAdvisor() {
        return SessionMemoryAdvisor.builder(sessionService)
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .build();
    }

    public ResentUserMessageAdvisor createResentUserMessageAdvisor() {
        return new ResentUserMessageAdvisor(this, ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER - 1);
    }

    /**
     * Prepares the request of a turn for the session memory advisor: a session created for it belongs to
     * {@link #SESSION_USER_ID}, a user message that is already stored is left out, and a new one is stored under the
     * message id of the client.
     */
    public ChatClientRequest prepareRequest(ChatClientRequest request) {
        ChatClientRequest.Builder builder = request.mutate()
            .context(
                SessionMemoryAdvisor.SESSION_METADATA_CONTEXT_KEY,
                Map.of(SessionAttributes.PRINCIPAL_NAME, SESSION_USER_ID));

        Prompt prompt = request.prompt();

        List<Message> messages = prompt.getInstructions();

        String userMessageId = userMessageId(request);

        if (messages.isEmpty() || userMessageId == null
            || !(messages.getLast() instanceof UserMessage userMessage)) {

            return builder.build();
        }

        Optional<SessionEvent> storedEvent = findStoredEvent(request, userMessageId);

        List<Message> preparedMessages = new ArrayList<>(messages.subList(0, messages.size() - 1));

        if (storedEvent.isEmpty()) {
            List<?> resources = userMessageResources(request);

            preparedMessages.add(
                UserEventMetadataSessionRepository.withEventAttributes(
                    userMessage, userMessageId,
                    resources.isEmpty() ? Map.of() : Map.of(REFERENCED_RESOURCES_METADATA_KEY, resources)));
        } else if (!isStoredCopy(request, storedEvent.get(), userMessage)) {
            return builder.build();
        }

        return builder
            .prompt(new Prompt(preparedMessages, prompt.getOptions()))
            .build();
    }

    private Optional<SessionEvent> findStoredEvent(ChatClientRequest request, String eventId) {
        return findEvent(request, eventId, EventFilter.all());
    }

    private Optional<SessionEvent> findEvent(ChatClientRequest request, String eventId, EventFilter eventFilter) {
        if (!(request.context()
            .get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY) instanceof String sessionId)) {

            return Optional.empty();
        }

        return sessionService.getEvents(sessionId, eventFilter)
            .stream()
            .filter(event -> eventId.equals(event.getId()))
            .findFirst();
    }

    private boolean isStoredCopy(ChatClientRequest request, SessionEvent storedEvent, UserMessage userMessage) {
        return storedEvent.hasMessage() && storedEvent.getMessage() instanceof UserMessage storedUserMessage
            && Objects.equals(storedUserMessage.getText(), userMessage.getText())
            && findEvent(request, storedEvent.getId(), EventFilter.active()).isPresent();
    }

    private static @Nullable String userMessageId(ChatClientRequest request) {
        return request.context()
            .get(USER_MESSAGE_ID_PARAM) instanceof String userMessageId && isUuid(userMessageId) ? userMessageId : null;
    }

    private static List<?> userMessageResources(ChatClientRequest request) {
        return request.context()
            .get(USER_MESSAGE_RESOURCES_PARAM) instanceof List<?> resources ? resources : List.of();
    }

    private static boolean isUuid(String value) {
        try {
            return UUID.fromString(value)
                .toString()
                .equals(value);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public AiHubTurnEndingToolResultAdvisor createTurnEndingToolResultAdvisor(
        AiHubTurnEndingToolResultAdvisor.ApprovalToolCallRecorder approvalToolCallRecorder) {

        return new AiHubTurnEndingToolResultAdvisor(sessionService, approvalToolCallRecorder);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP")
    public SessionRepository sessionRepository() {
        return sessionRepository;
    }

    @SuppressFBWarnings("EI_EXPOSE_REP")
    public SessionService sessionService() {
        return sessionService;
    }

    @Override
    public void close() {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Exception exception) {
                log.warn("Failed to close AI Hub session memory client", exception);
            }
        }
    }
}
