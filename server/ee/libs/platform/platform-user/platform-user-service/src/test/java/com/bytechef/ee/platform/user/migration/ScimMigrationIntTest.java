/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.changelog.ChangeSet;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringResourceAccessor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimMigrationIntTest {

    private static final String CHANGELOG_FILE = "config/liquibase/platform-user-audit-testint.xml";
    private static final Contexts CONTEXTS = new Contexts("mono");
    private static final String FIRST_CHANGE_SET_ID = "20261229000000-1";
    private static final String GROUP_CHANGE_SET_ID = "20261229120000-1";
    private static final String H2 = "h2";
    private static final LabelExpression LABEL_EXPRESSION = new LabelExpression();
    private static final String POSTGRESQL_14 = "postgres:14-alpine";
    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>(POSTGRESQL_14);

    private Connection connection;
    private JdbcTemplate jdbcTemplate;
    private Liquibase liquibase;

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
        H2, POSTGRESQL_14
    })
    void testExistingRowsStayAndThePlainKeyIsRemoved(String databaseName) throws Exception {
        connect(databaseName);

        updateBefore(FIRST_CHANGE_SET_ID);

        insertAuthority("Finance");
        insertUser("anna");

        long identityProviderId = insertIdentityProvider("Okta", "plain-key");

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(jdbcTemplate.queryForList("SELECT name FROM authority", String.class)).contains("Finance");

        Map<String, Object> user = jdbcTemplate.queryForMap("SELECT * FROM \"user\" WHERE login = 'anna'");

        assertThat(user.get("activated")).isEqualTo(true);
        assertThat(user.get("email")).isEqualTo("anna@example.com");
        assertThat(user.get("identity_provider_id")).isNull();
        assertThat(user.get("scim_user_name")).isNull();
        assertThat(user.get("scim_user_name_key")).isNull();

        Map<String, Object> identityProvider = jdbcTemplate.queryForMap(
            "SELECT * FROM identity_provider WHERE id = ?", identityProviderId);

        assertThat(identityProvider.get("name")).isEqualTo("Okta");
        assertThat(identityProvider.get("client_id")).isEqualTo("client-id");
        assertThat(identityProvider.get("scim_api_key")).isNull();
        assertThat(identityProvider.get("scim_key_hash")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testAKeyHashIsUniqueAndMayBeMissing(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long firstIdentityProviderId = insertIdentityProvider("First", null);
        long secondIdentityProviderId = insertIdentityProvider("Second", null);

        updateScimKeyHash(firstIdentityProviderId);

        assertThatThrownBy(() -> updateScimKeyHash(secondIdentityProviderId))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testAScimUserNameIsUniqueInItsIdentityProvider(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long firstIdentityProviderId = insertIdentityProvider("First", null);
        long secondIdentityProviderId = insertIdentityProvider("Second", null);

        insertUser("anna");
        insertUser("berta");
        insertUser("clara");
        insertUser("dora");

        bindUser("anna", firstIdentityProviderId, "shared@example.com");
        bindUser("berta", secondIdentityProviderId, "shared@example.com");
        bindUser("clara", null, "shared@example.com");
        bindUser("dora", null, "shared@example.com");

        assertThatThrownBy(() -> bindUser("clara", firstIdentityProviderId, "shared@example.com"))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testDeletingAnIdentityProviderFreesItsUsers(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long identityProviderId = insertIdentityProvider("Okta", null);

        insertUser("anna");
        bindUser("anna", identityProviderId, "anna@example.com");

        jdbcTemplate.update("DELETE FROM identity_provider WHERE id = ?", identityProviderId);

        Map<String, Object> user = jdbcTemplate.queryForMap("SELECT * FROM \"user\" WHERE login = 'anna'");

        assertThat(user.get("identity_provider_id")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testExistingRowsStayWhenTheGroupTablesAreAdded(String databaseName) throws Exception {
        connect(databaseName);

        updateBefore(GROUP_CHANGE_SET_ID);

        insertAuthority("Finance");
        insertUser("anna");

        long identityProviderId = insertIdentityProvider("Okta", null);

        updateScimKeyHash(identityProviderId);
        bindUser("anna", identityProviderId, "anna@example.com");

        List<Map<String, Object>> authorities = jdbcTemplate.queryForList("SELECT * FROM authority ORDER BY id");
        List<Map<String, Object>> identityProviders = jdbcTemplate.queryForList("SELECT * FROM identity_provider");
        List<Map<String, Object>> users = jdbcTemplate.queryForList("SELECT * FROM \"user\" ORDER BY id");

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(jdbcTemplate.queryForList("SELECT * FROM authority ORDER BY id")).isEqualTo(authorities);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM identity_provider")).isEqualTo(identityProviders);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM \"user\" ORDER BY id"))
            .zipSatisfy(users, (migratedUser, user) -> assertThat(migratedUser).containsAllEntriesOf(user));
        assertThat(count("scim_group")).isZero();
        assertThat(count("scim_group_member")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testAGroupNameIsUniqueInItsIdentityProvider(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long firstIdentityProviderId = insertIdentityProvider("First", null);
        long secondIdentityProviderId = insertIdentityProvider("Second", null);

        insertGroup(firstIdentityProviderId, "Finance");
        insertGroup(secondIdentityProviderId, "Finance");

        assertThatThrownBy(() -> insertGroup(firstIdentityProviderId, "FINANCE"))
            .isInstanceOf(DuplicateKeyException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testDeletingAnIdentityProviderRemovesItsGroups(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long firstIdentityProviderId = insertIdentityProvider("First", null);
        long secondIdentityProviderId = insertIdentityProvider("Second", null);

        insertUser("anna");
        insertMember(insertGroup(firstIdentityProviderId, "Finance"), "anna");

        long remainingGroupId = insertGroup(secondIdentityProviderId, "Finance");

        jdbcTemplate.update("DELETE FROM identity_provider WHERE id = ?", firstIdentityProviderId);

        assertThat(jdbcTemplate.queryForList("SELECT id FROM scim_group", Long.class))
            .containsExactly(remainingGroupId);
        assertThat(count("scim_group_member")).isZero();
        assertThat(jdbcTemplate.queryForList("SELECT login FROM \"user\"", String.class)).contains("anna");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14
    })
    void testDeletingAUserRemovesItsMemberships(String databaseName) throws Exception {
        connect(databaseName);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        insertUser("anna");
        insertUser("berta");

        long groupId = insertGroup(insertIdentityProvider("Okta", null), "Finance");

        insertMember(groupId, "anna");
        insertMember(groupId, "berta");

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login = 'anna'");

        assertThat(
            jdbcTemplate.queryForList(
                "SELECT u.login FROM scim_group_member m JOIN \"user\" u ON u.id = m.user_id", String.class))
                    .containsExactly("berta");
        assertThat(count("scim_group")).isOne();

        assertThatThrownBy(() -> insertMember(groupId, "berta")).isInstanceOf(DuplicateKeyException.class);
    }

    private void bindUser(String login, Long identityProviderId, String scimUserName) {
        jdbcTemplate.update(
            "UPDATE \"user\" SET identity_provider_id = ?, scim_user_name = ?, scim_user_name_key = ? " +
                "WHERE login = ?",
            identityProviderId, scimUserName, scimUserName, login);
    }

    private void connect(String databaseName) throws Exception {
        if (H2.equals(databaseName)) {
            connection = DriverManager.getConnection(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=KEY,VALUE,USER");
        } else {
            connection = DriverManager.getConnection(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword());
        }

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        if (!H2.equals(databaseName)) {
            jdbcTemplate.execute("DROP SCHEMA public CASCADE");
            jdbcTemplate.execute("CREATE SCHEMA public");
        }

        DatabaseFactory databaseFactory = DatabaseFactory.getInstance();

        liquibase = new Liquibase(
            CHANGELOG_FILE, new SpringResourceAccessor(new DefaultResourceLoader()),
            databaseFactory.findCorrectDatabaseImplementation(new JdbcConnection(connection)));

        liquibase.setChangeLogParameter("billing.enabled", "false");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private long count(String table) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class));
    }

    private void insertAuthority(String name) {
        jdbcTemplate.update("INSERT INTO authority (name) VALUES (?)", name);
    }

    private long insertGroup(long identityProviderId, String displayName) {
        jdbcTemplate.update(
            "INSERT INTO scim_group (identity_provider_id, display_name, display_name_key, created_by, created_date, " +
                "last_modified_by, last_modified_date, version) " +
                "VALUES (?, ?, ?, 'system', CURRENT_TIMESTAMP, 'system', CURRENT_TIMESTAMP, 0)",
            identityProviderId, displayName, displayName.toLowerCase(Locale.ROOT));

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "SELECT id FROM scim_group WHERE identity_provider_id = ?", Long.class, identityProviderId));
    }

    private void insertMember(long groupId, String login) {
        jdbcTemplate.update(
            "INSERT INTO scim_group_member (scim_group_id, user_id) SELECT ?, id FROM \"user\" WHERE login = ?",
            groupId, login);
    }

    private long insertIdentityProvider(String name, String scimApiKey) {
        jdbcTemplate.update(
            "INSERT INTO identity_provider (name, client_id, client_secret, issuer_uri, scim_api_key) " +
                "VALUES (?, 'client-id', 'client-secret', 'https://idp.example.com', ?)",
            name, scimApiKey);

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT id FROM identity_provider WHERE name = ?", Long.class, name));
    }

    private void insertUser(String login) {
        jdbcTemplate.update(
            "INSERT INTO \"user\" (login, password_hash, email, activated, created_by, created_date, last_modified_date, "
                +
                "uuid) VALUES (?, 'password', ?, true, 'system', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)",
            login, login + "@example.com", UUID.randomUUID());
    }

    private void updateBefore(String changeSetId) throws LiquibaseException {
        List<String> changeSetIds = liquibase.listUnrunChangeSets(CONTEXTS, LABEL_EXPRESSION)
            .stream()
            .map(ChangeSet::getId)
            .toList();

        int index = changeSetIds.indexOf(changeSetId);

        assertThat(index).as("Position of changeset " + changeSetId)
            .isPositive();

        liquibase.update(index, CONTEXTS, LABEL_EXPRESSION);
    }

    private void updateScimKeyHash(long identityProviderId) {
        jdbcTemplate.update("UPDATE identity_provider SET scim_key_hash = 'hash' WHERE id = ?", identityProviderId);
    }
}
