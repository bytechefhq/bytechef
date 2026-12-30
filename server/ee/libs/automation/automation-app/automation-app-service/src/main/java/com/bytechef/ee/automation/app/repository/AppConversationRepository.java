/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppConversation;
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
