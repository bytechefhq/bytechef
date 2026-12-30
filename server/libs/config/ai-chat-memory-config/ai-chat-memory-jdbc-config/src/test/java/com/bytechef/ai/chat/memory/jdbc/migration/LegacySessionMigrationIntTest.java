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

package com.bytechef.ai.chat.memory.jdbc.migration;

import static org.assertj.core.api.Assertions.assertThat;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import org.h2.jdbcx.JdbcDataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.jdbc.JdbcSessionRepository;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Creates the session tables as a released version did, fills them, and reads them with the current session repository
 * after the migration.
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_JDBC")
class LegacySessionMigrationIntTest {

    private static final String CHANGELOG_DIRECTORY = "config/liquibase/changelog/platform/ai/chat_memory/";
    private static final String CREATE_TABLES_CHANGELOG_FILE =
        CHANGELOG_DIRECTORY + "20261002000001_spring_ai_session_schema.xml";
    private static final String MIGRATION_CHANGELOG_FILE =
        CHANGELOG_DIRECTORY + "20261222120000_spring_ai_session_schema_2_1.xml";
    private static final String POSTGRESQL_14 = "postgres:14-alpine";
    private static final String POSTGRESQL_16 = "postgres:16-alpine";

    private static final Map<String, PostgreSQLContainer<?>> POSTGRESQL_CONTAINERS = Map.of(
        POSTGRESQL_14, new PostgreSQLContainer<>(POSTGRESQL_14), POSTGRESQL_16,
        new PostgreSQLContainer<>(POSTGRESQL_16));

    private Connection connection;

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
        POSTGRESQL_14, POSTGRESQL_16
    })
    void testStoredSessionsAreReadableAfterTheMigration(String image) throws Exception {
        connectToPostgreSQL(image);

        assertStoredSessionsAreReadableAfterTheMigration(null);
    }

    @Test
    void testStoredSessionsOfATenantSchemaAreReadableAfterTheMigration() throws Exception {
        connectToPostgreSQL(POSTGRESQL_16);

        execute("SET search_path TO bytechef_000001");

        assertStoredSessionsAreReadableAfterTheMigration("bytechef_000001");
    }

    @Test
    void testMigrationSucceedsWhileAServerOfThePreviousVersionAddsEvents() throws Exception {
        connectToPostgreSQL(POSTGRESQL_16);

        runChangelog(CREATE_TABLES_CHANGELOG_FILE, null);

        execute(
            "INSERT INTO AI_SESSION (id, user_id, created_at) SELECT 'session-' || i, 'user-1', " +
                "'2026-10-01 10:00:00' FROM generate_series(1, 200) i");
        execute(
            "INSERT INTO AI_SESSION_EVENT (id, session_id, timestamp, message_type, message_content) " +
                "SELECT 'event-' || i || '-' || j, 'session-' || i, '2026-10-01 10:00:01', 'USER', 'question' " +
                "FROM generate_series(1, 200) i, generate_series(1, 20) j");

        connection.commit();

        AtomicBoolean migrated = new AtomicBoolean();
        AtomicInteger addedEventCount = new AtomicInteger();
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(POSTGRESQL_16);

        Thread previousServerThread = Thread.ofVirtual()
            .start(() -> {
                try (
                    Connection previousServerConnection = DriverManager.getConnection(
                        postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(),
                        postgreSQLContainer.getPassword());
                    Statement statement = previousServerConnection.createStatement()) {

                    while (!migrated.get()) {
                        int eventNumber = addedEventCount.get();

                        statement.executeUpdate(
                            "INSERT INTO AI_SESSION_EVENT (id, session_id, timestamp, message_type, message_content) " +
                                "VALUES ('added-" + eventNumber + "', 'session-" + (eventNumber % 200 + 1) +
                                "', '2026-10-01 10:00:02', 'USER', 'added')");

                        addedEventCount.incrementAndGet();
                    }
                } catch (SQLException sqlException) {
                    // The payload column is required once the migration is complete
                    migrated.set(true);
                }
            });

        try {
            runChangelog(MIGRATION_CHANGELOG_FILE, null);
        } finally {
            migrated.set(true);

            previousServerThread.join();
        }

        assertThat(addedEventCount.get()).isPositive();

        try (
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT count(*) FROM AI_SESSION_EVENT")) {

            int eventCount = resultSet.next() ? resultSet.getInt(1) : 0;

            assertThat(eventCount).isEqualTo(4000 + addedEventCount.get());
        }
    }

    @Test
    void testStoredSessionsAreReadableAfterTheMigrationOnH2() throws Exception {
        JdbcDataSource jdbcDataSource = new JdbcDataSource();

        jdbcDataSource
            .setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE");

        connection = jdbcDataSource.getConnection();

        assertStoredSessionsAreReadableAfterTheMigration(null);
    }

    private void assertStoredSessionsAreReadableAfterTheMigration(@Nullable String schemaName) throws Exception {
        runChangelog(CREATE_TABLES_CHANGELOG_FILE, schemaName);

        execute(
            "INSERT INTO AI_SESSION (id, user_id, created_at, expires_at, metadata, event_version) VALUES " +
                "('session-1', 'user-1', '2026-10-01 10:00:00', '2099-10-01 10:00:00', '{\"title\":\"Leads\"}', 5)");
        execute(
            "INSERT INTO AI_SESSION (id, user_id, created_at) VALUES ('session-2', 'user-2', '2026-10-02 10:00:00')");

        insertEvent("event-1", "USER", "archived question", null, false, true, null);
        insertEvent("event-2", "USER", "Summary of the conversation", null, true, false, "{\"key\":\"value\"}");
        insertEvent("event-3", "USER", "question", null, false, false, "{}");
        insertEvent(
            "event-4", "ASSISTANT", "", "[{\"id\":\"call-1\",\"type\":\"function\",\"name\":\"tool\"," +
                "\"arguments\":\"{}\"}]",
            false, false, null);
        insertEvent(
            "event-5", "TOOL", null, "[{\"id\":\"call-1\",\"name\":\"tool\",\"responseData\":\"found\"}]", false,
            false, null);
        insertEvent("event-6", "ASSISTANT", "answer", null, false, false, null);

        connection.commit();

        runChangelog(MIGRATION_CHANGELOG_FILE, schemaName);

        connection.setAutoCommit(true);

        SessionRepository sessionRepository = JdbcSessionRepository.builder()
            .dataSource(new SingleConnectionDataSource(connection, true))
            .build();

        Session session = sessionRepository.findById("session-1");

        assertThat(session).isNotNull();
        assertThat(session.metadata())
            .containsOnly(
                Map.entry("title", "Leads"), Map.entry(SessionAttributes.PRINCIPAL_NAME, "user-1"));
        assertThat(session.createdAt()).isEqualTo("2026-10-01T10:00:00Z");
        assertThat(session.expiresAt()).isEqualTo("2099-10-01T10:00:00Z");
        assertThat(sessionRepository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "user-2"))
            .extracting(Session::id)
            .containsExactly("session-2");

        List<SessionEvent> events = sessionRepository.findEvents("session-1", EventFilter.all());

        assertThat(events).filteredOn(SessionEvent::hasMessage)
            .extracting(SessionEvent::getId)
            .containsExactly("event-1", "event-2", "event-3", "event-4", "event-5", "event-6");

        List<SessionEvent> activeEvents = sessionRepository.findEvents("session-1", EventFilter.active());

        assertThat(activeEvents).extracting(SessionEvent::getId)
            .containsExactly("event-2", "event-3", "event-4", "event-5", "event-6");

        SessionEvent summaryEvent = activeEvents.getFirst();

        assertThat(summaryEvent.isSynthetic()).isTrue();
        assertThat(summaryEvent.getMetadata()).containsEntry("key", "value");
        assertThat(summaryEvent.getTimestamp()).isEqualTo("2026-10-01T10:00:01Z");
        assertThat(activeEvents.get(2)
            .getMessage())
                .isInstanceOfSatisfying(
                    AssistantMessage.class, assistantMessage -> assertThat(assistantMessage.getToolCalls())
                        .containsExactly(new AssistantMessage.ToolCall("call-1", "function", "tool", "{}")));
        assertThat(activeEvents.get(3)
            .getMessage())
                .isInstanceOfSatisfying(
                    ToolResponseMessage.class, toolResponseMessage -> assertThat(toolResponseMessage.getResponses())
                        .containsExactly(new ToolResponseMessage.ToolResponse("call-1", "tool", "found")));

        sessionRepository.appendEvent(SessionEvent.builder()
            .id("event-7")
            .sessionId("session-1")
            .message(new UserMessage("a".repeat(5000)))
            .build());

        assertThat(sessionRepository.findEvents("session-1", EventFilter.active())).extracting(SessionEvent::getId)
            .containsExactly("event-2", "event-3", "event-4", "event-5", "event-6", "event-7");

        sessionRepository.save(Session.builder()
            .id("session-3")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-3")
            .build());

        assertThat(sessionRepository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "user-3")).hasSize(1);

        sessionRepository.delete("session-1");

        assertThat(sessionRepository.findById("session-1")).isNull();
    }

    private void connectToPostgreSQL(String image) throws SQLException {
        PostgreSQLContainer<?> postgreSQLContainer = POSTGRESQL_CONTAINERS.get(image);

        connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());

        execute("DROP SCHEMA IF EXISTS bytechef_000001 CASCADE");
        execute("DROP SCHEMA public CASCADE");
        execute("CREATE SCHEMA public");
        execute("CREATE SCHEMA bytechef_000001");
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void insertEvent(
        String id, String messageType, @Nullable String messageContent, @Nullable String messageData,
        boolean synthetic, boolean archived, @Nullable String metadata) throws SQLException {

        String sql = "INSERT INTO AI_SESSION_EVENT (id, session_id, timestamp, message_type, message_content, " +
            "message_data, synthetic, archived, metadata) VALUES (?, 'session-1', '2026-10-01 10:00:01', ?, ?, ?, " +
            "?, ?, ?)";

        try (PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setString(1, id);
            preparedStatement.setString(2, messageType);
            preparedStatement.setString(3, messageContent);
            preparedStatement.setString(4, messageData);
            preparedStatement.setBoolean(5, synthetic);
            preparedStatement.setBoolean(6, archived);
            preparedStatement.setString(7, metadata);

            preparedStatement.executeUpdate();
        }
    }

    private void runChangelog(String changelogFile, @Nullable String schemaName) throws Exception {
        Database database = DatabaseFactory.getInstance()
            .findCorrectDatabaseImplementation(new JdbcConnection(connection));

        if (schemaName != null) {
            database.setDefaultSchemaName(schemaName);
        }

        new CommandScope(UpdateCommandStep.COMMAND_NAME)
            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, changelogFile)
            .execute();
    }
}
