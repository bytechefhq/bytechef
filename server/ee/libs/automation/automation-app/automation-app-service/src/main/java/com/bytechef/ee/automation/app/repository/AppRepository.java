/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.App;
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
public interface AppRepository extends ListCrudRepository<App, Long> {

    @Modifying
    @Query("""
        UPDATE app SET source_asset_file_id = NULL, accepted_source_hash = NULL, version = version + 1
        WHERE source_asset_file_id = :assetFileId
        """)
    void clearSourceAssetFile(@Param("assetFileId") long assetFileId);

    @Modifying
    @Query("""
        UPDATE app SET source_asset_file_id = NULL, accepted_source_hash = NULL, version = version + 1
        WHERE workspace_id = :workspaceId AND source_asset_file_id IS NOT NULL
        """)
    void clearSourceAssetFiles(@Param("workspaceId") long workspaceId);

    boolean existsBySourceAssetFileId(long sourceAssetFileId);

    List<App> findAllByWorkspaceIdOrderByName(long workspaceId);

    Optional<App> findByUuid(String uuid);

    Optional<App> findByWorkspaceIdAndName(long workspaceId, String name);

    @Query("SELECT id FROM app WHERE id = :id FOR UPDATE")
    Optional<Long> lockApp(@Param("id") long id);

    @Query("SELECT id FROM app WHERE id = :id FOR KEY SHARE")
    Optional<Long> lockAppReference(@Param("id") long id);

    @Query("""
        SELECT 1 FROM pg_advisory_xact_lock(
            hashtext('app_source_asset_file'), hashtext(current_schema() || ':' || CAST(:assetFileId AS TEXT)))
        """)
    int lockSourceAssetFile(@Param("assetFileId") long assetFileId);
}
