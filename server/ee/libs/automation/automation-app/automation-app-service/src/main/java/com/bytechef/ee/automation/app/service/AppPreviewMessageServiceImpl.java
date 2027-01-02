/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import com.bytechef.ee.automation.app.repository.AppPreviewMessageRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppPreviewMessageServiceImpl implements AppPreviewMessageService {

    private final AppPreviewMessageRepository appPreviewMessageRepository;

    @SuppressFBWarnings("EI")
    public AppPreviewMessageServiceImpl(AppPreviewMessageRepository appPreviewMessageRepository) {
        this.appPreviewMessageRepository = appPreviewMessageRepository;
    }

    @Override
    public void deleteMessage(long appId, long userId, AppPreviewMessageType type) {
        appPreviewMessageRepository.delete(appId, userId, type.ordinal());
    }

    @Override
    public int deleteMessages(Instant createdBefore) {
        return appPreviewMessageRepository.deleteAllByCreatedDateBefore(createdBefore);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> fetchContent(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, Instant createdAfter) {

        return appPreviewMessageRepository.findContent(appId, userId, type.ordinal(), sourceHash, createdAfter);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> fetchLatestContent(
        long appId, long userId, Set<AppPreviewMessageType> types, String sourceHash, Instant createdAfter) {

        List<Integer> ordinals = types.stream()
            .map(AppPreviewMessageType::ordinal)
            .toList();

        return appPreviewMessageRepository.findLatestContent(appId, userId, ordinals, sourceHash, createdAfter);
    }

    @Override
    public void saveMessage(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, boolean withErrors,
        Instant createdDate) {

        appPreviewMessageRepository.save(
            appId, userId, type.ordinal(), sourceHash, content, false, withErrors, createdDate, createdDate);
    }

    @Override
    public void saveMessageUnlessErrors(
        long appId, long userId, AppPreviewMessageType type, String sourceHash, String content, Instant createdDate,
        Instant errorsCreatedAfter) {

        appPreviewMessageRepository.save(
            appId, userId, type.ordinal(), sourceHash, content, true, false, createdDate, errorsCreatedAfter);
    }
}
