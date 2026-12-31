/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.ee.automation.app.repository.AppConversationFileRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
public class AppConversationFileServiceImpl implements AppConversationFileService {

    private final AppConversationFileRepository appConversationFileRepository;

    @SuppressFBWarnings("EI")
    public AppConversationFileServiceImpl(AppConversationFileRepository appConversationFileRepository) {
        this.appConversationFileRepository = appConversationFileRepository;
    }

    @Override
    public AppConversationFile create(AppConversationFile appConversationFile) {
        return appConversationFileRepository.save(appConversationFile);
    }

    @Override
    public void delete(long id) {
        appConversationFileRepository.deleteById(id);
    }

    @Override
    public boolean deleteUnsent(long id) {
        return appConversationFileRepository.deleteUnsent(id) == 1;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppConversationFile> fetchFile(String publicId, long appInstanceId, long userId) {
        return appConversationFileRepository.findByPublicIdAndAppInstanceIdAndUserId(publicId, appInstanceId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getConversationFiles(long conversationId, long afterId, int limit) {
        return appConversationFileRepository.findAllByConversationId(conversationId, afterId, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFileInfo> getFileInfos(Collection<Long> messageIds) {
        return messageIds.isEmpty() ? List.of() : appConversationFileRepository.findAllInfos(messageIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getFinishedRunFiles(long afterId, int limit) {
        return appConversationFileRepository.findAllFinishedRunFiles(afterId, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getMessageFiles(long messageId) {
        return appConversationFileRepository.findAllByMessageIdOrderById(messageId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getRunFiles(long conversationId, long answerId) {
        return appConversationFileRepository.findAllRunFiles(conversationId, answerId);
    }

    @Override
    @Transactional(readOnly = true)
    public long getTotalSize(long workspaceId, int environment) {
        return appConversationFileRepository.sumSize(workspaceId, environment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getUnsentFiles(Instant createdBefore, long afterId, int limit) {
        return appConversationFileRepository.findAllUnsent(createdBefore, afterId, limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppConversationFile> getUnsentFilesOfPerson(long appInstanceId, long userId) {
        return appConversationFileRepository.findAllUnsentOfPerson(appInstanceId, userId);
    }

    @Override
    public int send(Collection<String> publicIds, long messageId, long appInstanceId, long userId) {
        return publicIds.isEmpty()
            ? 0 : appConversationFileRepository.updateMessageId(publicIds, messageId, appInstanceId, userId);
    }

    @Override
    public void updateRunFile(long id, @Nullable FileEntry runFile) {
        appConversationFileRepository.updateRunFile(id, runFile);
    }
}
