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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.core.PostgresDatabase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;
import liquibase.structure.core.Schema;
import org.springframework.ai.session.store.LegacySessionRowConverter;

/**
 * Converts the stored chat sessions to the format that Spring AI 2.1 reads.
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings({
    "SQL_INJECTION_JDBC", "SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE"
})
public class LegacySessionRowChange implements CustomTaskChange {

    private int convertedSessionCount;

    @Override
    public void execute(Database database) throws CustomChangeException {
        if (!(database.getConnection() instanceof JdbcConnection jdbcConnection)) {
            throw new CustomChangeException("Expected a JDBC connection, got " + database.getConnection());
        }

        Connection connection = jdbcConnection.getUnderlyingConnection();

        String schemaName = database.getDefaultSchemaName();

        String tablePrefix = schemaName == null ? "" : database.escapeObjectName(schemaName, Schema.class) + ".";

        LegacySessionRowConverter legacySessionRowConverter = new LegacySessionRowConverter(connection, tablePrefix);

        try {
            if (database instanceof PostgresDatabase) {
                lockTables(connection, tablePrefix);
            }

            convertedSessionCount = legacySessionRowConverter.convert();
        } catch (SQLException sqlException) {
            throw new CustomChangeException("Failed to convert the stored chat sessions", sqlException);
        }
    }

    /**
     * Keeps a server of the previous version, which may still be running, from adding rows in the old format until the
     * changeset is committed. H2 needs no lock, because only one server uses it.
     */
    private static void lockTables(Connection connection, String tablePrefix) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(
                "LOCK TABLE " + tablePrefix + "AI_SESSION, " + tablePrefix
                    + "AI_SESSION_EVENT IN ACCESS EXCLUSIVE MODE");
        }
    }

    @Override
    public String getConfirmationMessage() {
        return "Converted " + convertedSessionCount + " chat sessions";
    }

    @Override
    public void setFileOpener(ResourceAccessor resourceAccessor) {
        convertedSessionCount = 0;
    }

    @Override
    public void setUp() {
        convertedSessionCount = 0;
    }

    @Override
    public ValidationErrors validate(Database database) {
        return new ValidationErrors();
    }
}
