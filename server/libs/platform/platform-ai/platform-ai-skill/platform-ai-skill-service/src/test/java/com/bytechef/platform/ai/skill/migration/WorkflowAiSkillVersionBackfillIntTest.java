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

package com.bytechef.platform.ai.skill.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import liquibase.exception.LiquibaseException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
class WorkflowAiSkillVersionBackfillIntTest extends AbstractWorkflowAiSkillVersionBackfillIntTest {

    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:14-alpine");

    @BeforeAll
    static void beforeAll() {
        POSTGRESQL_CONTAINER.start();
    }

    @AfterAll
    static void afterAll() {
        POSTGRESQL_CONTAINER.stop();
    }

    @Test
    void testOnlyTheGivenSchemaIsMigrated() throws LiquibaseException {
        createTenantSchema();

        runChangelog(tenantSchema);

        assertThat(findRecordedVersions(tenantSchema)).containsExactly("tenant-workflow:12:0:1200");
        assertThat(findRecordedVersions(defaultSchema)).isEmpty();
    }

    @Override
    protected Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(
            POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(), POSTGRESQL_CONTAINER.getPassword());

        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS tenant_1 CASCADE");
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }

        return connection;
    }
}
