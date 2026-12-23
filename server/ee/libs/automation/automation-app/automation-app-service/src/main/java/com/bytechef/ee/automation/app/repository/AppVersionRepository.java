/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppVersion;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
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
public interface AppVersionRepository extends ListCrudRepository<AppVersion, Long> {

    boolean existsByAppId(long appId);

    List<AppVersion> findAllByAppIdAndSourceFileIsNotNull(long appId);

    List<AppVersion> findAllByAppIdOrderByProjectVersionDesc(long appId);

    @Query("""
        SELECT app_version.* FROM app_version
        WHERE EXISTS (
            SELECT 1 FROM app_instance
            JOIN project_deployment ON project_deployment.id = app_instance.project_deployment_id
            WHERE app_instance.app_id = app_version.app_id
                AND project_deployment.project_version = app_version.project_version
                AND app_instance.id IN (:appInstanceIds))
        ORDER BY app_version.id
        """)
    List<AppVersion> findAllDeployed(@Param("appInstanceIds") Collection<Long> appInstanceIds);

    @Query("""
        SELECT app_version.* FROM app_version JOIN app ON app.id = app_version.app_id
        WHERE app.project_id = :projectId AND app_version.project_version = :projectVersion
        ORDER BY app_version.app_id
        """)
    List<AppVersion> findAllByProjectIdAndProjectVersion(
        @Param("projectId") long projectId, @Param("projectVersion") int projectVersion);

    Optional<AppVersion> findByAppIdAndProjectVersion(long appId, int projectVersion);

    Optional<AppVersion> findFirstByAppIdOrderByProjectVersionDesc(long appId);
}
