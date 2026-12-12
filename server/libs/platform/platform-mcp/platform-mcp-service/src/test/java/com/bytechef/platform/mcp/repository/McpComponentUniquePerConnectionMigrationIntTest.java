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

package com.bytechef.platform.mcp.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Map;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_JDBC")
class McpComponentUniquePerConnectionMigrationIntTest {

    private static final String CHANGELOG_FILE =
        "config/liquibase/changelog/platform/mcp/20261129000001_platform_mcp_component_unique_per_connection.xml";
    private static final String CONSTRAINT_NAME = "uk_mcp_component_name_version_server_connection";
    private static final String CREATE_MCP_COMPONENT_TABLE_SQL =
        "CREATE TABLE mcp_component (id BIGSERIAL PRIMARY KEY, mcp_server_id BIGINT NOT NULL, " +
            "connection_id BIGINT, component_name VARCHAR(256) NOT NULL, component_version INT NOT NULL, " +
            "CONSTRAINT uk_mcp_component_name_version_server UNIQUE (component_name, component_version, " +
            "mcp_server_id))";
    private static final String RELEASED_CHANGELOG_FILE =
        "liquibase/released/20261129000001_platform_mcp_component_unique_per_connection.xml";
    private static final String RELEASED_CHECKSUM = "9:c6736605faf9916a5b901152f423fa84";

    private static final String POSTGRESQL_14 = "postgres:14-alpine";
    private static final String POSTGRESQL_16 = "postgres:16-alpine";

    private static final Map<String, PostgreSQLContainer<?>> POSTGRESQL_CONTAINERS = Map.of(
        POSTGRESQL_14, new PostgreSQLContainer<>(POSTGRESQL_14), POSTGRESQL_16,
        new PostgreSQLContainer<>(POSTGRESQL_16));

    private Connection connection;

    @BeforeAll
    static void beforeAll() {
        for (PostgreSQLContainer<?> postgreSQLContainer : POSTGRESQL_CONTAINERS.values()) {
            postgreSQLContainer.start();
        }
    }

    @AfterAll
    static void afterAll() {
        for (PostgreSQLContainer<?> postgreSQLContainer : POSTGRESQL_CONTAINERS.values()) {
            postgreSQLContainer.stop();
        }
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testASecondEntryOfTheSameComponentWithoutConnectionIsRejected(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(CHANGELOG_FILE);

        insertMcpComponent(null);

        assertThatThrownBy(() -> insertMcpComponent(null))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testEachConnectionGetsOneEntryOfTheSameComponent(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(CHANGELOG_FILE);

        insertMcpComponent(null);
        insertMcpComponent(1050L);
        insertMcpComponent(1051L);

        assertThat(countMcpComponents()).isEqualTo(3);

        assertThatThrownBy(() -> insertMcpComponent(1050L))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
    }

    @Test
    void testAPostgreSQL14DatabaseThatFailedOnTheReleasedChangesetFinishesTheUpgrade() throws Exception {
        connectToPostgreSQL(POSTGRESQL_14);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        assertThatThrownBy(() -> runChangelog(RELEASED_CHANGELOG_FILE))
            .rootCause()
            .hasMessageContaining("syntax error at or near \"NULLS\"");

        runChangelog(CHANGELOG_FILE);

        assertThat(selectExecType("20261129000001-1")).isEqualTo("EXECUTED");
        assertThat(selectExecType("20261129000001-2")).isEqualTo("MARK_RAN");
        assertThat(selectExecType("20261129000001-4")).isEqualTo("EXECUTED");

        insertMcpComponent(null);

        assertThatThrownBy(() -> insertMcpComponent(null))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
    }

    @Test
    void testAPostgreSQL15DatabaseThatRanTheReleasedChangesetKeepsTheConstraint() throws Exception {
        connectToPostgreSQL(POSTGRESQL_16);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(RELEASED_CHANGELOG_FILE);
        runChangelog(CHANGELOG_FILE);

        assertThat(selectExecType("20261129000001-2")).isEqualTo("EXECUTED");
        assertThat(selectExecType("20261129000001-4")).isEqualTo("MARK_RAN");
        assertThat(countUniqueConstraints()).isEqualTo(1);

        insertMcpComponent(null);

        assertThatThrownBy(() -> insertMcpComponent(null))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
    }

    @Test
    void testPostgreSQL14GetsAUniqueIndexInsteadOfTheConstraint() throws Exception {
        connectToPostgreSQL(POSTGRESQL_14);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(CHANGELOG_FILE);

        assertThat(selectExecType("20261129000001-2")).isEqualTo("MARK_RAN");
        assertThat(selectExecType("20261129000001-4")).isEqualTo("EXECUTED");
        assertThat(countUniqueConstraints()).isZero();
    }

    @Test
    void testPostgreSQL15AndLaterKeepTheConstraint() throws Exception {
        connectToPostgreSQL(POSTGRESQL_16);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(CHANGELOG_FILE);

        assertThat(selectExecType("20261129000001-2")).isEqualTo("EXECUTED");
        assertThat(selectExecType("20261129000001-4")).isEqualTo("MARK_RAN");
        assertThat(countUniqueConstraints()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testTheReleasedChangesetKeepsItsChecksum(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_MCP_COMPONENT_TABLE_SQL);

        runChangelog(CHANGELOG_FILE);

        assertThat(selectChecksum("20261129000001-2")).isEqualTo(RELEASED_CHECKSUM);
    }

    private void connectToPostgreSQL(String image) throws SQLException {
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(image);

        connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());

        execute("DROP SCHEMA public CASCADE");
        execute("CREATE SCHEMA public");
    }

    private int countUniqueConstraints() throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT COUNT(*) FROM pg_constraint WHERE conname = ? AND contype = 'u'")) {

            preparedStatement.setString(1, CONSTRAINT_NAME);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException("No count returned");
                }

                return resultSet.getInt(1);
            }
        }
    }

    private int countMcpComponents() throws SQLException {
        try (Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM mcp_component")) {

            if (!resultSet.next()) {
                throw new IllegalStateException("No count returned");
            }

            return resultSet.getInt(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void insertMcpComponent(Long connectionId) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "INSERT INTO mcp_component (mcp_server_id, connection_id, component_name, component_version) " +
                "VALUES (1050, ?, 'slack', 1)")) {

            if (connectionId == null) {
                preparedStatement.setNull(1, Types.BIGINT);
            } else {
                preparedStatement.setLong(1, connectionId);
            }

            preparedStatement.executeUpdate();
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

    private String selectChecksum(String changesetId) throws SQLException {
        return selectDatabaseChangelogColumn("md5sum", changesetId);
    }

    private String selectDatabaseChangelogColumn(String columnName, String changesetId) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT " + columnName + " FROM databasechangelog WHERE id = ?")) {

            preparedStatement.setString(1, changesetId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException("Changeset " + changesetId + " not found");
                }

                return resultSet.getString(1);
            }
        }
    }

    private String selectExecType(String changesetId) throws SQLException {
        return selectDatabaseChangelogColumn("exectype", changesetId);
    }
}
