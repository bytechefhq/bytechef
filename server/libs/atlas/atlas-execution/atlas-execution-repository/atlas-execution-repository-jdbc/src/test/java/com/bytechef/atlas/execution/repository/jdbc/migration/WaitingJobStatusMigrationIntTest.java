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

package com.bytechef.atlas.execution.repository.jdbc.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
class WaitingJobStatusMigrationIntTest {

    private static final String CHANGELOG_DIRECTORY = "config/liquibase/changelog/atlas/execution/";
    private static final String H2 = "h2";
    private static final String INIT_CHANGELOG_FILE =
        CHANGELOG_DIRECTORY + "00000000000001_atlas_execution_init.xml";
    private static final String CHANGELOG_FILE =
        CHANGELOG_DIRECTORY + "20261224000001_atlas_execution_moved_waiting_jobs_to_waiting_status.xml";
    private static final String POSTGRESQL_14 = "postgres:14-alpine";
    private static final String POSTGRESQL_16 = "postgres:16-alpine";

    private static final Map<String, PostgreSQLContainer<?>> POSTGRESQL_CONTAINERS = Map.of(
        POSTGRESQL_14, new PostgreSQLContainer<>(POSTGRESQL_14), POSTGRESQL_16,
        new PostgreSQLContainer<>(POSTGRESQL_16));

    private static final int STATUS_STARTED = 1;
    private static final int STATUS_COMPLETED = 2;
    private static final int STATUS_CANCELLED = 5;
    private static final int STATUS_STOPPED = 4;
    private static final int STATUS_WAITING = 7;
    private static final int TASK_EXECUTION_STATUS_COMPLETED = 2;

    private Connection connection;
    private JdbcTemplate jdbcTemplate;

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
    void testJobsWithAnOpenWaitMoveToWaiting(String databaseName) throws Exception {
        connect(databaseName);

        // A suspended step is stored as completed while the job waits.
        long approvalTaskExecutionId = insertTaskExecution(TASK_EXECUTION_STATUS_COMPLETED);

        long approvalJobId = insertJob(
            STATUS_STOPPED,
            "{\"jobResumeId\":\"a:1\",\"approvalResume\":true,\"taskExecutionResumeId\":" + approvalTaskExecutionId +
                "}");
        long subflowJobId = insertJob(
            STATUS_STOPPED, "{\"jobResumeId\":\"b:1\",\"subflowResume\":true,\"taskExecutionResumeId\":"
                + approvalTaskExecutionId + "}");
        long waitForApprovalJobId = insertJob(STATUS_STOPPED, "{\"waitForApproval\":true}");
        long waitForApprovalAfterResumedSuspendJobId = insertJob(
            STATUS_STOPPED,
            "{\"waitForApproval\":true,\"jobResumeId\":\"c:1\",\"consumedJobResumeId\":\"c:1\"}");
        long queuedSuspendsJobId = insertJob(
            STATUS_STOPPED,
            "{\"jobResumeId\":\"d:2\",\"consumedJobResumeId\":\"d:1\",\"queuedSuspends\":[{\"jobResumeId\":\"d:3\"," +
                "\"taskExecutionResumeId\":5}]}");

        runChangelog(CHANGELOG_FILE);

        assertMovedToWaiting(approvalJobId);
        assertMovedToWaiting(subflowJobId);
        assertMovedToWaiting(waitForApprovalJobId);
        assertMovedToWaiting(waitForApprovalAfterResumedSuspendJobId);
        assertMovedToWaiting(queuedSuspendsJobId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testStoppedJobsStayStopped(String databaseName) throws Exception {
        connect(databaseName);

        long stoppedByUserJobId = insertJob(STATUS_STOPPED, "{\"environmentId\":0}");
        long stoppedAfterResumeJobId = insertJob(
            STATUS_STOPPED, "{\"jobResumeId\":\"a:1\",\"consumedJobResumeId\":\"a:1\",\"waitForApproval\":false}");
        long nullMetadataJobId = insertJob(STATUS_STOPPED, null);
        long nestedKeyJobId = insertJob(STATUS_STOPPED, "{\"input\":{\"jobResumeId\":\"c:1\"}}");
        long unreadableMetadataJobId = insertJob(STATUS_STOPPED, "{\"jobResumeId\":");

        runChangelog(CHANGELOG_FILE);

        assertUnchanged(stoppedByUserJobId, STATUS_STOPPED);
        assertUnchanged(stoppedAfterResumeJobId, STATUS_STOPPED);
        assertUnchanged(nullMetadataJobId, STATUS_STOPPED);
        assertUnchanged(nestedKeyJobId, STATUS_STOPPED);
        assertUnchanged(unreadableMetadataJobId, STATUS_STOPPED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testJobsInAnotherStatusAreNotChanged(String databaseName) throws Exception {
        connect(databaseName);

        long startedJobId = insertJob(STATUS_STARTED, "{\"jobResumeId\":\"a:1\"}");
        long completedJobId = insertJob(STATUS_COMPLETED, "{\"jobResumeId\":\"b:1\"}");
        long cancelledJobId = insertJob(STATUS_CANCELLED, "{\"waitForApproval\":true}");

        runChangelog(CHANGELOG_FILE);

        assertUnchanged(startedJobId, STATUS_STARTED);
        assertUnchanged(completedJobId, STATUS_COMPLETED);
        assertUnchanged(cancelledJobId, STATUS_CANCELLED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        H2, POSTGRESQL_14, POSTGRESQL_16
    })
    void testMoreJobsThanOneBatchMoveAndASecondRunChangesNothing(String databaseName) throws Exception {
        connect(databaseName);

        for (int index = 0; index < 1201; index++) {
            insertJob(
                STATUS_STOPPED,
                index % 2 == 0 ? "{\"jobResumeId\":\"" + index + ":1\"}"
                    : "{\"jobResumeId\":\"x\",\"consumedJobResumeId\":\"x\"}");
        }

        WaitingJobStatusMigrator waitingJobStatusMigrator = new WaitingJobStatusMigrator(jdbcTemplate);

        assertThat(waitingJobStatusMigrator.migrate()).isEqualTo(601);
        assertThat(waitingJobStatusMigrator.migrate()).isZero();
        assertThat(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM job WHERE status = ?", Integer.class, STATUS_STOPPED))
                .isEqualTo(600);
    }

    private void assertMovedToWaiting(long jobId) {
        assertThat(getStatus(jobId)).isEqualTo(STATUS_WAITING);
        assertThat(getEndDate(jobId)).isNull();
    }

    private void assertUnchanged(long jobId, int status) {
        assertThat(getStatus(jobId)).isEqualTo(status);
        assertThat(getEndDate(jobId)).isNotNull();
    }

    private void connect(String databaseName) throws SQLException, LiquibaseException {
        if (H2.equals(databaseName)) {
            connection = DriverManager.getConnection(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";CASE_INSENSITIVE_IDENTIFIERS=TRUE;NON_KEYWORDS=KEY,VALUE,USER");
        } else {
            PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(databaseName);

            connection = DriverManager.getConnection(
                postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(),
                postgreSQLContainer.getPassword());
        }

        jdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(connection, true));

        if (!H2.equals(databaseName)) {
            jdbcTemplate.execute("DROP SCHEMA public CASCADE");
            jdbcTemplate.execute("CREATE SCHEMA public");
        }

        runChangelog(INIT_CHANGELOG_FILE);
    }

    private Timestamp getEndDate(long jobId) {
        return jdbcTemplate.queryForObject("SELECT end_date FROM job WHERE id = ?", Timestamp.class, jobId);
    }

    private long getId(String sql) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql, Long.class));
    }

    private Integer getStatus(long jobId) {
        return jdbcTemplate.queryForObject("SELECT status FROM job WHERE id = ?", Integer.class, jobId);
    }

    private long insertJob(int status, String metadata) {
        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.update(
            "INSERT INTO job (workflow_id, status, current_task, priority, metadata, start_date, end_date, " +
                "created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('workflow', ?, 0, 0, ?, ?, ?, ?, 'system', ?, 'system', 0)",
            status, metadata, now, now, now, now);

        return getId("SELECT MAX(id) FROM job");
    }

    private long insertTaskExecution(int status) {
        long jobId = insertJob(STATUS_STARTED, null);

        Timestamp now = Timestamp.from(Instant.now());

        jdbcTemplate.update(
            "INSERT INTO task_execution (job_id, status, progress, execution_time, max_retries, priority, " +
                "retry_attempts, retry_delay, retry_delay_factor, task_number, workflow_task, created_date, " +
                "created_by, last_modified_date, last_modified_by) " +
                "VALUES (?, ?, 0, 0, 0, 0, 0, '1s', 0, 0, '{}', ?, 'system', ?, 'system')",
            jobId, status, now, now);

        return getId("SELECT MAX(id) FROM task_execution");
    }

    private void runChangelog(String changelogFile) throws LiquibaseException {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, changelogFile)
            .execute();
    }
}
