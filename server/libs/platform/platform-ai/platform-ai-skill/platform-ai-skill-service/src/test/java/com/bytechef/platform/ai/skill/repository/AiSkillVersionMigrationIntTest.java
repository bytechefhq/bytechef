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

package com.bytechef.platform.ai.skill.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
class AiSkillVersionMigrationIntTest {

    private static final String AI_SKILL_VERSION_CHANGELOG_FILE =
        "config/liquibase/changelog/ai/skill/20261230000001_ai_skill_version.xml";
    private static final String BACKFILL_CHANGELOG_FILE =
        "config/liquibase/changelog/ai/skill/20261230000002_workflow_ai_skill_version_backfill.xml";
    private static final String CREATE_AI_SKILL_TABLE_SQL =
        "CREATE TABLE ai_skill (id BIGINT PRIMARY KEY, name VARCHAR(256) NOT NULL, description TEXT, " +
            "skill_file TEXT NOT NULL, created_date TIMESTAMP NOT NULL, created_by VARCHAR(50) NOT NULL, " +
            "last_modified_date TIMESTAMP NOT NULL, last_modified_by VARCHAR(50) NOT NULL, version BIGINT NOT NULL)";
    private static final String INSERT_AI_SKILL_SQL =
        "INSERT INTO ai_skill (id, name, description, skill_file, created_date, created_by, last_modified_date, " +
            "last_modified_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String H2 = "h2";
    private static final String POSTGRESQL_14 = "postgres:14-alpine";

    private static final LocalDateTime CREATED_DATE = LocalDateTime.of(2026, 1, 2, 3, 4, 5);
    private static final LocalDateTime FIRST_LAST_MODIFIED_DATE = LocalDateTime.of(2026, 2, 3, 4, 5, 6);
    private static final LocalDateTime SECOND_LAST_MODIFIED_DATE = LocalDateTime.of(2026, 3, 4, 5, 6, 7);

    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>(POSTGRESQL_14);

    private Connection connection;

    @BeforeAll
    static void beforeAll() {
        POSTGRESQL_CONTAINER.start();
    }

    @AfterAll
    static void afterAll() {
        POSTGRESQL_CONTAINER.stop();
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, H2
    })
    void testExistingSkillsGetVersionOne(String databaseName) throws Exception {
        connect(databaseName);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        jdbcTemplate.execute(CREATE_AI_SKILL_TABLE_SQL);

        jdbcTemplate.update(
            INSERT_AI_SKILL_SQL, 1L, "first", "first description", "first file", Timestamp.valueOf(CREATED_DATE),
            "creator", Timestamp.valueOf(FIRST_LAST_MODIFIED_DATE), "first editor", 3);
        jdbcTemplate.update(
            INSERT_AI_SKILL_SQL, 2L, "second", null, "second file", Timestamp.valueOf(CREATED_DATE), "creator",
            Timestamp.valueOf(SECOND_LAST_MODIFIED_DATE), "second editor", 0);

        runChangelog(AI_SKILL_VERSION_CHANGELOG_FILE);

        List<VersionRow> versionRows = jdbcTemplate.query(
            "SELECT ai_skill_id, version, name, description, skill_file, content_hash, restored_from_version, " +
                "deleted, created_by, created_date FROM ai_skill_version ORDER BY ai_skill_id",
            (resultSet, rowNumber) -> new VersionRow(
                resultSet.getLong("ai_skill_id"), resultSet.getInt("version"), resultSet.getString("name"),
                resultSet.getString("description"), resultSet.getString("skill_file"),
                resultSet.getString("content_hash"), resultSet.getObject("restored_from_version", Integer.class),
                resultSet.getBoolean("deleted"), resultSet.getString("created_by"),
                resultSet.getTimestamp("created_date")
                    .toLocalDateTime()));

        assertThat(versionRows).containsExactly(
            new VersionRow(
                1L, 1, "first", "first description", "first file", null, null, false, "first editor",
                FIRST_LAST_MODIFIED_DATE),
            new VersionRow(
                2L, 1, "second", null, "second file", null, null, false, "second editor",
                SECOND_LAST_MODIFIED_DATE));
        assertThat(jdbcTemplate.queryForList("SELECT deleted FROM ai_skill ORDER BY id", Boolean.class))
            .containsExactly(false, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, H2
    })
    void testPublishedWorkflowsUseVersionOneOfTheirSkills(String databaseName) throws Exception {
        connect(databaseName);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        jdbcTemplate.execute(CREATE_AI_SKILL_TABLE_SQL);
        jdbcTemplate.execute(
            "CREATE TABLE workflow (id VARCHAR(256) PRIMARY KEY, definition TEXT NOT NULL, format INT NOT NULL)");
        jdbcTemplate.execute(
            "CREATE TABLE project_version (project_id BIGINT NOT NULL, version INT NOT NULL, status INT NOT NULL)");
        jdbcTemplate.execute(
            "CREATE TABLE project_workflow (project_id BIGINT NOT NULL, project_version INT NOT NULL, " +
                "workflow_id VARCHAR(256) NOT NULL)");

        jdbcTemplate.update(
            INSERT_AI_SKILL_SQL, 1L, "first", "first description", "first file", Timestamp.valueOf(CREATED_DATE),
            "creator", Timestamp.valueOf(FIRST_LAST_MODIFIED_DATE), "first editor", 3);
        jdbcTemplate.update(
            "INSERT INTO workflow (id, definition, format) VALUES ('workflow-1', ?, 0)",
            """
                {
                    "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}],
                    "tasks": [{"name": "claudeCode_1", "type": "claudeCode/v1/chat", "parameters": {"skills": [1]}}]
                }
                """);
        jdbcTemplate.update("INSERT INTO project_version (project_id, version, status) VALUES (1, 1, 1)");
        jdbcTemplate.update(
            "INSERT INTO project_workflow (project_id, project_version, workflow_id) VALUES (1, 1, 'workflow-1')");

        runChangelog(AI_SKILL_VERSION_CHANGELOG_FILE);
        runChangelog(BACKFILL_CHANGELOG_FILE);

        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT ai_skill_version.version FROM workflow_ai_skill_version JOIN ai_skill_version " +
                    "ON ai_skill_version.id = workflow_ai_skill_version.ai_skill_version_id " +
                    "WHERE workflow_id = 'workflow-1' AND workflow_ai_skill_version.ai_skill_id = 1 " +
                    "AND pinned_version = 0",
                Integer.class))
                    .isEqualTo(1);
    }

    private void connect(String databaseName) throws SQLException {
        if (H2.equals(databaseName)) {
            DataSource dataSource = new H2DataSourceConfiguration().dataSource();

            connection = dataSource.getConnection();
        } else {
            connection = DriverManager.getConnection(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword());

            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA public CASCADE");
                statement.execute("CREATE SCHEMA public");
            }
        }
    }

    private void runChangelog(String changelogFile) throws LiquibaseException {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, changelogFile)
            .execute();
    }

    private record VersionRow(
        long aiSkillId, int version, String name, String description, String skillFile, String contentHash,
        Integer restoredFromVersion, boolean deleted, String createdBy, LocalDateTime createdDate) {
    }
}
