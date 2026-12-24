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

package com.bytechef.component.ai.agent.chat.memory.session.service;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventQuery;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.compaction.CompactionResult;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;

/**
 * The session service that the session memory advisor of an agent writes to. It assigns the default user to the
 * sessions the advisor creates, and compacts the history once a turn is complete, which is when a reply without tool
 * calls is stored. The advisor does neither itself.
 *
 * @author Ivica Cardic
 */
public final class ConversationSessionService implements SessionService {

    private static final Logger log = LoggerFactory.getLogger(ConversationSessionService.class);

    private final @Nullable CompactionStrategy compactionStrategy;
    private final @Nullable CompactionTrigger compactionTrigger;
    private final String defaultUserId;
    private final SessionService delegate;

    @SuppressFBWarnings("EI2")
    public ConversationSessionService(
        SessionService delegate, String defaultUserId, @Nullable CompactionTrigger compactionTrigger,
        @Nullable CompactionStrategy compactionStrategy) {

        this.compactionStrategy = compactionStrategy;
        this.compactionTrigger = compactionTrigger;
        this.defaultUserId = Objects.requireNonNull(defaultUserId, "defaultUserId");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public Session create(CreateSessionRequest createSessionRequest) {
        Map<String, Object> metadata = new HashMap<>(createSessionRequest.metadata());

        metadata.putIfAbsent(SessionAttributes.PRINCIPAL_NAME, defaultUserId);

        return delegate.create(
            CreateSessionRequest.builder()
                .id(createSessionRequest.id())
                .timeToLive(createSessionRequest.timeToLive())
                .metadata(metadata)
                .build());
    }

    @Override
    public @Nullable Session findById(String sessionId) {
        return delegate.findById(sessionId);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        return delegate.findByMetadata(name, value);
    }

    @Override
    public void delete(String sessionId) {
        delegate.delete(sessionId);
    }

    @Override
    public int deleteExpiredSessions(Instant before) {
        return delegate.deleteExpiredSessions(before);
    }

    @Override
    public void appendEvent(SessionEvent sessionEvent) {
        delegate.appendEvent(sessionEvent);

        if (compactionStrategy != null && compactionTrigger != null && isTurnEnd(sessionEvent)) {
            compactAfterTurn(sessionEvent.getSessionId(), compactionTrigger, compactionStrategy);
        }
    }

    @Override
    public boolean appendEvents(String sessionId, List<SessionEvent> sessionEvents, long expectedVersion) {
        return delegate.appendEvents(sessionId, sessionEvents, expectedVersion);
    }

    @Override
    public long getEventVersion(String sessionId) {
        return delegate.getEventVersion(sessionId);
    }

    @Override
    public List<SessionEvent> getEvents(String sessionId, EventFilter eventFilter) {
        return delegate.getEvents(sessionId, eventFilter);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, EventQuery eventQuery) {
        return delegate.searchEvents(sessionId, eventQuery);
    }

    @Override
    public CompactionResult compact(
        String sessionId, CompactionTrigger compactionTrigger, CompactionStrategy compactionStrategy) {

        return delegate.compact(sessionId, compactionTrigger, compactionStrategy);
    }

    private void compactAfterTurn(
        String sessionId, CompactionTrigger compactionTrigger, CompactionStrategy compactionStrategy) {

        try {
            delegate.compact(sessionId, compactionTrigger, compactionStrategy);
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Compaction failed for session {}; the history is unchanged and compaction is retried after the next " +
                    "turn",
                sessionId, runtimeException);
        }
    }

    private static boolean isTurnEnd(SessionEvent sessionEvent) {
        return sessionEvent.hasMessage() && sessionEvent.getMessageType() == MessageType.ASSISTANT
            && !sessionEvent.hasToolCalls();
    }
}
