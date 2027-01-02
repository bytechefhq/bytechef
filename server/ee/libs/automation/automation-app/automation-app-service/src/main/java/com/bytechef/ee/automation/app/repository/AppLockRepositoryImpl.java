/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import org.springframework.data.relational.core.dialect.Dialect;
import org.springframework.data.relational.core.dialect.H2Dialect;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppLockRepositoryImpl implements AppLockRepository {

    private final boolean h2;
    private final JdbcClient jdbcClient;

    AppLockRepositoryImpl(Dialect dialect, JdbcClient jdbcClient) {
        this.h2 = dialect instanceof H2Dialect;
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void lockProject(long projectId) {
        jdbcClient
            .sql(
                h2 ? "SELECT id FROM project WHERE id = :projectId FOR UPDATE"
                    : "SELECT id FROM project WHERE id = :projectId FOR NO KEY UPDATE")
            .param("projectId", projectId)
            .query()
            .listOfRows();
    }

    @Override
    public void lockSourceAssetFile(long assetFileId) {
        String sql = h2
            ? "SELECT id FROM asset_file WHERE id = :assetFileId FOR UPDATE"
            : """
                SELECT 1 FROM pg_advisory_xact_lock(
                    hashtext('app_source_asset_file'),
                    hashtext(current_schema() || ':' || CAST(:assetFileId AS TEXT)))
                """;

        jdbcClient.sql(sql)
            .param("assetFileId", assetFileId)
            .query()
            .listOfRows();
    }
}
