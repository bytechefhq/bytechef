/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppInstance;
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
public interface AppInstanceRepository extends ListCrudRepository<AppInstance, Long> {

    String SELECT_APP_INSTANCES = """
        SELECT app_instance.*, project.workspace_id, project.id AS project_id,
            CAST(project.uuid AS VARCHAR(36)) AS project_uuid,
            COALESCE(project_deployment.environment, 0) AS environment,
            COALESCE(project_deployment.name, 'Preview') AS name,
            COALESCE(project_deployment.enabled, TRUE) AS project_deployment_enabled,
            project_deployment.project_version,
            CASE WHEN app_instance.project_deployment_id IS NULL THEN app.removed_id = 0
                ELSE EXISTS (
                    SELECT 1 FROM app_version
                    WHERE app_version.app_id = app_instance.app_id
                        AND app_version.project_version = project_deployment.project_version)
            END AS in_version
        FROM app_instance
        JOIN app ON app.id = app_instance.app_id
        JOIN project ON project.id = app.project_id
        LEFT JOIN project_deployment ON project_deployment.id = app_instance.project_deployment_id
        """;

    @Override
    @Query(SELECT_APP_INSTANCES + "ORDER BY app_instance.id")
    List<AppInstance> findAll();

    @Override
    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.id IN (:ids) ORDER BY app_instance.id")
    List<AppInstance> findAllById(@Param("ids") Iterable<Long> ids);

    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.app_id = :appId ORDER BY app_instance.id")
    List<AppInstance> findAllByAppIdOrderById(@Param("appId") long appId);

    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.app_id IN (:appIds) ORDER BY app_instance.id")
    List<AppInstance> findAllByAppIdInOrderById(@Param("appIds") Collection<Long> appIds);

    @Query(SELECT_APP_INSTANCES + """
        WHERE app_instance.deployment_connection_id = :deploymentConnectionId ORDER BY app_instance.id
        """)
    List<AppInstance> findAllByDeploymentConnectionIdOrderById(
        @Param("deploymentConnectionId") long deploymentConnectionId);

    @Query(SELECT_APP_INSTANCES + "WHERE app.project_id = :projectId ORDER BY app_instance.id")
    List<AppInstance> findAllByProjectIdOrderById(@Param("projectId") long projectId);

    @Query(SELECT_APP_INSTANCES + """
        WHERE app_instance.project_deployment_id = :projectDeploymentId ORDER BY app_instance.id
        """)
    List<AppInstance> findAllByProjectDeploymentIdOrderById(@Param("projectDeploymentId") long projectDeploymentId);

    @Query(SELECT_APP_INSTANCES + """
        WHERE project.workspace_id = :workspaceId AND COALESCE(project_deployment.environment, 0) = :environment
        ORDER BY app_instance.id
        """)
    List<AppInstance> findAllByWorkspaceIdAndEnvironmentOrderById(
        @Param("workspaceId") long workspaceId, @Param("environment") int environment);

    @Query(SELECT_APP_INSTANCES + """
        WHERE app_instance.app_id = :appId AND app_instance.project_deployment_id = :projectDeploymentId
        """)
    Optional<AppInstance> findByAppIdAndProjectDeploymentId(
        @Param("appId") long appId, @Param("projectDeploymentId") long projectDeploymentId);

    @Override
    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.id = :id")
    Optional<AppInstance> findById(@Param("id") Long id);

    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.app_id = :appId AND app_instance.project_deployment_id IS NULL")
    Optional<AppInstance> findPreviewByAppId(@Param("appId") long appId);

    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.secret_key_hash = :secretKeyHash")
    Optional<AppInstance> findBySecretKeyHash(@Param("secretKeyHash") String secretKeyHash);

    @Query(SELECT_APP_INSTANCES + "WHERE app_instance.uuid = :uuid")
    Optional<AppInstance> findByUuid(@Param("uuid") String uuid);

    @Query("SELECT id FROM app_instance WHERE id = :appInstanceId FOR UPDATE")
    Optional<Long> lockAppInstance(@Param("appInstanceId") long appInstanceId);

    @Modifying
    @Query("""
        UPDATE app_instance SET secret_key_last_used_date = :now
        WHERE id = :id
            AND (secret_key_last_used_date IS NULL OR secret_key_last_used_date < CAST(:cutoff AS TIMESTAMP))
        """)
    int touchSecretKeyLastUsedDate(@Param("id") long id, @Param("now") Instant now, @Param("cutoff") Instant cutoff);
}
