/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.file.storage.domain.FileEntry;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AppConversationFileRepository extends ListCrudRepository<AppConversationFile, Long> {

    @Modifying
    @Query("DELETE FROM app_conversation_file WHERE id = :id AND message_id IS NULL")
    int deleteUnsent(@Param("id") long id);

    @Query("""
        SELECT app_conversation_file.* FROM app_conversation_file
          JOIN app_conversation_message ON app_conversation_message.id = app_conversation_file.message_id
         WHERE app_conversation_message.conversation_id = :conversationId AND app_conversation_file.id > :afterId
         ORDER BY app_conversation_file.id
         LIMIT :limit
        """)
    List<AppConversationFile> findAllByConversationId(
        @Param("conversationId") long conversationId, @Param("afterId") long afterId, @Param("limit") int limit);

    List<AppConversationFile> findAllByMessageIdOrderById(long messageId);

    @Query("""
        SELECT app_conversation_file.* FROM app_conversation_file
          JOIN app_conversation_message ON app_conversation_message.id = app_conversation_file.message_id
          JOIN app_conversation ON app_conversation.id = app_conversation_message.conversation_id
         WHERE app_conversation_file.run_file IS NOT NULL AND app_conversation.running_message_id IS NULL
           AND app_conversation_file.id > :afterId
         ORDER BY app_conversation_file.id
         LIMIT :limit
        """)
    List<AppConversationFile> findAllFinishedRunFiles(@Param("afterId") long afterId, @Param("limit") int limit);

    @Query("""
        SELECT public_id, message_id, name, size, type FROM app_conversation_file
         WHERE message_id IN (:messageIds)
         ORDER BY id
        """)
    List<AppConversationFileInfo> findAllInfos(@Param("messageIds") Collection<Long> messageIds);

    @Query("""
        SELECT app_conversation_file.* FROM app_conversation_file
          JOIN app_conversation_message ON app_conversation_message.id = app_conversation_file.message_id
         WHERE app_conversation_message.conversation_id = :conversationId
           AND app_conversation_message.id < :answerId AND app_conversation_file.run_file IS NOT NULL
         ORDER BY app_conversation_file.id
        """)
    List<AppConversationFile> findAllRunFiles(
        @Param("conversationId") long conversationId, @Param("answerId") long answerId);

    @Query("""
        SELECT * FROM app_conversation_file
         WHERE message_id IS NULL AND created_date < :createdBefore AND id > :afterId
         ORDER BY id
         LIMIT :limit
        """)
    List<AppConversationFile> findAllUnsent(
        @Param("createdBefore") Instant createdBefore, @Param("afterId") long afterId, @Param("limit") int limit);

    @Query("""
        SELECT * FROM app_conversation_file
         WHERE app_instance_id = :appInstanceId AND user_id = :userId AND message_id IS NULL
         ORDER BY id
        """)
    List<AppConversationFile> findAllUnsentOfPerson(
        @Param("appInstanceId") long appInstanceId, @Param("userId") long userId);

    Optional<AppConversationFile> findByPublicIdAndAppInstanceIdAndUserId(
        String publicId, long appInstanceId, long userId);

    @Query("""
        SELECT COALESCE(SUM(size), 0) FROM app_conversation_file
         WHERE workspace_id = :workspaceId AND environment = :environment
        """)
    long sumSize(@Param("workspaceId") long workspaceId, @Param("environment") int environment);

    @Modifying
    @Query("""
        UPDATE app_conversation_file SET message_id = :messageId
         WHERE public_id IN (:publicIds) AND app_instance_id = :appInstanceId AND user_id = :userId
           AND message_id IS NULL
        """)
    int updateMessageId(
        @Param("publicIds") Collection<String> publicIds, @Param("messageId") long messageId,
        @Param("appInstanceId") long appInstanceId, @Param("userId") long userId);

    @Modifying
    @Query("UPDATE app_conversation_file SET run_file = :runFile WHERE id = :id")
    int updateRunFile(@Param("id") long id, @Param("runFile") @Nullable FileEntry runFile);
}
