/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.integration.spring.SpringResourceAccessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimGroupWorkspaceRoleMigrationIntTest {

    private static final String CHANGELOG_FILE = "config/liquibase/changelog/automation/configuration/" +
        "20261231120000_automation_configuration_added_table_scim_group_workspace_role.xml";
    private static final String INSERT_LINK =
        "INSERT INTO scim_group_workspace_role (id, identity_provider_id, scim_group_id, workspace_id, " +
            "workspace_role, custom_role_id, position, created_date, created_by, last_modified_date, " +
            "last_modified_by, version) VALUES (?, 1, 1, 1, ?, ?, 0, now(), 'test', now(), 'test', 0)";

    private Connection connection;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void beforeEach() throws Exception {
        connection = DriverManager.getConnection(
            "jdbc:h2:mem:" + UUID.randomUUID() + ";CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=KEY,VALUE,USER");

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        jdbcTemplate.execute("CREATE TABLE workspace (id BIGINT PRIMARY KEY)");
        jdbcTemplate.execute("CREATE TABLE custom_role (id BIGINT PRIMARY KEY)");
        jdbcTemplate.execute("CREATE TABLE scim_group (id BIGINT PRIMARY KEY)");
        jdbcTemplate.execute(
            "CREATE TABLE workspace_user (id BIGINT PRIMARY KEY, workspace_id BIGINT, environment INT)");
        jdbcTemplate.update("INSERT INTO workspace VALUES (1)");
        jdbcTemplate.update("INSERT INTO custom_role VALUES (1)");
        jdbcTemplate.update("INSERT INTO scim_group VALUES (1)");
        jdbcTemplate.update("INSERT INTO workspace_user VALUES (1, 1, 0)");

        DatabaseFactory databaseFactory = DatabaseFactory.getInstance();

        Liquibase liquibase = new Liquibase(
            CHANGELOG_FILE, new SpringResourceAccessor(new DefaultResourceLoader()),
            databaseFactory.findCorrectDatabaseImplementation(new JdbcConnection(connection)));

        liquibase.update(new Contexts("mono"), new LabelExpression());
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @Test
    void testExistingMembershipStaysAndGroupDeletionRemovesOnlyGroupMemberships() {
        jdbcTemplate.update(INSERT_LINK, 1, 1, null);
        jdbcTemplate.update(
            "INSERT INTO workspace_user (id, workspace_id, scim_group_workspace_role_id) VALUES (2, 1, 1)");

        jdbcTemplate.update("DELETE FROM scim_group");

        assertThat(jdbcTemplate.queryForList("SELECT id FROM workspace_user", Long.class)).containsExactly(1L);
    }

    @Test
    void testRoleAndEnvironmentConstraints() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_LINK, 1, null, null))
            .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_LINK, 1, 1, 1))
            .isInstanceOf(DataIntegrityViolationException.class);

        jdbcTemplate.update(INSERT_LINK, 1, null, 1);

        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE workspace_user SET scim_group_workspace_role_id = 1"))
            .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM custom_role"))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
