/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppConversationRequest;
import java.time.Instant;
import java.util.Collection;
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
public interface AppConversationRequestRepository extends ListCrudRepository<AppConversationRequest, Long> {

    boolean existsByMessageIdAndFingerprint(long messageId, String fingerprint);

    @Query("SELECT * FROM app_conversation_request WHERE message_id IN (:messageIds) ORDER BY id")
    List<AppConversationRequest> findAllByMessageIds(@Param("messageIds") Collection<Long> messageIds);

    Optional<AppConversationRequest> findByMessageIdAndPublicId(long messageId, String publicId);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET state = :state, closed_date = :closedDate
         WHERE message_id = :messageId AND state = 0
        """)
    int updateAllOpen(
        @Param("messageId") long messageId, @Param("state") int state, @Param("closedDate") Instant closedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET closed_date = :closedDate,
               state = CASE WHEN expires_date IS NOT NULL AND expires_date <= :closedDate THEN 4 ELSE 5 END
         WHERE message_id = :messageId AND state = 0 AND created_date < :openedBefore
        """)
    int updateAllOpenBefore(
        @Param("messageId") long messageId, @Param("openedBefore") Instant openedBefore,
        @Param("closedDate") Instant closedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET closed_date = :closedDate,
               state = CASE WHEN expires_date IS NOT NULL AND expires_date <= :closedDate THEN 4 ELSE 5 END
         WHERE message_id = :messageId AND state = 0 AND fingerprint = :fingerprint
        """)
    int updateOpen(
        @Param("messageId") long messageId, @Param("fingerprint") String fingerprint,
        @Param("closedDate") Instant closedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET closed_date = :closedDate,
               state = CASE WHEN expires_date IS NOT NULL AND expires_date <= :closedDate THEN 4 ELSE 5 END
         WHERE message_id = :messageId AND state = 0 AND fingerprint <> :fingerprint
        """)
    int updateOthersOpen(
        @Param("messageId") long messageId, @Param("fingerprint") String fingerprint,
        @Param("closedDate") Instant closedDate);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET state = 0, closed_date = NULL
         WHERE message_id = :messageId AND fingerprint = :fingerprint AND state IN (1, 2, 3)
           AND closed_date < :decidedBefore
        """)
    int updateDecidedReopened(
        @Param("messageId") long messageId, @Param("fingerprint") String fingerprint,
        @Param("decidedBefore") Instant decidedBefore);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET state = 0, decider = :decider, closed_date = NULL
         WHERE id = :id AND state = :fromState
        """)
    int updateReopened(@Param("id") long id, @Param("fromState") int fromState, @Param("decider") int decider);

    @Modifying
    @Query("""
        UPDATE app_conversation_request SET state = :toState, closed_date = :closedDate
         WHERE id = :id AND state = :fromState
        """)
    int updateState(
        @Param("id") long id, @Param("fromState") int fromState, @Param("toState") int toState,
        @Param("closedDate") Instant closedDate);
}
