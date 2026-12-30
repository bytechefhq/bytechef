/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.repository;

import com.bytechef.ee.embedded.workflow.execution.domain.AppEventRequest;
import java.time.Instant;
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
public interface AppEventRequestRepository extends ListCrudRepository<AppEventRequest, Long> {

    @Modifying
    @Query("""
        DELETE FROM app_event_request
        WHERE last_used_date < :lastUsedBefore
          AND NOT EXISTS (
            SELECT 1 FROM app_event_dispatch
            JOIN job ON job.id = app_event_dispatch.job_id
            WHERE app_event_dispatch.app_event_request_id = app_event_request.id
              AND job.status = :createdStatus)
        """)
    int deleteAllLastUsedBeforeWithoutJobStatus(
        @Param("lastUsedBefore") Instant lastUsedBefore, @Param("createdStatus") int createdStatus);

    Optional<AppEventRequest> findByConnectedUserIdAndAppEventIdAndIdempotencyKey(
        long connectedUserId, long appEventId, String idempotencyKey);

    @Modifying
    @Query("UPDATE app_event_request SET last_used_date = :lastUsedDate WHERE id = :id")
    int updateLastUsedDate(@Param("id") long id, @Param("lastUsedDate") Instant lastUsedDate);
}
