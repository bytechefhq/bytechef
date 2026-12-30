/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppEventNameMigrationIntTest {

    private static final String CHANGELOG_PATH = "config/liquibase/changelog/embedded/configuration/";
    private static final String H2 = "h2";
    private static final String INIT_CHANGELOG_FILE =
        CHANGELOG_PATH + "00000000000001_embedded_configuration_init.xml";
    private static final String POSTGRESQL_14 = "postgres:14-alpine";
    private static final String POSTGRESQL_16 = "postgres:16-alpine";
    private static final String UNIQUE_NAME_CHANGELOG_FILE =
        CHANGELOG_PATH + "20261229100000_embedded_configuration_added_unique_constraint_app_event_name.xml";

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
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testDuplicateNamesAreRenamedAndTheLowestIdKeepsItsName(String database) throws Exception {
        connect(database);
        runChangelog(INIT_CHANGELOG_FILE);

        insertAppEvent(1L, "order.placed");
        insertAppEvent(2L, "order.placed");
        insertAppEvent(3L, "user.signed_up");

        runChangelog(UNIQUE_NAME_CHANGELOG_FILE);

        assertThat(selectNamesById()).containsExactly(
            entry(1L, "order.placed"), entry(2L, "order.placed-duplicate-2"), entry(3L, "user.signed_up"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testDuplicateOfAnOverlongNameStillFitsTheColumn(String database) throws Exception {
        connect(database);
        runChangelog(INIT_CHANGELOG_FILE);

        String name = "a".repeat(256);

        insertAppEvent(1L, name);
        insertAppEvent(Long.MAX_VALUE, name);

        runChangelog(UNIQUE_NAME_CHANGELOG_FILE);

        Map<Long, String> namesById = selectNamesById();

        assertThat(namesById.get(1L)).isEqualTo(name);
        assertThat(namesById.get(Long.MAX_VALUE))
            .hasSizeLessThanOrEqualTo(256)
            .endsWith("-duplicate-" + Long.MAX_VALUE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testAUsedNameCannotBeInsertedAfterTheMigration(String database) throws Exception {
        connect(database);
        runChangelog(INIT_CHANGELOG_FILE);
        runChangelog(UNIQUE_NAME_CHANGELOG_FILE);

        insertAppEvent(1L, "order.placed");

        assertThatThrownBy(() -> insertAppEvent(2L, "order.placed"))
            .isInstanceOf(SQLException.class)
            .hasMessageFindingMatch("(?i)uk_app_event_name");
    }

    private void connect(String database) throws SQLException {
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(database);

        if (postgreSQLContainer != null) {
            connection = DriverManager.getConnection(
                postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(),
                postgreSQLContainer.getPassword());

            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA public CASCADE");
                statement.execute("CREATE SCHEMA public");
            }
        } else {
            JdbcDataSource jdbcDataSource = new JdbcDataSource();

            jdbcDataSource.setURL(
                "jdbc:h2:mem:" + UUID.randomUUID() +
                    ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=KEY,VALUE,USER");

            connection = jdbcDataSource.getConnection();
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE category (id BIGINT PRIMARY KEY)");
            statement.execute("CREATE TABLE connected_user (id BIGINT PRIMARY KEY)");
            statement.execute("CREATE TABLE connection (id BIGINT PRIMARY KEY)");
            statement.execute("CREATE TABLE tag (id BIGINT PRIMARY KEY)");
        }
    }

    private void insertAppEvent(long id, String name) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "INSERT INTO app_event (id, name, schema, created_date, created_by, last_modified_date, " +
                "last_modified_by, version) VALUES (?, ?, '{}', ?, 'admin', ?, 'admin', 0)")) {

            Timestamp now = Timestamp.from(Instant.now());

            preparedStatement.setLong(1, id);
            preparedStatement.setString(2, name);
            preparedStatement.setTimestamp(3, now);
            preparedStatement.setTimestamp(4, now);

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

    private Map<Long, String> selectNamesById() throws SQLException {
        Map<Long, String> namesById = new LinkedHashMap<>();

        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT id, name FROM app_event ORDER BY id");
            ResultSet resultSet = preparedStatement.executeQuery()) {

            while (resultSet.next()) {
                namesById.put(resultSet.getLong(1), resultSet.getString(2));
            }
        }

        return namesById;
    }
}
