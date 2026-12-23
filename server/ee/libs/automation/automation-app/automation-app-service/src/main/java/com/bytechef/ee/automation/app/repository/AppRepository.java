/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.App;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
public interface AppRepository extends AppLockRepository, ListCrudRepository<App, Long> {

    String SELECT_APPS = "SELECT app.*, project.workspace_id FROM app JOIN project ON project.id = app.project_id ";

    @Modifying
    @Query("""
        UPDATE app SET source_asset_file_id = NULL, version = version + 1
        WHERE source_asset_file_id = :assetFileId
        """)
    void clearSourceAssetFile(@Param("assetFileId") long assetFileId);

    boolean existsBySourceAssetFileId(long sourceAssetFileId);

    @Override
    @Query(SELECT_APPS + "ORDER BY app.id")
    List<App> findAll();

    @Override
    @Query(SELECT_APPS + "WHERE app.id IN (:ids) ORDER BY app.id")
    List<App> findAllById(@Param("ids") Iterable<Long> ids);

    @Query(SELECT_APPS + "WHERE app.project_id = :projectId ORDER BY app.name, app.id")
    List<App> findAllByProjectId(@Param("projectId") long projectId);

    @Query(SELECT_APPS + "WHERE app.project_id = :projectId AND app.removed_id = 0 ORDER BY app.name")
    List<App> findAllInDraftByProjectId(@Param("projectId") long projectId);

    @Query(SELECT_APPS + "WHERE project.workspace_id = :workspaceId AND app.removed_id = 0 ORDER BY app.name, app.id")
    List<App> findAllInDraftByWorkspaceId(@Param("workspaceId") long workspaceId);

    @Override
    @Query(SELECT_APPS + "WHERE app.id = :id")
    Optional<App> findById(@Param("id") Long id);

    @Query(SELECT_APPS + "WHERE app.project_id = :projectId AND app.uuid = :uuid")
    Optional<App> findByProjectIdAndUuid(@Param("projectId") long projectId, @Param("uuid") String uuid);

    @Query(SELECT_APPS + "WHERE app.project_id = :projectId AND app.name = :name AND app.removed_id = 0")
    Optional<App> findInDraftByProjectIdAndName(@Param("projectId") long projectId, @Param("name") String name);

    @Query("""
        SELECT DISTINCT app.project_id FROM app JOIN project ON project.id = app.project_id
        WHERE project.workspace_id = COALESCE(:workspaceId, project.workspace_id)
        """)
    List<Long> findProjectIds(@Param("workspaceId") @Nullable Long workspaceId);

    @Query("""
        SELECT DISTINCT project_id FROM app
        WHERE project_id IN (:projectIds) AND removed_id = 0 AND accepted_needs IS NOT NULL
        AND (kind = :standaloneKind OR (accepted_source_file IS NOT NULL AND accepted_source_hash IS NOT NULL))
        """)
    List<Long> findProjectIdsWithAcceptedContent(
        @Param("projectIds") Collection<Long> projectIds, @Param("standaloneKind") int standaloneKind);

    @Query("SELECT MIN(id) FROM app WHERE source_asset_file_id = :assetFileId AND removed_id = 0")
    Optional<Long> findSourceAppIdInDraft(@Param("assetFileId") long assetFileId);

    @Query("SELECT id FROM app WHERE id = :id FOR UPDATE")
    Optional<Long> lockApp(@Param("id") long id);
}
