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

package com.bytechef.platform.data.table.configuration.migration;

import com.bytechef.platform.data.table.domain.ReservedColumns;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
public class DataTableUnboundedStringColumnsMigrator {

    private static final Logger log = LoggerFactory.getLogger(DataTableUnboundedStringColumnsMigrator.class);

    private static final int H2_MAX_CHARACTER_LENGTH = 1_000_000_000;

    private final JdbcTemplate jdbcTemplate;

    @SuppressFBWarnings("EI")
    public DataTableUnboundedStringColumnsMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public int migrate(@Nullable String schemaName) {
        String schema = resolveSchema(schemaName);

        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
            "SELECT column_info.table_name, column_info.column_name FROM information_schema.columns column_info "
                + "JOIN information_schema.tables table_info ON table_info.table_schema = column_info.table_schema "
                + "AND table_info.table_name = column_info.table_name "
                + "WHERE column_info.table_schema = ? AND table_info.table_type = 'BASE TABLE' "
                + "AND column_info.table_name LIKE 'dt\\_%' AND LOWER(column_info.column_name) <> ? "
                + "AND column_info.data_type = 'CHARACTER VARYING' AND column_info.character_maximum_length < ?",
            schema, ReservedColumns.EXTERNAL_ID, H2_MAX_CHARACTER_LENGTH);

        for (Map<String, Object> column : columns) {
            jdbcTemplate.execute(
                "ALTER TABLE " + quote(schema) + "." + quote((String) column.get("table_name")) + " ALTER COLUMN "
                    + quote((String) column.get("column_name")) + " SET DATA TYPE VARCHAR");
        }

        if (!columns.isEmpty()) {
            log.info("Removed the length limit of {} data table columns in schema {}", columns.size(), schema);
        }

        return columns.size();
    }

    private String resolveSchema(@Nullable String schemaName) {
        if (schemaName != null && !schemaName.isBlank()) {
            return schemaName;
        }

        return jdbcTemplate.queryForObject("SELECT current_schema()", String.class);
    }

    private static String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }
}
