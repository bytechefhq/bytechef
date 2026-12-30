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

package com.bytechef.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class ApprovalTaskAssigneeForeignKeyIntTest {

    private static final String CHANGELOG =
        "config/liquibase/changelog/automation/task/20260425120000_automation_task_add_status_assignee_priority.xml";
    private static final String DELETE_RULE_CHANGELOG =
        "config/liquibase/changelog/automation/task/20261230120000_automation_task_clear_assignee_on_user_delete.xml";
    private static final String JOB_ID_CHANGELOG =
        "config/liquibase/changelog/automation/task/20261230130000_automation_task_add_job_id.xml";
    private static final String FOREIGN_KEY = "fk_approval_task_assignee";

    @Container
    private static final PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>("postgres:16-alpine");

    @BeforeEach
    void beforeEach() throws SQLException {
        execute(
            "DROP TABLE IF EXISTS approval_task", "DROP TABLE IF EXISTS \"user\"",
            "DROP TABLE IF EXISTS databasechangelog", "DROP TABLE IF EXISTS databasechangeloglock");
    }

    @Test
    void testMonoGetsTheForeignKey() throws Exception {
        givenApprovalTaskTable();
        givenUserTable();

        update("mono");

        assertThat(exectype("20260425120000-1")).isEqualTo("EXECUTED");
        assertThat(exectype("20260425120000-2"))
            .as("the foreign key must still be created where the user table exists")
            .isEqualTo("EXECUTED");
        assertThat(foreignKeyExists()).isTrue();
    }

    @Test
    void testConfigurationMigratesWithoutTheForeignKey() throws Exception {
        givenApprovalTaskTable();

        assertThatCode(() -> update("configuration"))
            .as("the configuration context has no user table, so the migration must still complete")
            .doesNotThrowAnyException();

        assertThat(exectype("20260425120000-1"))
            .as("the columns and indexes are needed under configuration and must still apply")
            .isEqualTo("EXECUTED");
        assertThat(exectype("20260425120000-2"))
            .as("the foreign key changeset must be filtered out entirely, leaving no row behind")
            .isNull();
        assertThat(columnExists("approval_task", "assignee_id")).isTrue();
        assertThat(foreignKeyExists()).isFalse();
    }

    @Test
    void testTheForeignKeyIsNotAddedTwice() throws Exception {
        givenApprovalTaskTable();
        givenUserTable();

        update("mono");

        execute("DELETE FROM databasechangelog WHERE id = '20260425120000-2'");

        assertThatCode(() -> update("mono"))
            .as("re-running against a database that already has the foreign key must not abort the upgrade")
            .doesNotThrowAnyException();

        assertThat(exectype("20260425120000-2"))
            .as("the precondition must skip the change rather than add a duplicate constraint")
            .isEqualTo("MARK_RAN");
        assertThat(foreignKeyExists()).isTrue();
    }

    @Test
    void testAStaleChecksumOnTheSplitChangeSetStillValidates() throws Exception {
        givenApprovalTaskTable();
        givenUserTable();

        update("mono");

        execute("UPDATE databasechangelog SET md5sum = '9:0123456789abcdef0123456789abcdef' "
            + "WHERE id = '20260425120000-1'");

        assertThatCode(() -> update("mono"))
            .as("validCheckSum must let a database that ran the unsplit changeset keep starting")
            .doesNotThrowAnyException();
    }

    @Test
    void testDeletingAUserKeepsTheExistingTasksWithoutAnAssignee() throws Exception {
        givenApprovalTaskTable();
        givenUserTable();

        update("mono");

        execute(
            "INSERT INTO \"user\" (id, login) VALUES (21, 'ana'), (22, 'bob')",
            "INSERT INTO approval_task (id, status, assignee_id) VALUES (1, 0, 21), (2, 2, 21), (3, 0, 22), (4, 0, NULL)");

        update(DELETE_RULE_CHANGELOG, "mono");
        update(JOB_ID_CHANGELOG, "mono");

        assertThat(columnExists("approval_task", "job_id")).isTrue();
        assertThat(foreignKeyExists()).isTrue();

        execute("DELETE FROM \"user\" WHERE id = 21");

        assertThat(assignees()).isEqualTo("1:null,2:null,3:22,4:null");
    }

    @Test
    void testConfigurationSkipsTheDeleteRule() throws Exception {
        givenApprovalTaskTable();

        update("configuration");
        update(DELETE_RULE_CHANGELOG, "configuration");

        assertThat(exectype("20261230120000-1")).isNull();
        assertThat(foreignKeyExists()).isFalse();
    }

    @Nullable
    private String assignees() throws SQLException {
        try (Connection connection = connection();
            PreparedStatement preparedStatement = connection.prepareStatement(
                "SELECT string_agg(id || ':' || COALESCE(assignee_id::text, 'null'), ',' ORDER BY id) "
                    + "FROM approval_task");
            ResultSet resultSet = preparedStatement.executeQuery()) {

            return resultSet.next() ? resultSet.getString(1) : null;
        }
    }

    private void givenApprovalTaskTable() throws SQLException {
        execute("CREATE TABLE approval_task (id BIGINT PRIMARY KEY, title VARCHAR(256))");
    }

    private void givenUserTable() throws SQLException {
        execute("CREATE TABLE \"user\" (id BIGINT PRIMARY KEY, login VARCHAR(256))");
    }

    private void update(String contexts) throws Exception {
        update(CHANGELOG, contexts);
    }

    private void update(String changelog, String contexts) throws Exception {
        try (Connection connection = connection()) {
            Database database = DatabaseFactory.getInstance()
                .findCorrectDatabaseImplementation(new JdbcConnection(connection));

            try (Liquibase liquibase = new Liquibase(changelog, new ClassLoaderResourceAccessor(), database)) {
                liquibase.update(new Contexts(contexts), new LabelExpression());
            }
        }
    }

    @Nullable
    private String exectype(String changeSetId) throws SQLException {
        try (Connection connection = connection();
            PreparedStatement preparedStatement = connection.prepareStatement(
                "SELECT exectype FROM databasechangelog WHERE id = ?")) {

            preparedStatement.setString(1, changeSetId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next() ? resultSet.getString(1) : null;
            }
        }
    }

    private boolean foreignKeyExists() throws SQLException {
        try (Connection connection = connection();
            PreparedStatement preparedStatement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_name = ? "
                    + "AND constraint_type = 'FOREIGN KEY'")) {

            preparedStatement.setString(1, FOREIGN_KEY);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next() && resultSet.getInt(1) > 0;
            }
        }
    }

    private boolean columnExists(String tableName, String columnName) throws SQLException {
        try (Connection connection = connection();
            PreparedStatement preparedStatement = connection.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = ? AND column_name = ?")) {

            preparedStatement.setString(1, tableName);
            preparedStatement.setString(2, columnName);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                return resultSet.next() && resultSet.getInt(1) > 0;
            }
        }
    }

    @SuppressFBWarnings(
        value = "SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE",
        justification = "Only literal DDL declared in this test reaches execute")
    private void execute(String... sqls) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            for (String sql : sqls) {
                statement.execute(sql);
            }
        }
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
    }
}
