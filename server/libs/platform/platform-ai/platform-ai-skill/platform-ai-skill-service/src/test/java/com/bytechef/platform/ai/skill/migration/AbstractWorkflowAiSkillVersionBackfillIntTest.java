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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
abstract class AbstractWorkflowAiSkillVersionBackfillIntTest {

    private static final String CHANGELOG_FILE =
        "config/liquibase/changelog/ai/skill/20261230000002_workflow_ai_skill_version_backfill.xml";
    private static final int DRAFT = 0;
    private static final int JSON = 0;
    private static final int PUBLISHED = 1;

    private Connection connection;
    private String defaultSchema;
    private JdbcTemplate jdbcTemplate;
    private String tenantSchema;

    protected abstract Connection openConnection() throws SQLException;

    @BeforeEach
    void beforeEach() throws SQLException {
        connection = openConnection();

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        defaultSchema = jdbcTemplate.queryForObject("SELECT current_schema()", String.class);

        createSkillTables(defaultSchema);
    }

    @AfterEach
    void afterEach() throws SQLException {
        connection.close();
    }

    @Test
    void testPublishedProjectAndIntegrationWorkflowsGetRowsAndDraftsGetNone() throws LiquibaseException {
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

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly(
            "published-integration:12:0:1200", "published-project:12:0:1200");
    }

    @Test
    void testReferenceNestedInALoopIsRecorded() throws LiquibaseException {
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

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("nested:12:0:1200");
    }

    @Test
    void testMissingSkillIsSkipped() throws LiquibaseException {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("99, 12"));

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1200");
    }

    @Test
    void testMissingIntegrationWorkflowTableIsSkipped() throws LiquibaseException {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        jdbcTemplate.execute("DROP TABLE " + qualify(defaultSchema, "integration_workflow"));

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1200");
    }

    @Test
    void testDatabaseWithoutWorkflowTablesIsLeftAlone() throws LiquibaseException {
        runChangelog(defaultSchema);

    }

    @Test
    void testOnlyTheExactSkillIdIsRecorded() throws LiquibaseException {
        createWorkflowTables(defaultSchema);

        for (long aiSkillId : List.of(1L, 2L, 12L, 15L, 123L)) {
            insertSkill(defaultSchema, aiSkillId);
        }

        insertPublishedProjectWorkflow(defaultSchema, "first", JSON, definition("12, 15"));
        insertPublishedProjectWorkflow(defaultSchema, "last", JSON, definition("\n15,\n12\n"));
        insertPublishedProjectWorkflow(defaultSchema, "text", JSON, definition("\"=skill\", \"123\""));
        insertPublishedProjectWorkflow(defaultSchema, "empty", JSON, definition(""));

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly(
            "first:12:0:1200", "first:15:0:1500", "last:12:0:1200", "last:15:0:1500", "text:123:0:12300");
    }

    @Test
    void testDefinitionsThatAreNotJsonDoNotStopTheUpgrade() throws LiquibaseException {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(defaultSchema, "a-not-json", JSON, "{ not json");
        insertPublishedProjectWorkflow(defaultSchema, "b-null", JSON, "null");
        insertPublishedProjectWorkflow(defaultSchema, "c-readable", JSON, definition("12"));

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("c-readable:12:0:1200");
    }

    @Test
    void testSkillsOfOtherComponentsAreIgnored() throws LiquibaseException {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        insertPublishedProjectWorkflow(
            defaultSchema, "other", JSON,
            "{\"tasks\": [{\"name\": \"other_1\", \"type\": \"other/v1/chat\", \"parameters\": {\"skills\": [12]}}]}");

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).isEmpty();
    }

    @Test
    void testExistingRowIsLeftAlone() throws LiquibaseException {
        createWorkflowTables(defaultSchema);
        insertSkill(defaultSchema, 12);

        jdbcTemplate.update(
            "INSERT INTO " + qualify(defaultSchema, "ai_skill_version") +
                " (id, ai_skill_id, version) VALUES (1201, 12, 2)");
        jdbcTemplate.update(
            "INSERT INTO " + qualify(defaultSchema, "workflow_ai_skill_version") +
                " (workflow_id, ai_skill_id, pinned_version, ai_skill_version_id) VALUES ('workflow-1', 12, 0, 1201)");

        insertPublishedProjectWorkflow(defaultSchema, "workflow-1", JSON, definition("12"));

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema)).containsExactly("workflow-1:12:0:1201");
    }

    @Test
    void testOnlyTheGivenSchemaIsMigrated() throws LiquibaseException {
        createTenantSchema();

        runChangelog(tenantSchema);

        assertThat(findRecordedVersions(tenantSchema)).containsExactly("tenant-workflow:12:0:1200");
        assertThat(findRecordedVersions(defaultSchema)).isEmpty();
    }

    @Test
    void testPinnedDisabledAndRepeatedReferencesGetOneUnpinnedRow() throws LiquibaseException {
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

        runChangelog(defaultSchema);

        assertThat(findRecordedVersions(defaultSchema))
            .containsExactly("workflow-1:12:0:1200", "workflow-1:15:0:1500");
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

    private void runChangelog(String schema) throws LiquibaseException {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        database.setDefaultSchemaName(schema);

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, CHANGELOG_FILE)
            .execute();
    }

    private static String qualify(String schema, String tableName) {
        return "\"" + schema + "\"." + tableName;
    }
}
