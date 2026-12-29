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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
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

    public static final String USER_MESSAGE_AUTHOR_USER_ID_PARAM = "ai_hub_user_message_author_user_id";

    public static final String CHAT_OWNER_USER_ID_PARAM = "ai_hub_chat_owner_user_id";

    public static final String SYSTEM_MESSAGE_PARAM = "ai_hub_system_message";

    public static final String AUTHOR_USER_ID_METADATA_KEY = "authorUserId";

    public static final String REFERENCED_RESOURCES_METADATA_KEY = "referencedResources";

    public static final String REQUESTED_BY_USER_ID_METADATA_KEY = "requestedByUserId";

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
            .defaultUserId(SESSION_USER_ID)
            .order(ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER)
            .requestEventIdGenerator(this::requestEventId)
            .build();
    }

    public ResentUserMessageAdvisor createResentUserMessageAdvisor() {
        return new ResentUserMessageAdvisor(this, ChatMemoryFunction.TOOL_MESSAGE_PERSISTENCE_ADVISOR_ORDER - 1);
    }

    public static @Nullable Long getAuthorUserId(SessionEvent event) {
        return getUserId(event, AUTHOR_USER_ID_METADATA_KEY);
    }

    public static @Nullable Long getRequestedByUserId(SessionEvent event) {
        return getUserId(event, REQUESTED_BY_USER_ID_METADATA_KEY);
    }

    public static boolean isSystemMessage(SessionEvent event) {
        return getRequestedByUserId(event) != null;
    }

    public static Map<String, Object> systemMessageMetadata(long requestedByUserId) {
        return Map.of(REQUESTED_BY_USER_ID_METADATA_KEY, requestedByUserId);
    }

    String requestEventId(ChatClientRequest request, Message message) {
        if (message.getMessageType() != MessageType.USER) {
            return newEventId();
        }

        String userMessageId = userMessageId(request);

        Optional<SessionEvent> storedEvent = userMessageId == null
            ? Optional.empty() : findStoredEvent(request, userMessageId);

        if (storedEvent.isPresent() && isStoredCopy(request, storedEvent.get(), message)) {
            return userMessageId;
        }

        String eventId = userMessageId == null || storedEvent.isPresent() ? newEventId() : userMessageId;

        putUserMessageMetadata(request, eventId);

        return eventId;
    }

    public boolean isResentUserMessage(ChatClientRequest request, Message message) {
        String userMessageId = userMessageId(request);

        if (message.getMessageType() != MessageType.USER || userMessageId == null) {
            return false;
        }

        return findStoredEvent(request, userMessageId)
            .filter(storedEvent -> isStoredCopy(request, storedEvent, message))
            .isPresent();
    }

    private void putUserMessageMetadata(ChatClientRequest request, String eventId) {
        Map<String, Object> context = request.context();

        if (!(context.get(ChatMemory.CONVERSATION_ID) instanceof String sessionId)) {
            return;
        }

        Map<String, Object> metadata = new HashMap<>();

        if (context.get(USER_MESSAGE_AUTHOR_USER_ID_PARAM) instanceof Long authorUserId) {
            if (Boolean.TRUE.equals(context.get(SYSTEM_MESSAGE_PARAM))) {
                metadata.putAll(systemMessageMetadata(authorUserId));
            } else {
                metadata.put(AUTHOR_USER_ID_METADATA_KEY, authorUserId);
            }
        }

        List<?> resources = userMessageResources(request);

        if (!resources.isEmpty()) {
            metadata.put(REFERENCED_RESOURCES_METADATA_KEY, resources);
        }

        if (!metadata.isEmpty()) {
            sessionRepository.putPendingMetadata(sessionId, eventId, metadata);
        }
    }

    private Optional<SessionEvent> findStoredEvent(ChatClientRequest request, String eventId) {
        if (!(request.context()
            .get(ChatMemory.CONVERSATION_ID) instanceof String sessionId)) {

            return Optional.empty();
        }

        return sessionService.getEvents(sessionId, EventFilter.all())
            .stream()
            .filter(event -> eventId.equals(event.getId()))
            .findFirst();
    }

    private static boolean isStoredCopy(ChatClientRequest request, SessionEvent storedEvent, Message message) {
        return !storedEvent.isArchived() && storedEvent.getMessageType() == MessageType.USER
            && Objects.equals(storedEvent.getMessage()
                .getText(), message.getText())
            && canResend(request, storedEvent);
    }

    private static boolean canResend(ChatClientRequest request, SessionEvent storedEvent) {
        Map<String, Object> context = request.context();

        Object chatOwnerUserId = context.get(CHAT_OWNER_USER_ID_PARAM);
        Object senderUserId = context.get(USER_MESSAGE_AUTHOR_USER_ID_PARAM);

        Long storedUserId = isSystemMessage(storedEvent)
            ? getRequestedByUserId(storedEvent) : getAuthorUserId(storedEvent);

        if (storedUserId == null) {
            return Objects.equals(senderUserId, chatOwnerUserId);
        }

        return senderUserId != null
            && (senderUserId.equals(storedUserId) || senderUserId.equals(chatOwnerUserId));
    }

    private static @Nullable Long getUserId(SessionEvent event, String metadataKey) {
        Map<String, Object> metadata = event.getMetadata();

        return metadata != null && metadata.get(metadataKey) instanceof Number userId ? userId.longValue() : null;
    }

    private static String newEventId() {
        return UUID.randomUUID()
            .toString();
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
