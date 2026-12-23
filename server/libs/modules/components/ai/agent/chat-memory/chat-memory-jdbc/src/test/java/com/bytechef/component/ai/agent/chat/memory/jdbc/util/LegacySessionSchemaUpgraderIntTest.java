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

package com.bytechef.component.ai.agent.chat.memory.jdbc.util;

import static org.assertj.core.api.Assertions.assertThat;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Creates the tables as the community Spring AI Session library did in a user's own database, fills them, and reads
 * them after the upgrade that runs when an agent uses the database.
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("SQL_INJECTION_JDBC")
@Testcontainers
class LegacySessionSchemaUpgraderIntTest {

    @Container
    private static final MySQLContainer<?> MYSQL_CONTAINER = new MySQLContainer<>("mysql:8.4");

    @Container
    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:14-alpine");

    private Connection connection;

    @Test
    void testUpgradeKeepsTheSessionsOfAPostgreSqlDatabase() throws Exception {
        assertUpgradeKeepsTheSessions(
            new DriverManagerDataSource(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword()),
            "postgresql");
    }

    @Test
    void testUpgradeKeepsTheSessionsOfAMySqlDatabase() throws Exception {
        assertUpgradeKeepsTheSessions(
            new DriverManagerDataSource(
                MYSQL_CONTAINER.getJdbcUrl(), MYSQL_CONTAINER.getUsername(), MYSQL_CONTAINER.getPassword()),
            "mysql");
    }

    @Test
    void testUpgradeKeepsTheSessionsOfAnH2Database() throws Exception {
        assertUpgradeKeepsTheSessions(
            new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"), "h2");
    }

    @Test
    void testServersThatUpgradeAPostgreSqlDatabaseAtTheSameTimeTakeTurns() throws Exception {
        assertConcurrentUpgradesSucceed(
            new DriverManagerDataSource(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword()),
            "postgresql");
    }

    @Test
    void testServersThatUpgradeAMySqlDatabaseAtTheSameTimeTakeTurns() throws Exception {
        assertConcurrentUpgradesSucceed(
            new DriverManagerDataSource(
                MYSQL_CONTAINER.getJdbcUrl(), MYSQL_CONTAINER.getUsername(), MYSQL_CONTAINER.getPassword()),
            "mysql");
    }

    @Test
    void testUpgradeKeepsAMessageWithUnreadableParts() throws Exception {
        DataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");

        createLegacyTables(dataSource, "h2");

        try (Connection dataSourceConnection = dataSource.getConnection()) {
            connection = dataSourceConnection;

            execute(
                "INSERT INTO AI_SESSION (id, user_id, created_at, metadata) VALUES " +
                    "('session-1', 'user-1', '2026-10-01 10:00:00', 'null')");

            insertEvent("event-1", "ASSISTANT", "answer", "[null]", false, false, "null");
            insertEvent("event-2", "TOOL", null, "null", false, false, null);
        }

        SessionChatMemoryUtils.initializeSchema(dataSource);

        SessionRepository sessionRepository = SessionChatMemoryUtils.createSessionRepository(dataSource);

        List<SessionEvent> events = sessionRepository.findEvents("session-1", EventFilter.active());

        assertThat(events).extracting(SessionEvent::getId)
            .containsExactly("event-1", "event-2");
        assertThat(events.getFirst()
            .getMessage()
            .getText()).isEqualTo("answer");
    }

    private void assertConcurrentUpgradesSucceed(DataSource dataSource, String schemaName) throws Exception {
        createLegacyTables(dataSource, schemaName);

        try (Connection dataSourceConnection = dataSource.getConnection()) {
            connection = dataSourceConnection;

            insertLegacyRows();
        }

        int serverCount = 4;
        CyclicBarrier cyclicBarrier = new CyclicBarrier(serverCount);
        List<Future<?>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(serverCount)) {
            for (int i = 0; i < serverCount; i++) {
                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await();

                    LegacySessionSchemaUpgrader.upgrade(
                        dataSource, "mysql".equals(schemaName) ? "MySQL" : "PostgreSQL");

                    return null;
                }));
            }

            for (Future<?> future : futures) {
                future.get();
            }
        }

        SessionRepository sessionRepository = SessionChatMemoryUtils.createSessionRepository(dataSource);

        assertThat(sessionRepository.findEvents("session-1", EventFilter.active())).extracting(SessionEvent::getId)
            .containsExactly("event-2", "event-3", "event-4", "event-5", "event-6");
    }

    private static void createLegacyTables(DataSource dataSource, String schemaName) {
        ResourceDatabasePopulator resourceDatabasePopulator = new ResourceDatabasePopulator(
            new ByteArrayResource(
                "DROP TABLE IF EXISTS AI_SESSION_INDEX; DROP TABLE IF EXISTS AI_SESSION_EVENT; DROP TABLE IF EXISTS AI_SESSION;"
                    .getBytes(StandardCharsets.UTF_8)),
            new ClassPathResource("legacy-session-schema/schema-" + schemaName + ".sql"));

        DatabasePopulatorUtils.execute(resourceDatabasePopulator, dataSource);
    }

    private void assertUpgradeKeepsTheSessions(DataSource dataSource, String schemaName) throws SQLException {
        createLegacyTables(dataSource, schemaName);

        try (Connection dataSourceConnection = dataSource.getConnection()) {
            connection = dataSourceConnection;

            insertLegacyRows();
        }

        SessionChatMemoryUtils.initializeSchema(dataSource);
        SessionChatMemoryUtils.initializeSchema(dataSource);

        SessionRepository sessionRepository = SessionChatMemoryUtils.createSessionRepository(dataSource);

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

    private void insertLegacyRows() throws SQLException {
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
}
