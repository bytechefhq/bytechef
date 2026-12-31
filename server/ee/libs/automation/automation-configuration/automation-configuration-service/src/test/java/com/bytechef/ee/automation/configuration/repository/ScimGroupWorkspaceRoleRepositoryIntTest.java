/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.configuration.config.EeAutomationConfigurationIntTestConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = EeAutomationConfigurationIntTestConfiguration.class, properties = "spring.liquibase.contexts=mono")
@ActiveProfiles("testint")
@Import(PostgreSQLContainerConfiguration.class)
@Transactional
class ScimGroupWorkspaceRoleRepositoryIntTest {

    private static final String AUDIT_COLUMNS =
        "created_date, created_by, last_modified_date, last_modified_by, version";
    private static final String AUDIT_VALUES = "now(), 'test', now(), 'test', 0";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long identityProviderId;
    private long linkId;
    private long scimGroupId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        identityProviderId = insert(
            "INSERT INTO identity_provider (name, type, client_id, client_secret, issuer_uri) " +
                "VALUES ('Okta', 'OIDC', 'client', 'secret', 'https://idp.example.com')");
        scimGroupId = insertScimGroup("Marketing");
        workspaceId = insert(
            "INSERT INTO workspace (name, " + AUDIT_COLUMNS + ") VALUES ('Marketing', " + AUDIT_VALUES + ")");
        linkId = insertLink(scimGroupId, 1, null);
    }

    @Test
    void testDeletingTheGroupRemovesTheLinkAndOnlyItsMemberships() {
        long groupUserId = insertUser("group");
        long manualUserId = insertUser("manual");

        insertWorkspaceUser(groupUserId, linkId, null);
        insertWorkspaceUser(manualUserId, null, null);

        jdbcTemplate.update("DELETE FROM scim_group WHERE id = ?", scimGroupId);

        assertThat(count("SELECT COUNT(*) FROM scim_group_workspace_role")).isZero();
        assertThat(
            jdbcTemplate.queryForList(
                "SELECT user_id FROM workspace_user WHERE workspace_id = ?", Long.class, workspaceId))
                    .containsExactly(manualUserId);
    }

    @Test
    void testDeletingTheIdentityProviderRemovesTheLinkAndItsMemberships() {
        insertWorkspaceUser(insertUser("group"), linkId, null);

        jdbcTemplate.update("DELETE FROM identity_provider WHERE id = ?", identityProviderId);

        assertThat(count("SELECT COUNT(*) FROM scim_group_workspace_role")).isZero();
        assertThat(count("SELECT COUNT(*) FROM workspace_user WHERE scim_group_workspace_role_id IS NOT NULL"))
            .isZero();
    }

    @Test
    void testDeletingTheWorkspaceRemovesItsLinks() {
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);

        assertThat(count("SELECT COUNT(*) FROM scim_group_workspace_role")).isZero();
    }

    @Test
    void testDeletingALinkedCustomRoleIsRefused() {
        long customRoleId = insertCustomRole();

        insertLink(insertScimGroup("Sales"), null, customRoleId);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM custom_role WHERE id = ?", customRoleId))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testLinkWithoutARoleIsRefused() {
        long otherScimGroupId = insertScimGroup("Sales");

        assertThatThrownBy(() -> insertLink(otherScimGroupId, null, null))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testLinkWithTwoRolesIsRefused() {
        long customRoleId = insertCustomRole();
        long otherScimGroupId = insertScimGroup("Sales");

        assertThatThrownBy(() -> insertLink(otherScimGroupId, 1, customRoleId))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testSecondLinkOfAGroupToTheSameWorkspaceIsRefused() {
        assertThatThrownBy(() -> insertLink(scimGroupId, 2, null)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void testGroupMembershipForOneEnvironmentIsRefused() {
        long userId = insertUser("group");

        assertThatThrownBy(() -> insertWorkspaceUser(userId, linkId, 0))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @SuppressFBWarnings(
        value = "SQL_INJECTION_SPRING_JDBC", justification = "The statements are constants of this test")
    private long count(String sql) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class));
    }

    @SuppressFBWarnings(
        value = "SQL_INJECTION_SPRING_JDBC", justification = "The statements are constants of this test")
    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql + " RETURNING id", Long.class, arguments));
    }

    private long insertCustomRole() {
        return insert(
            "INSERT INTO custom_role (name, " + AUDIT_COLUMNS + ") VALUES ('Reviewer', " + AUDIT_VALUES + ")");
    }

    private long insertLink(long linkedScimGroupId, Integer workspaceRole, Long customRoleId) {
        return insert(
            "INSERT INTO scim_group_workspace_role (identity_provider_id, scim_group_id, workspace_id, " +
                "workspace_role, custom_role_id, position, " + AUDIT_COLUMNS + ") VALUES (?, ?, ?, ?, ?, 0, " +
                AUDIT_VALUES + ")",
            identityProviderId, linkedScimGroupId, workspaceId, workspaceRole, customRoleId);
    }

    private long insertScimGroup(String displayName) {
        return insert(
            "INSERT INTO scim_group (identity_provider_id, display_name, display_name_key, " + AUDIT_COLUMNS +
                ") VALUES (?, ?, ?, " + AUDIT_VALUES + ")",
            identityProviderId, displayName, displayName.toLowerCase());
    }

    private long insertUser(String login) {
        return insert(
            "INSERT INTO \"user\" (uuid, login, email, password_hash, activated, " + AUDIT_COLUMNS
                + ") VALUES (gen_random_uuid(), ?, ?, 'x', true, " +
                AUDIT_VALUES + ")",
            login, login + "@example.com");
    }

    private void insertWorkspaceUser(long userId, Long scimGroupWorkspaceRoleId, Integer environment) {
        insert(
            "INSERT INTO workspace_user (user_id, workspace_id, workspace_role, scim_group_workspace_role_id, " +
                "environment, " + AUDIT_COLUMNS + ") VALUES (?, ?, 1, ?, ?, " + AUDIT_VALUES + ")",
            userId, workspaceId, scimGroupWorkspaceRoleId, environment);
    }
}
