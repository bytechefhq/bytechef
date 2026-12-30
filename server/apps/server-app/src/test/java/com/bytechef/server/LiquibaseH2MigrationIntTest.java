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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.user.repository.UserRepository;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.changelog.ChangeSet;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringResourceAccessor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class LiquibaseH2MigrationIntTest {

    private static final Contexts CONTEXTS = new Contexts("mono");
    private static final LabelExpression LABEL_EXPRESSION = new LabelExpression();

    private Connection connection;
    private JdbcTemplate jdbcTemplate;
    private Liquibase liquibase;

    @BeforeEach
    void beforeEach() throws Exception {
        connection = DriverManager.getConnection(
            "jdbc:h2:mem:" + UUID.randomUUID() +
                ";CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=KEY,VALUE,USER");

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        DatabaseFactory databaseFactory = DatabaseFactory.getInstance();

        liquibase = new Liquibase(
            "config/liquibase/master.xml", new SpringResourceAccessor(new DefaultResourceLoader()),
            databaseFactory.findCorrectDatabaseImplementation(new JdbcConnection(connection)));

        liquibase.setChangeLogParameter("billing.enabled", "false");
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @Test
    void testEmptyDatabaseRunsAllMigrations() throws Exception {
        assertThat(liquibase.listUnrunChangeSets(CONTEXTS, LABEL_EXPRESSION)).isNotEmpty();

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM databasechangelog", Integer.class)).isPositive();
    }

    @Test
    void testDuplicateWorkflowNodeTestOutputsKeepTheNewest() throws Exception {
        updateBefore("20261203170000-3");

        insertWorkflowNodeTestOutput("workflow1", "node1", 0, "old");
        insertWorkflowNodeTestOutput("workflow1", "node1", 0, "new");
        insertWorkflowNodeTestOutput("workflow1", "node1", 1, "other environment");
        insertWorkflowNodeTestOutput("workflow1", "node2", 0, "other node");

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(
            jdbcTemplate.queryForList("SELECT sample_output FROM workflow_node_test_output", String.class))
                .containsExactlyInAnyOrder("new", "other environment", "other node");
    }

    @Test
    void testDeletingAUserKeepsItsApprovalTasksWithoutAnAssignee() throws Exception {
        updateBefore("20261230120000-1");

        jdbcTemplate.update(
            """
                INSERT INTO "user"
                    (id, login, password_hash, email, activated, uuid, created_by, created_date, last_modified_by,
                     last_modified_date)
                VALUES (21, 'ana', 'n/a', 'ana@example.com', true, RANDOM_UUID(), 'test', now(), 'test', now())
                """);
        jdbcTemplate.update(
            """
                INSERT INTO approval_task (name, status, priority, assignee_id, environment, version)
                VALUES ('open', 0, 1, 21, 0, 0), ('finished', 2, 1, 21, 0, 0)
                """);

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = 21");

        assertThat(
            jdbcTemplate.queryForList("SELECT name FROM approval_task WHERE assignee_id IS NULL", String.class))
                .containsExactlyInAnyOrder("open", "finished");
        assertThat(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM approval_task WHERE job_id IS NULL", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void testPasswordAttemptsAreCounted() throws Exception {
        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        long userId = 1000;

        jdbcTemplate.update(
            "INSERT INTO \"user\" (id, uuid, login, password_hash, activated, created_by, created_date, " +
                "last_modified_date) VALUES (?, ?, 'user1', 'hash', TRUE, 'system', NOW(), NOW())",
            userId, UUID.randomUUID());

        Instant now = Instant.now();

        assertThat(registerPasswordAttempt(userId, now)).isEqualTo(1);
        assertThat(getPasswordLockoutUntil(userId)).isNull();
        assertThat(registerPasswordAttempt(userId, now)).isEqualTo(1);
        assertThat(getPasswordLockoutUntil(userId)).isNotNull();
        assertThat(registerPasswordAttempt(userId, now)).isZero();
        assertThat(registerPasswordAttempt(userId, now.plusSeconds(120))).isEqualTo(1);
        assertThat(getPasswordLockoutUntil(userId)).isNull();
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT failed_password_attempts FROM \"user\" WHERE id = ?", Integer.class, userId))
                    .isEqualTo(1);
    }

    private Timestamp getPasswordLockoutUntil(Long userId) {
        return jdbcTemplate.queryForObject(
            "SELECT password_lockout_until FROM \"user\" WHERE id = ?", Timestamp.class, userId);
    }

    private int registerPasswordAttempt(Long userId, Instant now) throws NoSuchMethodException {
        Method method = UserRepository.class.getMethod(
            "registerPasswordAttempt", long.class, int.class, Instant.class, Instant.class);

        Query query = method.getAnnotation(Query.class);

        NamedParameterJdbcTemplate namedParameterJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);

        return namedParameterJdbcTemplate.update(
            query.value(),
            Map.of(
                "id", userId, "maxFailedAttempts", 2, "now", Timestamp.from(now), "lockoutUntil",
                Timestamp.from(now.plusSeconds(60))));
    }

    @Test
    void testExistingRowsGetAUuid() throws Exception {
        Map<String, String> firstChangeSetIds = new LinkedHashMap<>();

        firstChangeSetIds.put("mcp_server", "20261010000001-1");
        firstChangeSetIds.put("api_collection", "20260817000001-1");
        firstChangeSetIds.put("project_deployment", "20260818000001-1");
        firstChangeSetIds.put("integration_instance_configuration", "20261125000001-1");
        firstChangeSetIds.put("automation_project_configuration", "20261125000002-1");

        for (Map.Entry<String, String> entry : firstChangeSetIds.entrySet()) {
            updateBefore(entry.getValue());

            insertRow(entry.getKey(), Map.of("name", "first"));
            insertRow(entry.getKey(), Map.of("name", "second"));
        }

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        for (String tableName : firstChangeSetIds.keySet()) {
            assertThat(
                jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT uuid) FROM " + tableName, Integer.class))
                    .as(tableName)
                    .isEqualTo(2);
        }
    }

    @Test
    void testExistingUsersGetAVersion() throws Exception {
        updateBefore("20261228130000-1");

        insertRow("user", Map.of("login", "existing", "password_hash", "password", "created_by", "system"));

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(
            jdbcTemplate.queryForObject("SELECT version FROM \"user\" WHERE login = 'existing'", Long.class)).isZero();

        insertRow("user", Map.of("login", "old-node", "password_hash", "password", "created_by", "system"));

        assertThat(
            jdbcTemplate.queryForObject("SELECT version FROM \"user\" WHERE login = 'old-node'", Long.class)).isZero();
    }

    @Test
    void testConnectedUserProjectsGetTheConfigurationOfTheirEnvironment() throws Exception {
        updateBefore("20261102120000-11");

        insertRow("connected_user", Map.of("id", 1, "external_id", "user1", "environment", 2));
        insertRow("connected_user", Map.of("id", 2, "external_id", "user2", "environment", 2));
        insertRow(
            "automation_workflow_project_configuration",
            Map.of("id", 10, "project_id", 100, "environment_id", 0, "name", "DEVELOPMENT"));
        insertRow(
            "automation_workflow_project_configuration",
            Map.of("id", 12, "project_id", 100, "environment_id", 2, "name", "PRODUCTION"));
        insertRow(
            "connected_user_reference_deployment",
            Map.of("connected_user_id", 1, "project_id", 100, "project_deployment_id", 1));

        UUID workflowUuid = UUID.randomUUID();

        insertRow("automation_workflow_project", Map.of("project_id", 100));
        insertRow("project_workflow", Map.of("project_id", 100, "uuid", workflowUuid, "project_version", 1));
        insertRow("project_workflow", Map.of("project_id", 100, "uuid", workflowUuid, "project_version", 2));
        insertRow("connected_user_project", Map.of("id", 20, "connected_user_id", 2, "project_id", 200));
        insertRow(
            "connected_user_project_workflow",
            Map.of(
                "connected_user_project_id", 20, "project_workflow_id", 1, "copied_from_workflow_uuid",
                workflowUuid.toString()));

        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        assertThat(
            jdbcTemplate.queryForList(
                "SELECT connected_user_id || ':' || project_id || ':' || automation_project_configuration_id " +
                    "FROM connected_user_project_configuration",
                String.class))
                    .containsExactlyInAnyOrder("1:100:12", "2:100:12");
    }

    @Test
    void testAiHubDisabledToolsStayUniqueWithoutAToolOrAThread() throws Exception {
        liquibase.update(CONTEXTS, LABEL_EXPRESSION);

        Map<String, Object> disabledTool = Map.of("user_id", 1, "workspace_id", 1, "component_name", "slack");

        insertRow("ai_hub_disabled_tool", disabledTool);

        assertThatThrownBy(() -> insertRow("ai_hub_disabled_tool", disabledTool))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertRow(String tableName, Map<String, Object> values) throws SQLException {
        Map<String, Object> columnValues = new LinkedHashMap<>(values);

        List<Map<String, Object>> requiredColumns = jdbcTemplate.queryForList(
            "SELECT LOWER(column_name) AS name, data_type AS type FROM information_schema.columns " +
                "WHERE LOWER(table_name) = ? AND table_schema = 'PUBLIC' AND is_nullable = 'NO' " +
                "AND (column_default IS NULL OR column_default = 'NULL') AND is_identity = 'NO'",
            tableName);

        for (Map<String, Object> requiredColumn : requiredColumns) {
            columnValues.putIfAbsent(
                (String) requiredColumn.get("name"), getPlaceholderValue((String) requiredColumn.get("type")));
        }

        String placeholders = String.join(", ", Collections.nCopies(columnValues.size(), "?"));

        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");

        jdbcTemplate.update(
            "INSERT INTO " + tableName + " (" + String.join(", ", columnValues.keySet()) + ") VALUES (" +
                placeholders + ")",
            columnValues.values()
                .toArray());

        connection.commit();
    }

    private void insertWorkflowNodeTestOutput(
        String workflowId, String workflowNodeName, int environment, String sampleOutput) throws SQLException {

        insertRow(
            "workflow_node_test_output",
            Map.of(
                "workflow_id", workflowId, "workflow_node_name", workflowNodeName, "environment", environment,
                "sample_output", sampleOutput));
    }

    private static Object getPlaceholderValue(String dataType) {
        return switch (dataType) {
            case "BIGINT", "INTEGER", "SMALLINT" -> 0;
            case "BOOLEAN" -> true;
            case "UUID" -> UUID.randomUUID();
            case "TIMESTAMP", "TIMESTAMP WITH TIME ZONE" -> Timestamp.valueOf("2026-01-01 00:00:00");
            default -> UUID.randomUUID()
                .toString();
        };
    }

    private void updateBefore(String changeSetId) throws LiquibaseException {
        List<String> changeSetIds = liquibase.listUnrunChangeSets(CONTEXTS, LABEL_EXPRESSION)
            .stream()
            .map(ChangeSet::getId)
            .toList();

        int index = changeSetIds.indexOf(changeSetId);

        assertThat(index).as("Position of changeset " + changeSetId)
            .isNotNegative();

        if (index > 0) {
            liquibase.update(index, CONTEXTS, LABEL_EXPRESSION);
        }
    }
}
