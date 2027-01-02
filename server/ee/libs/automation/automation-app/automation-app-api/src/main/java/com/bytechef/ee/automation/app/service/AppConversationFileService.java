/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConversationFileService {

    AppConversationFile create(AppConversationFile appConversationFile);

    void delete(long id);

    boolean deleteUnsent(long id);

    Optional<AppConversationFile> fetchFile(String publicId, long appInstanceId, long userId);

    List<AppConversationFile> getConversationFiles(long conversationId, long afterId, int limit);

    List<AppConversationFileInfo> getFileInfos(Collection<Long> messageIds);

    List<AppConversationFile> getFinishedRunFiles(long afterId, int limit);

    List<AppConversationFile> getMessageFiles(long messageId);

    List<AppConversationFile> getRunFiles(long conversationId, long answerId);

    long getTotalSize(long workspaceId, int environment);

    List<AppConversationFile> getUnsentFiles(Instant createdBefore, long afterId, int limit);

    List<AppConversationFile> getUnsentFilesOfPerson(long appInstanceId, long userId);

    int send(Collection<String> publicIds, long messageId, long appInstanceId, long userId);

    void updateRunFile(long id, @Nullable FileEntry runFile);
}
