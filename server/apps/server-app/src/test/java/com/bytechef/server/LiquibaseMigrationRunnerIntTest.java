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

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.changelog.ChangeSet;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringResourceAccessor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
class LiquibaseMigrationRunnerIntTest {

    @ParameterizedTest
    @CsvSource({
        "postgres:14-alpine, ce", "postgres:14-alpine, ee", "postgres:16-alpine, ce", "postgres:16-alpine, ee"
    })
    void testMigrationRunCompletesAndShutsDown(String image, String edition) throws SQLException {
        try (PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>(image)) {
            postgreSQLContainer.start();

            ConfigurableApplicationContext applicationContext = runMigration(postgreSQLContainer, edition);

            assertThat(applicationContext.isActive()).isFalse();
            assertThat(countAppliedChangeSets(postgreSQLContainer)).isPositive();
        }
    }

    @Test
    void testWorkflowPublishedInAnOldReleaseUsesVersionOneOfItsSkill() throws Exception {
        try (PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>("postgres:14-alpine")) {
            postgreSQLContainer.start();

            try (Connection connection = openConnection(postgreSQLContainer);
                Statement statement = connection.createStatement()) {

                updateBefore(connection, "20240604153061");

                statement.execute(
                    "INSERT INTO workspace (id, name, created_date, created_by, last_modified_date, " +
                        "last_modified_by, version) VALUES (1, 'old', now(), 'system', now(), 'system', 0)");
                statement.execute(
                    "INSERT INTO project (id, name, workspace_id, created_date, created_by, last_modified_date, " +
                        "last_modified_by, version) VALUES (1, 'old', 1, now(), 'system', now(), 'system', 0)");
                statement.execute("INSERT INTO project_version (project_id, version, status) VALUES (1, 1, 1)");
                statement.execute(
                    "INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date, " +
                        "last_modified_by, version) VALUES ('old-workflow', '{\"triggers\": [{\"name\": " +
                        "\"trigger_1\", \"type\": \"manual/v1/manual\"}], \"tasks\": [{\"name\": " +
                        "\"claudeCode_1\", \"type\": \"claudeCode/v1/chat\", \"parameters\": {\"skills\": " +
                        "[12]}}]}', 0, now(), 'system', now(), 'system', 0)");
                statement.execute(
                    "INSERT INTO project_workflow (project_id, project_version, workflow_id, " +
                        "workflow_reference_code) VALUES (1, 1, 'old-workflow', " +
                        "'7b0c1a52-3f0e-4f7e-9a55-0c8a7d1f2e11')");

                connection.commit();

                updateBefore(connection, "20261230000001-1");

                statement.execute(
                    "INSERT INTO ai_skill (id, name, skill_file, created_date, created_by, last_modified_date, " +
                        "last_modified_by, version) VALUES (12, 'skill', 'file', now(), 'system', now(), 'system', 0)");

                connection.commit();
            }

            runMigration(postgreSQLContainer, "ee");

            try (Connection connection = openConnection(postgreSQLContainer)) {
                JdbcTemplate jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

                List<String> recordedVersions = jdbcTemplate.queryForList(
                    "SELECT workflow_id || ':' || ai_skill_version.ai_skill_id || ':' || version " +
                        "FROM workflow_ai_skill_version JOIN ai_skill_version " +
                        "ON ai_skill_version.id = ai_skill_version_id",
                    String.class);

                assertThat(recordedVersions).containsExactly("old-workflow:12:1");
            }
        }
    }

    private static int countAppliedChangeSets(PostgreSQLContainer<?> postgreSQLContainer) throws SQLException {
        try (Connection connection = openConnection(postgreSQLContainer);
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM databasechangelog")) {

            if (resultSet.next()) {
                return resultSet.getInt(1);
            }

            return 0;
        }
    }

    private static Connection openConnection(PostgreSQLContainer<?> postgreSQLContainer) throws SQLException {
        return DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
    }

    private static ConfigurableApplicationContext runMigration(
        PostgreSQLContainer<?> postgreSQLContainer, String edition) {

        return SpringApplication.run(
            ServerApplication.class, "--spring.profiles.active=liquibase,testint", "--bytechef.edition=" + edition,
            "--bytechef.datasource.url=" + postgreSQLContainer.getJdbcUrl(),
            "--bytechef.datasource.username=" + postgreSQLContainer.getUsername(),
            "--bytechef.datasource.password=" + postgreSQLContainer.getPassword());
    }

    private static void updateBefore(Connection connection, String changeSetId) throws LiquibaseException {
        Contexts contexts = new Contexts("mono", "dev");
        LabelExpression labelExpression = new LabelExpression();
        DatabaseFactory databaseFactory = DatabaseFactory.getInstance();

        Liquibase liquibase = new Liquibase(
            "config/liquibase/master.xml", new SpringResourceAccessor(new DefaultResourceLoader()),
            databaseFactory.findCorrectDatabaseImplementation(new JdbcConnection(connection)));

        liquibase.setChangeLogParameter("billing.enabled", "false");

        List<String> changeSetIds = liquibase.listUnrunChangeSets(contexts, labelExpression)
            .stream()
            .map(ChangeSet::getId)
            .toList();

        int index = changeSetIds.indexOf(changeSetId);

        assertThat(index).as("Position of changeset " + changeSetId)
            .isPositive();

        liquibase.update(index, contexts, labelExpression);
    }
}
