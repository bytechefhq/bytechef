/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.workflow.execution.repository;

import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface TriggerDeliveryRepository extends ListCrudRepository<TriggerDelivery, Long> {

    @Modifying
    @Query("""
        DELETE FROM trigger_delivery
        WHERE created_date < :createdBefore AND NOT EXISTS (
            SELECT 1
            FROM trigger_execution_job
            JOIN job ON job.id = trigger_execution_job.job_id
            WHERE trigger_execution_job.trigger_execution_id = trigger_delivery.trigger_execution_id
                AND job.status = :jobStatus)
        """)
    int deleteAllByCreatedDateBeforeAndNoneWithJobStatus(
        @Param("createdBefore") Instant createdBefore, @Param("jobStatus") int jobStatus);

    @Query("""
        SELECT trigger_delivery.*
        FROM trigger_delivery
        WHERE trigger_delivery.start_requested_date < :startRequestedBefore
            AND trigger_delivery.trigger_execution_id IN (
                SELECT trigger_execution_job.trigger_execution_id
                FROM trigger_execution_job
                JOIN job ON job.id = trigger_execution_job.job_id
                WHERE job.status = :jobStatus)
        ORDER BY trigger_delivery.start_requested_date, trigger_delivery.id
        LIMIT :limit
        """)
    List<TriggerDelivery> findAllByJobStatusAndStartRequestedDateBefore(
        @Param("jobStatus") int jobStatus, @Param("startRequestedBefore") Instant startRequestedBefore,
        @Param("limit") int limit);

    Optional<TriggerDelivery> findByWorkflowExecutionIdAndDeliveryId(String workflowExecutionId, String deliveryId);

    @Modifying
    @Query("UPDATE trigger_delivery SET start_requested_date = :startRequestedDate WHERE id = :id")
    int updateStartRequestedDate(@Param("id") long id, @Param("startRequestedDate") Instant startRequestedDate);
}
