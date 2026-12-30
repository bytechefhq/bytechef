/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.repository;

import com.bytechef.ee.embedded.workflow.execution.domain.AppEventDispatch;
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
public interface AppEventDispatchRepository extends ListCrudRepository<AppEventDispatch, Long> {

    @Query("""
        SELECT app_event_dispatch.*
        FROM app_event_dispatch
        JOIN job ON job.id = app_event_dispatch.job_id
        WHERE job.status = :jobStatus AND app_event_dispatch.start_requested_date < :startRequestedBefore
        ORDER BY app_event_dispatch.start_requested_date, app_event_dispatch.id
        LIMIT :limit
        """)
    List<AppEventDispatch> findAllByJobStatusAndStartRequestedDateBefore(
        @Param("jobStatus") int jobStatus, @Param("startRequestedBefore") Instant startRequestedBefore,
        @Param("limit") int limit);

    Optional<AppEventDispatch> findByAppEventRequestIdAndTypeAndJobPrincipalIdAndWorkflowUuidAndTriggerName(
        long appEventRequestId, int type, long jobPrincipalId, String workflowUuid, String triggerName);

    @Modifying
    @Query("UPDATE app_event_dispatch SET start_requested_date = :startRequestedDate WHERE id = :id")
    int updateStartRequestedDate(@Param("id") long id, @Param("startRequestedDate") Instant startRequestedDate);
}
