/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.multi.pgvector;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.tenant.multi.sql.MultiTenantPgVectorDataSource;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
@Testcontainers
class PgVectorTenantPurgeContributorIntTest {

    @Container
    private static final PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>(
        DockerImageName.parse("pgvector/pgvector:pg16")
            .asCompatibleSubstituteFor("postgres"));

    @Test
    void testPurgeDropsOnlyTheSchemaOfTheTenant() throws Exception {
        try (HikariDataSource hikariDataSource = new HikariDataSource()) {
            hikariDataSource.setJdbcUrl(postgreSQLContainer.getJdbcUrl());
            hikariDataSource.setUsername(postgreSQLContainer.getUsername());
            hikariDataSource.setPassword(postgreSQLContainer.getPassword());

            JdbcTemplate jdbcTemplate = new JdbcTemplate(hikariDataSource);

            for (String tenantId : new String[] {
                "000001", "000002"
            }) {
                jdbcTemplate.execute("CREATE SCHEMA bytechef_vectorstore_" + tenantId);
                jdbcTemplate.execute("CREATE TABLE bytechef_vectorstore_" + tenantId + ".kb_vector_store (id INT)");
            }

            PgVectorTenantPurgeContributor pgVectorTenantPurgeContributor = new PgVectorTenantPurgeContributor(
                new JdbcTemplate(
                    new MultiTenantPgVectorDataSource(hikariDataSource, new TenantAccessGuard(() -> null))));

            for (int i = 0; i < 2; i++) {
                TenantAccessGuard.runAsTeardown(
                    () -> TenantContext.runWithTenantId(
                        "000001", () -> pgVectorTenantPurgeContributor.purge("000001")));
            }

            assertThat(
                jdbcTemplate.queryForList(
                    "SELECT schema_name FROM information_schema.schemata WHERE schema_name LIKE 'bytechef%'",
                    String.class)).containsExactly("bytechef_vectorstore_000002");
        }
    }
}
