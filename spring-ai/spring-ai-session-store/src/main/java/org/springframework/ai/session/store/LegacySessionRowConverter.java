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

package org.springframework.ai.session.store;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.store.LegacySessionEvents.LegacySessionEvent;
import org.springframework.ai.session.support.SessionEventCodec;
import org.springframework.ai.session.support.SessionEventCodec.EncodedEvent;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converts the rows that the community Spring AI Session library wrote to the {@code AI_SESSION} and
 * {@code AI_SESSION_EVENT} tables to the rows that the session repository of Spring AI 2.1 reads. The tables must
 * already have the columns of both versions, and {@code AI_SESSION_INDEX} must exist. A row is converted once, so the
 * conversion can be repeated. The caller owns the connection and its transaction.
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "SQL_INJECTION_JDBC", "SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING"
})
public final class LegacySessionRowConverter {

    private static final int MAX_BATCH_SIZE = 500;
    private static final int MAX_INDEXED_VALUE_LENGTH = 512;

    private final Connection connection;
    private final JsonMapper jsonMapper = JsonMapper.builder()
        .build();
    private final SessionEventCodec sessionEventCodec = new SessionEventCodec(jsonMapper);
    private final String tablePrefix;

    /**
     * @param tablePrefix the qualifier in front of the table names with its trailing dot, or an empty string
     */
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public LegacySessionRowConverter(Connection connection, String tablePrefix) {
        this.connection = Objects.requireNonNull(connection, "connection must not be null");
        this.tablePrefix = Objects.requireNonNull(tablePrefix, "tablePrefix must not be null");
    }

    /**
     * @return the number of converted sessions
     */
    public int convert() throws SQLException {
        convertUserIds();

        List<String> sessionIds = getLegacySessionIds();

        for (String sessionId : sessionIds) {
            convertEvents(sessionId);
        }

        fillMissingMetadata();

        return sessionIds.size();
    }

    private void convertUserIds() throws SQLException {
        List<LegacySessionRow> legacySessionRows = new ArrayList<>();

        String sql = "SELECT s.id, s.user_id, s.metadata FROM " + tablePrefix + "AI_SESSION s " +
            "WHERE s.user_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM " + tablePrefix + "AI_SESSION_INDEX i " +
            "WHERE i.session_id = s.id AND i.attr_name = ?)";

        try (PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setString(1, SessionAttributes.PRINCIPAL_NAME);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                while (resultSet.next()) {
                    legacySessionRows.add(
                        new LegacySessionRow(resultSet.getString(1), resultSet.getString(2), resultSet.getString(3)));
                }
            }
        }

        try (
            PreparedStatement updateStatement = connection.prepareStatement(
                "UPDATE " + tablePrefix + "AI_SESSION SET metadata = ? WHERE id = ?");
            PreparedStatement insertStatement = connection.prepareStatement(
                "INSERT INTO " + tablePrefix +
                    "AI_SESSION_INDEX (session_id, attr_name, attr_value) VALUES (?, ?, ?)")) {

            int batchSize = 0;

            for (LegacySessionRow legacySessionRow : legacySessionRows) {
                addUserIdToBatches(legacySessionRow, updateStatement, insertStatement);

                if (++batchSize == MAX_BATCH_SIZE) {
                    updateStatement.executeBatch();
                    insertStatement.executeBatch();

                    batchSize = 0;
                }
            }

            updateStatement.executeBatch();
            insertStatement.executeBatch();
        }
    }

    private void addUserIdToBatches(
        LegacySessionRow legacySessionRow, PreparedStatement updateStatement, PreparedStatement insertStatement)
        throws SQLException {

        Map<String, Object> metadata = new HashMap<>(readMetadata(legacySessionRow.metadata()));

        metadata.putIfAbsent(SessionAttributes.PRINCIPAL_NAME, legacySessionRow.userId());

        updateStatement.setString(1, sessionEventCodec.toJson(metadata));
        updateStatement.setString(2, legacySessionRow.id());

        updateStatement.addBatch();

        String principalName = String.valueOf(metadata.get(SessionAttributes.PRINCIPAL_NAME));

        insertStatement.setString(1, legacySessionRow.id());
        insertStatement.setString(2, SessionAttributes.PRINCIPAL_NAME);
        insertStatement.setString(
            3, principalName.substring(0, Math.min(principalName.length(), MAX_INDEXED_VALUE_LENGTH)));

        insertStatement.addBatch();
    }

    private List<String> getLegacySessionIds() throws SQLException {
        List<String> sessionIds = new ArrayList<>();

        try (
            PreparedStatement preparedStatement = connection.prepareStatement(
                "SELECT DISTINCT session_id FROM " + tablePrefix + "AI_SESSION_EVENT WHERE payload IS NULL");
            ResultSet resultSet = preparedStatement.executeQuery()) {

            while (resultSet.next()) {
                sessionIds.add(resultSet.getString(1));
            }
        }

        return sessionIds;
    }

    private void convertEvents(String sessionId) throws SQLException {
        lockSession(sessionId);

        List<LegacySessionEvent> legacyEvents = getLegacyEvents(sessionId);

        List<SessionEvent> compactionEvents = new ArrayList<>();

        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "UPDATE " + tablePrefix + "AI_SESSION_EVENT SET payload = ?, metadata = ? WHERE id = ?")) {

            int batchSize = 0;

            for (SessionEvent sessionEvent : LegacySessionEvents.toSessionEvents(legacyEvents, jsonMapper)) {
                if (EventType.COMPACTION.equals(sessionEvent.getType())) {
                    compactionEvents.add(sessionEvent);

                    continue;
                }

                EncodedEvent encodedEvent = sessionEventCodec.encode(sessionEvent);

                preparedStatement.setString(1, encodedEvent.payload());
                preparedStatement.setString(2, sessionEventCodec.toJson(sessionEvent.getMetadata()));
                preparedStatement.setString(3, sessionEvent.getId());

                preparedStatement.addBatch();

                if (++batchSize == MAX_BATCH_SIZE) {
                    preparedStatement.executeBatch();

                    batchSize = 0;
                }
            }

            preparedStatement.executeBatch();
        }

        for (SessionEvent compactionEvent : compactionEvents) {
            insertCompactionEvent(compactionEvent);
        }
    }

    private void lockSession(String sessionId) throws SQLException {
        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "UPDATE " + tablePrefix + "AI_SESSION SET event_version = event_version + 1 WHERE id = ?")) {

            preparedStatement.setString(1, sessionId);

            preparedStatement.executeUpdate();
        }
    }

    private List<LegacySessionEvent> getLegacyEvents(String sessionId) throws SQLException {
        List<LegacySessionEvent> legacyEvents = new ArrayList<>();

        String sql = "SELECT e.id, e.timestamp, e.message_type, e.message_content, e.message_data, e.synthetic, " +
            "e.archived, e.metadata FROM " + tablePrefix + "AI_SESSION_EVENT e " +
            "WHERE e.session_id = ? AND e.payload IS NULL ORDER BY e.seq";

        try (PreparedStatement preparedStatement = connection.prepareStatement(sql)) {
            preparedStatement.setString(1, sessionId);

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                while (resultSet.next()) {
                    LocalDateTime timestamp = resultSet.getObject(2, LocalDateTime.class);

                    legacyEvents.add(
                        new LegacySessionEvent(
                            resultSet.getString(1), sessionId, timestamp.toInstant(ZoneOffset.UTC),
                            MessageType.valueOf(resultSet.getString(3)), resultSet.getString(4),
                            resultSet.getString(5), resultSet.getBoolean(6), resultSet.getBoolean(7),
                            readMetadata(resultSet.getString(8))));
                }
            }
        }

        return legacyEvents;
    }

    private void insertCompactionEvent(SessionEvent sessionEvent) throws SQLException {
        EncodedEvent encodedEvent = sessionEventCodec.encode(sessionEvent);
        EventType eventType = encodedEvent.type();

        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "INSERT INTO " + tablePrefix + "AI_SESSION_EVENT (id, session_id, timestamp, event_type, payload, " +
                "synthetic, metadata) VALUES (?, ?, ?, ?, ?, ?, ?)")) {

            preparedStatement.setString(1, sessionEvent.getId());
            preparedStatement.setString(2, sessionEvent.getSessionId());
            preparedStatement.setObject(3, toUtc(sessionEvent.getTimestamp()));
            preparedStatement.setString(4, eventType.name());
            preparedStatement.setString(5, encodedEvent.payload());
            preparedStatement.setBoolean(6, false);
            preparedStatement.setString(7, sessionEventCodec.toJson(sessionEvent.getMetadata()));

            preparedStatement.executeUpdate();
        }
    }

    private void fillMissingMetadata() throws SQLException {
        for (String table : List.of("AI_SESSION", "AI_SESSION_EVENT")) {
            try (PreparedStatement preparedStatement = connection.prepareStatement(
                "UPDATE " + tablePrefix + table + " SET metadata = ? WHERE metadata IS NULL")) {

                preparedStatement.setString(1, "{}");

                preparedStatement.executeUpdate();
            }
        }
    }

    private Map<String, Object> readMetadata(String json) {
        if (json == null) {
            return Map.of();
        }

        // The JSON text "null" is read as null
        return Objects.requireNonNullElse(sessionEventCodec.fromJsonMap(json), Map.of());
    }

    private static LocalDateTime toUtc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record LegacySessionRow(String id, String userId, String metadata) {
    }
}
