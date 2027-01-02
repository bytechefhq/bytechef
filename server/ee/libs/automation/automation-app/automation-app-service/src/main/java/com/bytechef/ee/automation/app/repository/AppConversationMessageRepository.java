/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppConversationMessage;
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
public interface AppConversationMessageRepository extends ListCrudRepository<AppConversationMessage, Long> {

    @Query("""
        SELECT COUNT(*) FROM app_conversation_message
          JOIN app_conversation ON app_conversation.id = app_conversation_message.conversation_id
         WHERE app_conversation_message.state = 0 AND app_conversation.user_id = :userId
           AND NOT EXISTS (
               SELECT 1 FROM app_conversation_request
                WHERE app_conversation_request.message_id = app_conversation_message.id
                  AND app_conversation_request.state = 0)
        """)
    int countRunningByUserId(@Param("userId") long userId);

    @Modifying
    @Query("DELETE FROM app_conversation_message WHERE conversation_id = :conversationId")
    int deleteAllByConversationId(@Param("conversationId") long conversationId);

    @Query("SELECT * FROM app_conversation_message WHERE state = 0 ORDER BY created_date, id")
    List<AppConversationMessage> findAllRunning();

    Optional<AppConversationMessage> findByConversationIdAndClientMessageId(
        long conversationId, String clientMessageId);

    Optional<AppConversationMessage> findByJobId(long jobId);

    @Query("""
        SELECT * FROM app_conversation_message
         WHERE conversation_id = :conversationId
         ORDER BY id DESC
         LIMIT :limit
        """)
    List<AppConversationMessage> findNewest(
        @Param("conversationId") long conversationId, @Param("limit") int limit);

    @Query("""
        SELECT MAX(id) FROM app_conversation_message
         WHERE conversation_id = :conversationId AND id < :answerId AND role = 0
        """)
    Optional<Long> findQuestionId(@Param("conversationId") long conversationId, @Param("answerId") long answerId);

    @Modifying
    @Query("""
        UPDATE app_conversation_message SET end_reason = :endReason
         WHERE id = :id AND state = 0 AND end_reason IS NULL
        """)
    int updateEndReason(@Param("id") long id, @Param("endReason") int endReason);

    @Modifying
    @Query("""
        UPDATE app_conversation_message SET job_id = :jobId
         WHERE id = :id AND state = 0 AND end_reason IS NULL AND job_id IS NULL
        """)
    int updateJobId(@Param("id") long id, @Param("jobId") long jobId);

    @Modifying
    @Query("UPDATE app_conversation_message SET last_waited_date = :lastWaitedDate WHERE id = :id AND state = 0")
    int updateLastWaitedDate(@Param("id") long id, @Param("lastWaitedDate") Instant lastWaitedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_message
           SET text = :text, paused_text_length = :pausedTextLength, heartbeat_date = :heartbeatDate
         WHERE id = :id AND state = 0
        """)
    int updatePausedText(
        @Param("id") long id, @Param("text") String text, @Param("pausedTextLength") int pausedTextLength,
        @Param("heartbeatDate") Instant heartbeatDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_message SET state = :state, finished_date = :finishedDate,
               end_reason = CASE WHEN :state = 1 AND end_reason <> 4 THEN NULL ELSE end_reason END
         WHERE id = :id AND state = 0
        """)
    int updateState(@Param("id") long id, @Param("state") int state, @Param("finishedDate") Instant finishedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_message SET state = :state, text = :text, finished_date = :finishedDate,
               end_reason = CASE WHEN :state = 1 AND end_reason <> 4 THEN NULL ELSE end_reason END
         WHERE id = :id AND state = 0
        """)
    int updateStateAndText(
        @Param("id") long id, @Param("state") int state, @Param("text") String text,
        @Param("finishedDate") Instant finishedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_message SET text = :text, heartbeat_date = :heartbeatDate
         WHERE id = :id AND state = 0
        """)
    int updateText(
        @Param("id") long id, @Param("text") String text, @Param("heartbeatDate") Instant heartbeatDate);
}
