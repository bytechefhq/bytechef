/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppDeployment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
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
public interface AppDeploymentRepository extends ListCrudRepository<AppDeployment, Long> {

    boolean existsByAppInstanceIdAndStatus(long appInstanceId, int status);

    boolean existsByAppInstanceIdAndStatusIn(long appInstanceId, Collection<Integer> statuses);

    List<AppDeployment> findAllByAppInstanceIdOrderByIdDesc(long appInstanceId, Limit limit);

    List<AppDeployment> findAllByStatusInOrderById(Collection<Integer> statuses);

    @Query("""
        SELECT * FROM app_deployment WHERE id IN (
            SELECT id FROM (
                SELECT id, ROW_NUMBER() OVER (PARTITION BY app_instance_id ORDER BY id DESC) AS deployment_rank
                FROM app_deployment WHERE app_instance_id IN (:appInstanceIds)) ranked_app_deployment
            WHERE deployment_rank <= :limit)
        ORDER BY id DESC
        """)
    List<AppDeployment> findLatestByAppInstanceIds(
        @Param("appInstanceIds") Collection<Long> appInstanceIds, @Param("limit") int limit);

    Optional<AppDeployment> findFirstByAppInstanceIdAndStatusOrderByIdAsc(long appInstanceId, int status);

    Optional<AppDeployment> findFirstByAppInstanceIdAndStatusOrderByIdDesc(long appInstanceId, int status);

    @Query("""
        SELECT DISTINCT app_version_id FROM app_deployment
        WHERE app_version_id IN (:appVersionIds) AND (
            status IN (:statuses) OR EXISTS (
                SELECT 1 FROM app_instance WHERE app_instance.current_app_deployment_id = app_deployment.id))
        """)
    List<Long> findUsedAppVersionIds(
        @Param("appVersionIds") Collection<Long> appVersionIds, @Param("statuses") Collection<Integer> statuses);
}
