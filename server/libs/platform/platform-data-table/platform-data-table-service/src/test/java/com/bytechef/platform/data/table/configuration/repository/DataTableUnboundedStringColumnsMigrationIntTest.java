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

package com.bytechef.platform.data.table.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import org.h2.jdbcx.JdbcDataSource;
import org.jspecify.annotations.Nullable;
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
class DataTableUnboundedStringColumnsMigrationIntTest {

    private static final String CHANGELOG_FILE =
        "config/liquibase/changelog/platform/data_table/20261212000001_platform_data_table_unbounded_string_columns.xml";
    private static final String CREATE_DATA_TABLE_SQL =
        "CREATE TABLE dt_0_1 (id BIGSERIAL PRIMARY KEY, external_id VARCHAR(255) NOT NULL UNIQUE, " +
            "title VARCHAR(255), \"Note\" VARCHAR(255), amount BIGINT)";
    private static final String LONG_TEXT = "a".repeat(5000);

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
    void testTextColumnsOfDataTablesLoseTheirLengthLimitAndKeepTheirValues(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_DATA_TABLE_SQL);
        execute("INSERT INTO dt_0_1 (external_id, title, \"Note\", amount) VALUES ('first', 'hello', 'note', 1)");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "Note")).isNull();
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "external_id")).isEqualTo(255);
        assertThat(selectTitle("first")).isEqualTo("hello");

        execute("INSERT INTO dt_0_1 (external_id, title) VALUES ('second', REPEAT('a', 5000))");

        assertThat(selectTitle("second")).isEqualTo(LONG_TEXT);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testTablesThatAreNotDataTablesOfTheCurrentSchemaKeepTheirLimit(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_DATA_TABLE_SQL);
        execute("CREATE TABLE data_table_note (name VARCHAR(255))");
        execute("CREATE TABLE other.dt_0_2 (title VARCHAR(255))");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
        assertThat(selectCharacterMaximumLength("public", "data_table_note", "name")).isEqualTo(255);
        assertThat(selectCharacterMaximumLength("other", "dt_0_2", "title")).isEqualTo(255);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testAColumnUsedByAViewKeepsItsLimitWithoutStoppingTheMigration(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_DATA_TABLE_SQL);
        execute("CREATE VIEW note_report AS SELECT \"Note\" FROM dt_0_1");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "Note")).isEqualTo(255);
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testAColumnUsedByAGeneratedColumnKeepsItsLimitWithoutStoppingTheMigration(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_DATA_TABLE_SQL);
        execute("ALTER TABLE dt_0_1 ADD COLUMN note_upper TEXT GENERATED ALWAYS AS (UPPER(\"Note\")) STORED");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "Note")).isEqualTo(255);
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testRunningTheChangesetAgainChangesNothing(String image) throws Exception {
        connectToPostgreSQL(image);

        execute(CREATE_DATA_TABLE_SQL);

        runChangelog();

        execute("DELETE FROM databasechangelog");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "external_id")).isEqualTo(255);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testADatabaseThatRanAnEarlierVersionOfTheChangesetRunsThisOne(String image) throws Exception {
        connectToPostgreSQL(image);

        runChangelog();

        execute(
            "UPDATE databasechangelog SET id = '20261203000001-1', filename = 'config/liquibase/changelog/platform/" +
                "data_table/20261203000001_platform_data_table_unbounded_string_columns.xml', " +
                "md5sum = '9:00000000000000000000000000000000'");
        execute(CREATE_DATA_TABLE_SQL);

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "title")).isNull();
        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "external_id")).isEqualTo(255);
    }

    @Test
    void testTextColumnsOfDataTablesLoseTheirLengthLimitOnH2() throws Exception {
        connectToH2();

        execute(
            "CREATE TABLE \"dt_0_1\" (\"id\" BIGINT PRIMARY KEY, \"external_id\" VARCHAR(255) UNIQUE, " +
                "\"title\" VARCHAR(255), \"Note\" VARCHAR(255) NOT NULL)");
        execute("CREATE TABLE \"data_table_note\" (\"name\" VARCHAR(255))");
        execute("INSERT INTO dt_0_1 (id, external_id, title, \"Note\") VALUES (1, 'first', 'hello', 'note')");

        runChangelog();

        assertThat(selectCharacterMaximumLength("public", "dt_0_1", "external_id")).isEqualTo(255);
        assertThat(selectCharacterMaximumLength("public", "data_table_note", "name")).isEqualTo(255);
        assertThat(selectTitle("first")).isEqualTo("hello");

        execute(
            "INSERT INTO dt_0_1 (id, external_id, title, \"Note\") VALUES (2, 'second', '" + LONG_TEXT + "', '" +
                LONG_TEXT + "')");

        assertThat(selectTitle("second")).isEqualTo(LONG_TEXT);
        assertThatThrownBy(() -> execute("INSERT INTO dt_0_1 (id, external_id) VALUES (3, 'third')"))
            .isInstanceOf(SQLException.class);
    }

    private void connectToH2() throws SQLException {
        JdbcDataSource jdbcDataSource = new JdbcDataSource();

        jdbcDataSource
            .setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE");

        connection = jdbcDataSource.getConnection();
    }

    private void connectToPostgreSQL(String image) throws SQLException {
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(image);

        connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());

        execute("DROP SCHEMA IF EXISTS other CASCADE");
        execute("DROP SCHEMA public CASCADE");
        execute("CREATE SCHEMA public");
        execute("CREATE SCHEMA other");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void runChangelog() throws LiquibaseException {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG_FILE)
            .execute();
    }

    @Nullable
    private Integer selectCharacterMaximumLength(String schemaName, String tableName, String columnName)
        throws SQLException {

        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT character_maximum_length FROM information_schema.columns WHERE LOWER(table_schema) = ? " +
                "AND LOWER(table_name) = ? AND LOWER(column_name) = LOWER(?)")) {

            preparedStatement.setString(1, schemaName);
            preparedStatement.setString(2, tableName);
            preparedStatement.setString(3, columnName);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException(
                        "Column " + schemaName + "." + tableName + "." + columnName + " not found");
                }

                int characterMaximumLength = resultSet.getInt(1);

                return resultSet.wasNull() ? null : characterMaximumLength;
            }
        }
    }

    private String selectTitle(String externalId) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT title FROM dt_0_1 WHERE external_id = ?")) {

            preparedStatement.setString(1, externalId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new IllegalStateException("Row " + externalId + " not found");
                }

                return resultSet.getString(1);
            }
        }
    }
}
