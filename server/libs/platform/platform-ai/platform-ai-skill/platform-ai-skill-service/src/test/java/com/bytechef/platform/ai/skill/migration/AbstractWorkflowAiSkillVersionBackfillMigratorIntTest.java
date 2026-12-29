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

package com.bytechef.platform.ai.skill.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.platform.ai.skill.migration.WorkflowAiSkillVersionBackfillMigrator.MigrationResult;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
abstract class AbstractWorkflowAiSkillVersionBackfillMigratorIntTest {

    private static final int DRAFT = 0;
    private static final int JSON = 0;
    private static final int PUBLISHED = 1;
    private static final int YAML = 1;

    private Connection connection;
    private String defaultSchema;
    private JdbcTemplate jdbcTemplate;
    private String tenantSchema;
    private WorkflowAiSkillVersionBackfillMigrator workflowAiSkillVersionBackfillMigrator;

    protected abstract Connection openConnection() throws SQLException;

    @BeforeEach
    void beforeEach() throws SQLException {
        connection = openConnection();

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        defaultSchema = jdbcTemplate.queryForObject("SELECT current_schema()", String.class);
        workflowAiSkillVersionBackfillMigrator = new WorkflowAiSkillVersionBackfillMigrator(jdbcTemplate);

        createSkillTables(defaultSchema);
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @Test
    void testPublishedProjectAndIntegrationWorkflowsGetRowsAndDraftsGetNone() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertVersion(defaultSchema, "project", 1, 1, PUBLISHED);
        insertVersion(defaultSchema, "project", 1, 2, DRAFT);
        insertVersion(defaultSchema, "project", 2, 1, DRAFT);
        insertVersion(defaultSchema, "integration", 1, 1, PUBLISHED);
        insertVersion(defaultSchema, "integration", 1, 2, DRAFT);

        insertWorkflow(defaultSchema, "project", 1, 1, "published-project", JSON, definition("12"));
        insertWorkflow(defaultSchema, "project", 1, 2, "draft-project", JSON, definition("12"));
        insertWorkflow(defaultSchema, "project", 2, 1, "other-draft-project", JSON, definition("12"));
        insertWorkflow(defaultSchema, "integration", 1, 1, "published-integration", JSON, definition("12"));
        insertWorkflow(defaultSchema, "integration", 1, 2, "draft-integration", JSON, definition("12"));

        MigrationResult migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(migrationResult).isEqualTo(new MigrationResult(2, 2, 0));
        assertThat(findRecordedVersions(defaultSchema)).containsExactly(
            "published-integration:12:0:1200", "published-project:12:0:1200");
    }

    @Test
    void testReferenceNestedInALoopIsRecorded() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(
            defaultSchema, "nested", JSON,
            """
                {
                    "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}],
                    "tasks": [{
                        "name": "loop_1",
                        "type": "loop/v1",
                        "parameters": {"iteratee": [{
                            "name": "aiAgent_1",
                            "type": "aiAgent/v1/chat",
                            "clusterElements": {"tools": [{
                                "name": "skillsTool_1",
                                "type": "aiAgentUtils/v1/skillsTool",
                                "parameters": {"skills": [12]}
                            }]}
                        }]}
                    }]
                }
                """);

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("nested:12:0:1200");
    }

    @Test
    void testYamlDefinitionIsRead() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(
            defaultSchema, "yaml", YAML,
            """
                label: Skills
                tasks:
                  - name: claudeCode_1
                    type: claudeCode/v1/chat
                    parameters:
                      skills:
                        - 12
                """);

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("yaml:12:0:1200");
    }

    @Test
    void testUnreadableDefinitionsAreLoggedAndSkipped() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "a-not-json", JSON, "{ not json");
        insertPublishedProjectWorkflow(defaultSchema, "b-null", JSON, "null");
        insertPublishedProjectWorkflow(defaultSchema, "c-tasks-text", JSON, "{\"tasks\": \"text\"}");
        insertPublishedProjectWorkflow(defaultSchema, "d-unknown-property", JSON, "{\"unknownProperty\": 1}");
        insertPublishedProjectWorkflow(defaultSchema, "e-unknown-format", 7, definition("12"));
        insertPublishedProjectWorkflow(defaultSchema, "f-readable", JSON, definition("12"));

        Logger logger = (Logger) LoggerFactory.getLogger(WorkflowAiSkillVersionBackfillMigrator.class);
        ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

        logAppender.start();
        logger.addAppender(logAppender);

        MigrationResult migrationResult;

        try {
            migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);
        } finally {
            logger.detachAppender(logAppender);
        }

        assertThat(migrationResult).isEqualTo(new MigrationResult(1, 1, 5));
        assertThat(findRecordedVersions(defaultSchema)).containsExactly("f-readable:12:0:1200");

        List<String> warnings = logAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();

        assertThat(warnings).hasSize(5);

        for (String workflowId : List.of(
            "a-not-json", "b-null", "c-tasks-text", "d-unknown-property", "e-unknown-format")) {

            assertThat(warnings).anyMatch(warning -> warning.contains(workflowId));
        }
    }

    @Test
    void testMissingSkillIsSkipped() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("99, 12"));

        MigrationResult migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(migrationResult).isEqualTo(new MigrationResult(1, 1, 0));
        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1200");
    }

    @Test
    void testMissingIntegrationWorkflowTableIsSkipped() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        jdbcTemplate.execute("DROP TABLE " + qualify(defaultSchema, "integration_workflow"));

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1200");
    }

    @Test
    void testDatabaseWithoutWorkflowTablesIsLeftAlone() {
        MigrationResult migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(migrationResult).isEqualTo(new MigrationResult(0, 0, 0));
    }

    @Test
    void testSecondRunAddsNothing() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        MigrationResult migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(migrationResult).isEqualTo(new MigrationResult(0, 0, 0));
        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1200");
    }

    @Test
    void testExistingRowIsLeftAlone() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        jdbcTemplate.update(
            "INSERT INTO " + qualify(defaultSchema, "ai_skill_version") +
                " (id, ai_skill_id, version) VALUES (1201, 12, 2)");
        jdbcTemplate.update(
            "INSERT INTO " + qualify(defaultSchema, "workflow_ai_skill_version") +
                " (workflow_id, ai_skill_id, pinned_version, ai_skill_version_id) VALUES ('workflow-1', 12, 0, 1201)");

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1201");
    }

    @Test
    void testOnlyTheGivenSchemaIsMigrated() {
        createTenantSchema();

        workflowAiSkillVersionBackfillMigrator.migrate(tenantSchema);

        assertThat(findRecordedVersions(tenantSchema)).containsExactly("tenant-workflow:12:0:1200");
        assertThat(findRecordedVersions(defaultSchema)).isEmpty();
    }

    @Test
    void testChangeMigratesTheSchemaOfTheLiquibaseDatabase() throws Exception {
        createTenantSchema();

        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        database.setDefaultSchemaName(tenantSchema);

        WorkflowAiSkillVersionBackfillChange workflowAiSkillVersionBackfillChange =
            new WorkflowAiSkillVersionBackfillChange();

        workflowAiSkillVersionBackfillChange.execute(database);

        assertThat(workflowAiSkillVersionBackfillChange.getConfirmationMessage()).isEqualTo(
            "Recorded 1 skill versions for 1 published workflows and skipped 0 unreadable workflows");
        assertThat(findRecordedVersions(tenantSchema)).containsExactly("tenant-workflow:12:0:1200");
        assertThat(findRecordedVersions(defaultSchema)).isEmpty();
    }

    @Test
    void testPinnedDisabledAndRepeatedReferencesGetOneUnpinnedRow() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);
        insertSkill(defaultSchema, 15);

        insertPublishedProjectWorkflow(
            defaultSchema, "workflow-1", JSON,
            """
                {
                    "tasks": [
                        {
                            "name": "claudeCode_1",
                            "type": "claudeCode/v1/chat",
                            "parameters": {"skills": [12], "skillVersions": [{"skillId": 12, "version": 3}]}
                        },
                        {"name": "claudeCode_2", "type": "claudeCode/v1/chat", "parameters": {"skills": [12]}},
                        {
                            "name": "claudeCode_3",
                            "type": "claudeCode/v1/chat",
                            "disabled": true,
                            "parameters": {"skills": [15]}
                        }
                    ]
                }
                """);

        MigrationResult migrationResult = workflowAiSkillVersionBackfillMigrator.migrate(null);

        assertThat(migrationResult).isEqualTo(new MigrationResult(1, 2, 0));
        assertThat(findRecordedVersions(defaultSchema))
            .containsExactly("workflow-1:12:0:1200", "workflow-1:15:0:1500");
    }

    @Test
    void testDatabaseErrorFailsTheMigration() {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        jdbcTemplate.execute("DROP TABLE " + qualify(defaultSchema, "workflow_ai_skill_version"));

        assertThatThrownBy(() -> workflowAiSkillVersionBackfillMigrator.migrate(null))
            .isInstanceOf(BadSqlGrammarException.class);
    }

    private void createSkillTables(String schema) {
        jdbcTemplate.execute(
            "CREATE TABLE " + qualify(schema, "ai_skill_version") +
                " (id BIGINT PRIMARY KEY, ai_skill_id BIGINT NOT NULL, version INT NOT NULL)");
        jdbcTemplate.execute(
            "CREATE TABLE " + qualify(schema, "workflow_ai_skill_version") +
                " (id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, workflow_id VARCHAR(256) NOT NULL, " +
                "ai_skill_id BIGINT NOT NULL, pinned_version INT DEFAULT 0 NOT NULL, " +
                "ai_skill_version_id BIGINT NOT NULL, UNIQUE (workflow_id, ai_skill_id, pinned_version))");
    }

    private void createTenantSchema() {
        jdbcTemplate.execute("CREATE SCHEMA tenant_1");

        tenantSchema = jdbcTemplate.queryForObject(
            "SELECT schema_name FROM information_schema.schemata WHERE LOWER(schema_name) = 'tenant_1'", String.class);

        createSkillTables(tenantSchema);

        for (String schema : List.of(defaultSchema, tenantSchema)) {
            createWorkflowTables(schema);
            insertSkill(schema, 12);
        }

        insertPublishedProjectWorkflow(defaultSchema, "default-workflow", JSON, definition("12"));
        insertPublishedProjectWorkflow(tenantSchema, "tenant-workflow", JSON, definition("12"));
    }

    private void createWorkflowTables(String schema) {
        jdbcTemplate.execute(
            "CREATE TABLE " + qualify(schema, "workflow") +
                " (id VARCHAR(256) PRIMARY KEY, definition TEXT NOT NULL, format INT NOT NULL)");

        for (String owner : List.of("project", "integration")) {
            jdbcTemplate.execute(
                "CREATE TABLE " + qualify(schema, owner + "_version") + " (" + owner + "_id BIGINT NOT NULL, " +
                    "version INT NOT NULL, status INT NOT NULL)");
            jdbcTemplate.execute(
                "CREATE TABLE " + qualify(schema, owner + "_workflow") + " (" + owner + "_id BIGINT NOT NULL, " +
                    owner + "_version INT NOT NULL, workflow_id VARCHAR(256) NOT NULL)");
        }
    }

    private static String definition(String skills) {
        return "{\"tasks\": [{\"name\": \"claudeCode_1\", \"type\": \"claudeCode/v1/chat\", " +
            "\"parameters\": {\"skills\": [" + skills + "]}}]}";
    }

    private List<String> findRecordedVersions(String schema) {
        return jdbcTemplate.query(
            "SELECT workflow_id, ai_skill_id, pinned_version, ai_skill_version_id FROM " +
                qualify(schema, "workflow_ai_skill_version") + " ORDER BY workflow_id, ai_skill_id, pinned_version",
            (resultSet, rowNumber) -> resultSet.getString("workflow_id") + ":" + resultSet.getLong("ai_skill_id") +
                ":" + resultSet.getInt("pinned_version") + ":" + resultSet.getLong("ai_skill_version_id"));
    }

    private void insertPublishedProjectWorkflow(String schema, String workflowId, int format, String definition) {
        Integer versionCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + qualify(schema, "project_version"), Integer.class);

        if (versionCount != null && versionCount == 0) {
            insertVersion(schema, "project", 1, 1, PUBLISHED);
        }

        insertWorkflow(schema, "project", 1, 1, workflowId, format, definition);
    }

    private void insertSkill(String schema, long aiSkillId) {
        jdbcTemplate.update(
            "INSERT INTO " + qualify(schema, "ai_skill_version") + " (id, ai_skill_id, version) VALUES (?, ?, 1)",
            aiSkillId * 100, aiSkillId);
    }

    private void insertVersion(String schema, String owner, long ownerId, int version, int status) {
        jdbcTemplate.update(
            "INSERT INTO " + qualify(schema, owner + "_version") + " (" + owner +
                "_id, version, status) VALUES (?, ?, ?)",
            ownerId, version, status);
    }

    private void insertWorkflow(
        String schema, String owner, long ownerId, int version, String workflowId, int format, String definition) {

        jdbcTemplate.update(
            "INSERT INTO " + qualify(schema, "workflow") + " (id, definition, format) VALUES (?, ?, ?)", workflowId,
            definition, format);
        jdbcTemplate.update(
            "INSERT INTO " + qualify(schema, owner + "_workflow") + " (" + owner + "_id, " + owner +
                "_version, workflow_id) VALUES (?, ?, ?)",
            ownerId, version, workflowId);
    }

    private static String qualify(String schema, String tableName) {
        return "\"" + schema + "\"." + tableName;
    }
}
