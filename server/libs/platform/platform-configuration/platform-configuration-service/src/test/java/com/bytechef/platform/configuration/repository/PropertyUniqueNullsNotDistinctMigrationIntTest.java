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

package com.bytechef.platform.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_JDBC")
class PropertyUniqueNullsNotDistinctMigrationIntTest {

    private static final String CHANGELOG_FILE =
        "config/liquibase/changelog/platform/configuration/" +
            "20261215120000_platform_configuration_property_unique_constraint_nulls_not_distinct.xml";
    private static final String CONSTRAINT_NAME = "uk_property_key_scope_scope_id_environment";
    private static final String CREATE_PROPERTY_TABLE_SQL =
        "CREATE TABLE property (id BIGSERIAL PRIMARY KEY, key VARCHAR(256) NOT NULL, scope INT NOT NULL, " +
            "scope_id BIGINT, environment INT, CONSTRAINT uk_property_key_scope_scope_id_environment " +
            "UNIQUE (key, scope, scope_id, environment))";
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
    void testTheOldestDuplicateIsKept(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_PROPERTY_TABLE_SQL);

        insertProperty("mcp.server", null, null);
        insertProperty("mcp.server", null, null);
        insertProperty("mcp.server", 1050L, null);
        insertProperty("mcp.server", null, 1);
        insertProperty("mcp.server", null, 1);
        insertProperty("ai.provider.ollama", null, 1);

        runChangelog();

        assertThat(selectPropertyIds()).containsExactly(1L, 3L, 4L, 6L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testASecondPropertyWithoutScopeIdOrEnvironmentIsRejected(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_PROPERTY_TABLE_SQL);

        runChangelog();

        insertProperty("mcp.server", null, null);
        insertProperty("mcp.server", 1050L, null);
        insertProperty("mcp.server", null, 1);

        assertThatThrownBy(() -> insertProperty("mcp.server", null, null))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
        assertThatThrownBy(() -> insertProperty("mcp.server", 1050L, null))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
        assertThatThrownBy(() -> insertProperty("mcp.server", null, 1))
            .isInstanceOf(SQLException.class)
            .hasMessageContaining(CONSTRAINT_NAME);
    }

    private void connectToPostgreSQL(String image) throws SQLException {
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(image);

        connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());

        execute("DROP SCHEMA public CASCADE");
        execute("CREATE SCHEMA public");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void insertProperty(String key, Long scopeId, Integer environment) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "INSERT INTO property (key, scope, scope_id, environment) VALUES (?, 0, ?, ?)")) {

            preparedStatement.setString(1, key);
            preparedStatement.setObject(2, scopeId);
            preparedStatement.setObject(3, environment);

            preparedStatement.executeUpdate();
        }
    }

    private void runChangelog() throws LiquibaseException, SQLException {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG_FILE)
            .execute();

        connection.setAutoCommit(true);
    }

    private List<Long> selectPropertyIds() throws SQLException {
        List<Long> ids = new ArrayList<>();

        try (Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT id FROM property ORDER BY id")) {

            while (resultSet.next()) {
                ids.add(resultSet.getLong(1));
            }
        }

        return ids;
    }
}
