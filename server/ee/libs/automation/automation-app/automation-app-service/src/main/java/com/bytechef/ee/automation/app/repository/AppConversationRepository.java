/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationSummary;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
public interface AppConversationRepository extends ListCrudRepository<AppConversation, Long> {

    @Query("""
        SELECT * FROM app_conversation
         WHERE last_message_date < :lastMessageBefore AND deletion_start_date IS NULL
         ORDER BY last_message_date, id
         LIMIT :limit
        """)
    List<AppConversation> findAllExpired(
        @Param("lastMessageBefore") Instant lastMessageBefore, @Param("limit") int limit);

    @Query("""
        SELECT * FROM app_conversation
         WHERE (app_instance_id IS NULL OR user_id IS NULL) AND deletion_start_date IS NULL
         ORDER BY id
         LIMIT :limit
        """)
    List<AppConversation> findAllOwnerless(@Param("limit") int limit);

    @Query("SELECT * FROM app_conversation WHERE deletion_start_date IS NOT NULL ORDER BY id")
    List<AppConversation> findAllPartlyDeleted();

    Optional<AppConversation> findByPublicId(String publicId);

    @Query("""
        SELECT * FROM app_conversation
         WHERE user_id = :userId AND app_instance_id = :appInstanceId AND agent_key = :agentKey
           AND agent_workflow_uuid = :agentWorkflowUuid AND deletion_start_date IS NULL
         ORDER BY last_message_date DESC, id DESC
         LIMIT 1
        """)
    Optional<AppConversation> findLatest(
        @Param("appInstanceId") long appInstanceId, @Param("userId") long userId, @Param("agentKey") String agentKey,
        @Param("agentWorkflowUuid") String agentWorkflowUuid);

    @Query("""
        SELECT public_id, last_message_date, running_message_id,
               (SELECT SUBSTRING(app_conversation_message.text, 1, 400) FROM app_conversation_message
                 WHERE app_conversation_message.conversation_id = app_conversation.id
                 ORDER BY app_conversation_message.id
                 LIMIT 1) AS first_text
          FROM app_conversation
         WHERE user_id = :userId AND app_instance_id = :appInstanceId AND agent_key = :agentKey
           AND deletion_start_date IS NULL
         ORDER BY last_message_date DESC, id DESC
         LIMIT :limit
        """)
    List<AppConversationSummary> findSummaries(
        @Param("appInstanceId") long appInstanceId, @Param("userId") long userId, @Param("agentKey") String agentKey,
        @Param("limit") int limit);

    @Modifying
    @Query("""
        UPDATE app_conversation SET user_id = NULL, version = version + 1
         WHERE id = :id AND user_id = :userId AND deletion_start_date IS NULL
        """)
    int clearUserId(@Param("id") long id, @Param("userId") long userId);

    @Modifying
    @Query("""
        UPDATE app_conversation SET running_message_id = NULL, version = version + 1
         WHERE running_message_id = :messageId
        """)
    int clearRunningMessage(@Param("messageId") long messageId);

    @Modifying
    @Query("""
        UPDATE app_conversation SET deletion_start_date = :deletionStartDate, version = version + 1
         WHERE id = :id AND version = :version AND deletion_start_date IS NULL AND running_message_id IS NULL
        """)
    int updateDeletionStartDate(
        @Param("id") long id, @Param("version") int version,
        @Param("deletionStartDate") Instant deletionStartDate);
}
