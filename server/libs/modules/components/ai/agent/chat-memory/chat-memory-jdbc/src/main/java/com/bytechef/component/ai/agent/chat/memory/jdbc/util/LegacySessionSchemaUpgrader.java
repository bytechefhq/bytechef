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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.session.store.LegacySessionRowConverter;

/**
 * Upgrades the session tables that JDBC Chat Memory created in the database of a user before Spring AI 2.1. The tables
 * of the ByteChef database are upgraded by Liquibase instead. No column is dropped, and an interrupted upgrade
 * continues on the next call: it is complete once the {@code payload} column is {@code NOT NULL}. Servers that use the
 * same database take turns through a lock of the database.
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "SQL_INJECTION_JDBC", "SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE", "VA_FORMAT_STRING_USES_NEWLINE"
})
final class LegacySessionSchemaUpgrader {

    private static final String EVENT_TYPE = "event_type";
    private static final int MAX_CONVERT_ATTEMPTS = 5;
    private static final String MESSAGE_DATA = "message_data";
    private static final String MYSQL_LOCK_NAME = "bytechef_ai_session_upgrade";
    private static final int MYSQL_LOCK_TIMEOUT_SECONDS = 3600;
    private static final String PAYLOAD = "payload";
    private static final long POSTGRESQL_LOCK_KEY = 6231802749105382147L;
    private static final String UNDEFINED_TABLE_MYSQL_AND_H2 = "42S0";
    private static final String UNDEFINED_TABLE_POSTGRESQL = "42P01";

    private LegacySessionSchemaUpgrader() {
    }

    static void upgrade(DataSource dataSource, String databaseProductName) {
        try (Connection connection = dataSource.getConnection()) {
            if (!isUpgradeRequired(getColumns(connection))) {
                return;
            }

            switch (databaseProductName) {
                case "MySQL", "MariaDB" -> upgradeMySql(connection);
                case "PostgreSQL" -> upgradePostgreSql(connection);
                default -> upgradeTables(connection, false);
            }
        } catch (SQLException sqlException) {
            throw new IllegalStateException(
                "Failed to upgrade the JDBC Chat Memory tables AI_SESSION and AI_SESSION_EVENT, which the database " +
                    "user must be allowed to alter: " + sqlException.getMessage(),
                sqlException);
        }
    }

    private static void upgradeMySql(Connection connection) throws SQLException {
        try (
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery(
                "SELECT GET_LOCK('" + MYSQL_LOCK_NAME + "', " + MYSQL_LOCK_TIMEOUT_SECONDS + ")")) {

            if (!resultSet.next() || resultSet.getInt(1) != 1) {
                throw new SQLException("Another server is still upgrading the tables");
            }
        }

        try {
            upgradeTables(connection, true);
        } finally {
            execute(connection, "SELECT RELEASE_LOCK('" + MYSQL_LOCK_NAME + "')");
        }
    }

    private static void upgradePostgreSql(Connection connection) throws SQLException {
        execute(connection, "SELECT pg_advisory_lock(" + POSTGRESQL_LOCK_KEY + ")");

        try {
            upgradeTables(connection, false);
        } finally {
            execute(connection, "SELECT pg_advisory_unlock(" + POSTGRESQL_LOCK_KEY + ")");
        }
    }

    private static void upgradeTables(Connection connection, boolean mySql) throws SQLException {
        // Another server may have finished the upgrade while this one waited for the lock
        Map<String, Boolean> eventColumns = getColumns(connection);

        if (eventColumns == null || !isUpgradeRequired(eventColumns)) {
            return;
        }

        for (String statement : mySql
            ? getMySqlPrepareStatements(connection, eventColumns) : getPrepareStatements()) {

            execute(connection, statement);
        }

        for (int attempt = 1;; attempt++) {
            convertRows(connection);

            try {
                for (String statement : mySql ? getMySqlCompleteStatements() : getCompleteStatements()) {
                    execute(connection, statement);
                }

                return;
            } catch (SQLException sqlException) {
                // A server of the previous version may have added rows in the old format after the conversion
                if (attempt == MAX_CONVERT_ATTEMPTS) {
                    throw sqlException;
                }
            }
        }
    }

    private static boolean isUpgradeRequired(@Nullable Map<String, Boolean> eventColumns) {
        return eventColumns != null && eventColumns.containsKey(MESSAGE_DATA)
            && !Boolean.FALSE.equals(eventColumns.get(PAYLOAD));
    }

    /**
     * Returns the columns of the event table with whether each is nullable, or {@code null} if there is no table.
     */
    private static @Nullable Map<String, Boolean> getColumns(Connection connection) throws SQLException {
        Map<String, Boolean> columns = new HashMap<>();

        try (
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT * FROM AI_SESSION_EVENT WHERE 1 = 0")) {

            ResultSetMetaData resultSetMetaData = resultSet.getMetaData();

            for (int i = 1; i <= resultSetMetaData.getColumnCount(); i++) {
                String columnName = resultSetMetaData.getColumnName(i);

                columns.put(
                    columnName.toLowerCase(Locale.ROOT),
                    resultSetMetaData.isNullable(i) != ResultSetMetaData.columnNoNulls);
            }
        } catch (SQLException sqlException) {
            String sqlState = sqlException.getSQLState();

            if (sqlState != null && (sqlState.equals(UNDEFINED_TABLE_POSTGRESQL)
                || sqlState.startsWith(UNDEFINED_TABLE_MYSQL_AND_H2))) {

                return null;
            }

            throw sqlException;
        }

        return columns;
    }

    private static void convertRows(Connection connection) throws SQLException {
        boolean autoCommit = connection.getAutoCommit();

        connection.setAutoCommit(false);

        try {
            LegacySessionRowConverter legacySessionRowConverter = new LegacySessionRowConverter(connection, "");

            legacySessionRowConverter.convert();

            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            connection.rollback();

            throw exception;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    private static List<String> getPrepareStatements() {
        return List.of(
            "ALTER TABLE AI_SESSION ALTER COLUMN user_id DROP NOT NULL",
            "ALTER TABLE AI_SESSION_EVENT ADD COLUMN IF NOT EXISTS event_type VARCHAR(64) DEFAULT 'MESSAGE' NOT NULL",
            "ALTER TABLE AI_SESSION_EVENT ADD COLUMN IF NOT EXISTS payload TEXT",
            "ALTER TABLE AI_SESSION_EVENT ALTER COLUMN message_type DROP NOT NULL",
            """
                CREATE TABLE IF NOT EXISTS AI_SESSION_INDEX (
                    session_id VARCHAR(255) NOT NULL,
                    attr_name  VARCHAR(255) NOT NULL,
                    attr_value VARCHAR(512) NOT NULL,
                    PRIMARY KEY (session_id, attr_name),
                    CONSTRAINT fk_ai_session_index_session
                        FOREIGN KEY (session_id) REFERENCES AI_SESSION (id) ON DELETE CASCADE
                )""");
    }

    private static List<String> getCompleteStatements() {
        return List.of(
            "ALTER TABLE AI_SESSION ALTER COLUMN metadata SET NOT NULL",
            "ALTER TABLE AI_SESSION_EVENT ALTER COLUMN metadata SET NOT NULL",
            "ALTER TABLE AI_SESSION_EVENT ALTER COLUMN payload SET NOT NULL");
    }

    private static List<String> getMySqlPrepareStatements(Connection connection, Map<String, Boolean> eventColumns)
        throws SQLException {

        String addColumns = eventColumns.containsKey(EVENT_TYPE) ? "" : """
            ADD COLUMN event_type VARCHAR(64) NOT NULL DEFAULT 'MESSAGE',
            ADD COLUMN payload LONGTEXT,
            ADD INDEX idx_ai_session_event_session_type_seq (session_id, event_type, seq),
            """;

        // A foreign key needs the collation of the column it references, and the old tables have the default one
        String createIndexTable = """
            CREATE TABLE IF NOT EXISTS AI_SESSION_INDEX (
                session_id VARCHAR(255) %s NOT NULL,
                attr_name  VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
                attr_value VARCHAR(512) COLLATE utf8mb4_bin NOT NULL,
                PRIMARY KEY (session_id, attr_name),
                INDEX idx_ai_session_index_name_value (attr_name, attr_value),
                CONSTRAINT fk_ai_session_index_session
                    FOREIGN KEY (session_id) REFERENCES AI_SESSION (id) ON DELETE CASCADE
            )""".formatted(getMySqlSessionIdCharacterSet(connection));

        return List.of(
            "ALTER TABLE AI_SESSION MODIFY user_id VARCHAR(255) NULL",
            "ALTER TABLE AI_SESSION_EVENT " + addColumns + "MODIFY message_type VARCHAR(20) NULL",
            createIndexTable);
    }

    private static List<String> getMySqlCompleteStatements() {
        return List.of(
            "ALTER TABLE AI_SESSION MODIFY metadata LONGTEXT NOT NULL",
            "ALTER TABLE AI_SESSION_EVENT MODIFY metadata LONGTEXT NOT NULL, MODIFY payload LONGTEXT NOT NULL");
    }

    private static String getMySqlSessionIdCharacterSet(Connection connection) throws SQLException {
        try (
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery(
                "SELECT character_set_name, collation_name FROM information_schema.columns " +
                    "WHERE table_schema = DATABASE() AND LOWER(table_name) = 'ai_session' AND column_name = 'id'")) {

            if (!resultSet.next()) {
                return "";
            }

            return "CHARACTER SET " + resultSet.getString(1) + " COLLATE " + resultSet.getString(2);
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
