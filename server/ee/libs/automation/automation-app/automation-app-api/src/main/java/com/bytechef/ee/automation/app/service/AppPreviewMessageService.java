/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppPreviewMessageService {

    void deleteMessage(long appId, long userId, AppPreviewMessageType type);

    int deleteMessages(Instant createdBefore);

    Optional<String> fetchContent(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, Instant createdAfter);

    Optional<String> fetchLatestContent(
        long appId, long userId, Set<AppPreviewMessageType> types, String sourceHash, Instant createdAfter);

    void saveMessage(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, boolean withErrors,
        Instant createdDate);

    void saveMessageUnlessErrors(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, Instant createdDate,
        Instant errorsCreatedAfter);
}
