/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class McpComponentRoleMigrationIntTest {

    private static final String CHANGELOG_FILE =
        "config/liquibase/changelog/automation/mcp/" +
            "20261228120000_automation_mcp_added_table_mcp_component_role.xml";

    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:14-alpine");

    private Connection connection;
    private JdbcTemplate jdbcTemplate;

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
    @EnumSource
    void testOnlyRoleUserOfAnAutomationServerBecomesViewer(DatabaseType databaseType) throws Exception {
        connect(databaseType);
        createReleasedTables();

        jdbcTemplate.update("INSERT INTO mcp_server (id, type, enforce_tool_authorization) VALUES (1, 0, TRUE)");
        jdbcTemplate.update("INSERT INTO mcp_server (id, type, enforce_tool_authorization) VALUES (2, 1, TRUE)");

        insertMcpComponent(10, 1, "ROLE_USER");
        insertMcpComponent(11, 1, "ROLE_ADMIN");
        insertMcpComponent(12, 1, "ROLE_SALES");
        insertMcpComponent(13, 2, "ROLE_USER");

        runChangelog();

        assertThat(
            jdbcTemplate.queryForList(
                "SELECT mcp_component_id || ':' || workspace_role FROM mcp_component_role", String.class))
                    .isEqualTo(List.of("10:2"));
    }

    @ParameterizedTest
    @EnumSource
    void testARowHoldsExactlyOneKindOfRole(DatabaseType databaseType) throws Exception {
        connect(databaseType);
        createReleasedTables();

        jdbcTemplate.update("INSERT INTO mcp_server (id, type, enforce_tool_authorization) VALUES (1, 0, TRUE)");
        jdbcTemplate.update("INSERT INTO custom_role (id) VALUES (7)");

        insertMcpComponent(10, 1, "ROLE_ADMIN");

        runChangelog();

        assertRejected("INSERT INTO mcp_component_role (mcp_component_id) VALUES (10)");
        assertRejected(
            "INSERT INTO mcp_component_role (mcp_component_id, workspace_role, custom_role_id) VALUES (10, 2, 7)");

        jdbcTemplate.update("INSERT INTO mcp_component_role (mcp_component_id, custom_role_id) VALUES (10, 7)");

        assertRejected("DELETE FROM custom_role WHERE id = 7");
    }

    private void assertRejected(String sql) {
        assertThatThrownBy(() -> jdbcTemplate.update(sql)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void connect(DatabaseType databaseType) throws SQLException {
        connection = switch (databaseType) {
            case H2 -> DriverManager.getConnection(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";CASE_INSENSITIVE_IDENTIFIERS=TRUE");
            case POSTGRESQL -> DriverManager.getConnection(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword());
        };

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        if (databaseType == DatabaseType.POSTGRESQL) {
            jdbcTemplate.execute("DROP SCHEMA public CASCADE");
            jdbcTemplate.execute("CREATE SCHEMA public");
        }
    }

    private void createReleasedTables() {
        Stream.of(
            "CREATE TABLE mcp_server (id BIGINT PRIMARY KEY, type INT NOT NULL, " +
                "enforce_tool_authorization BOOLEAN NOT NULL)",
            "CREATE TABLE mcp_component (id BIGINT PRIMARY KEY, mcp_server_id BIGINT NOT NULL)",
            "CREATE TABLE mcp_component_authority (mcp_component_id BIGINT NOT NULL, authority VARCHAR(256) NOT NULL)",
            "CREATE TABLE custom_role (id BIGINT PRIMARY KEY)")
            .forEach(jdbcTemplate::execute);
    }

    private void insertMcpComponent(long id, long mcpServerId, String authority) {
        jdbcTemplate.update("INSERT INTO mcp_component (id, mcp_server_id) VALUES (?, ?)", id, mcpServerId);
        jdbcTemplate.update(
            "INSERT INTO mcp_component_authority (mcp_component_id, authority) VALUES (?, ?)", id, authority);
    }

    private void runChangelog() throws Exception {
        DatabaseFactory databaseFactory = DatabaseFactory.getInstance();

        Database database = databaseFactory.findCorrectDatabaseImplementation(new JdbcConnection(connection));

        CommandScope commandScope = new CommandScope(UpdateCommandStep.COMMAND_NAME);

        commandScope.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database);
        commandScope.addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG_FILE);

        commandScope.execute();

        connection.setAutoCommit(true);
    }

    private enum DatabaseType {
        H2, POSTGRESQL
    }
}
