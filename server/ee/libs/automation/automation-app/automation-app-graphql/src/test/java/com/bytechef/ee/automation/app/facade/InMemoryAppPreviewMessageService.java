/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import com.bytechef.ee.automation.app.service.AppPreviewMessageService;
import com.bytechef.ee.automation.app.util.AppHashes;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class InMemoryAppPreviewMessageService implements AppPreviewMessageService {

    private final Map<MessageKey, Message> messages = new ConcurrentHashMap<>();

    @Override
    public void deleteMessage(long appId, long userId, AppPreviewMessageType type) {
        messages.remove(new MessageKey(appId, userId, type));
    }

    @Override
    public int deleteMessages(Instant createdBefore) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<String> fetchContent(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, Instant createdAfter) {

        return Optional.ofNullable(messages.get(new MessageKey(appId, userId, type)))
            .filter(message -> AppHashes.isEqual(sourceHash, message.sourceHash()))
            .map(Message::content);
    }

    @Override
    public Optional<String> fetchLatestContent(
        long appId, long userId, Set<AppPreviewMessageType> types, String sourceHash, Instant createdAfter) {

        return types.stream()
            .map(type -> messages.get(new MessageKey(appId, userId, type)))
            .filter(Objects::nonNull)
            .filter(message -> AppHashes.isEqual(sourceHash, message.sourceHash()))
            .max(Comparator.comparing(Message::createdDate))
            .map(Message::content);
    }

    @Override
    public void saveMessage(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, boolean withErrors,
        Instant createdDate) {

        messages.put(new MessageKey(appId, userId, type), new Message(sourceHash, content, createdDate));
    }

    @Override
    public void saveMessageUnlessErrors(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, Instant createdDate,
        Instant errorsCreatedAfter) {

        messages.put(new MessageKey(appId, userId, type), new Message(sourceHash, content, createdDate));
    }

    private record Message(String sourceHash, String content, Instant createdDate) {
    }

    private record MessageKey(long appId, long userId, AppPreviewMessageType type) {
    }
}
