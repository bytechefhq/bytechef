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
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
public class DataTableStringColumnMigrator {

    private static final Logger log = LoggerFactory.getLogger(DataTableStringColumnMigrator.class);

    private static final long UNBOUNDED_H2_CHARACTER_LENGTH = 1_000_000_000L;

    private final JdbcTemplate jdbcTemplate;

    @SuppressFBWarnings("EI")
    public DataTableStringColumnMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int migrate() {
        return migrate(null);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public int migrate(@Nullable String schemaName) {
        String schema = resolveSchema(schemaName);

        List<Map<String, Object>> columns = jdbcTemplate.queryForList(
            "SELECT columnInfo.table_name, columnInfo.column_name FROM information_schema.columns columnInfo "
                + "JOIN information_schema.tables tableInfo ON tableInfo.table_schema = columnInfo.table_schema "
                + "AND tableInfo.table_name = columnInfo.table_name "
                + "WHERE columnInfo.table_schema = ? AND tableInfo.table_type = 'BASE TABLE' "
                + "AND columnInfo.table_name LIKE 'dt\\_%' AND columnInfo.column_name <> ? "
                + "AND LOWER(columnInfo.data_type) IN ('character varying', 'varchar') "
                + "AND columnInfo.character_maximum_length IS NOT NULL "
                + "AND columnInfo.character_maximum_length < ? "
                + "ORDER BY columnInfo.table_name, columnInfo.ordinal_position",
            schema, ReservedColumns.EXTERNAL_ID, UNBOUNDED_H2_CHARACTER_LENGTH);

        for (Map<String, Object> column : columns) {
            String tableName = (String) column.get("table_name");
            String columnName = (String) column.get("column_name");

            jdbcTemplate.execute(
                "ALTER TABLE " + quote(schema) + "." + quote(tableName) + " ALTER COLUMN " + quote(columnName)
                    + " SET DATA TYPE VARCHAR");
        }

        int alteredTableCount = (int) columns.stream()
            .map(column -> column.get("table_name"))
            .distinct()
            .count();

        if (alteredTableCount > 0) {
            log.info("Removed the length limit from text columns of {} data tables in schema {}",
                alteredTableCount, schema);
        }

        return alteredTableCount;
    }

    private String resolveSchema(@Nullable String schemaName) {
        if (schemaName != null && !schemaName.isBlank()) {
            return schemaName;
        }

        return jdbcTemplate.queryForObject("SELECT current_schema()", String.class);
    }

    private String quote(String identifier) {
        Assert.hasText(identifier, "identifier must not be empty");
        Assert.isTrue(identifier.matches("[A-Za-z_][A-Za-z0-9_]*"), "Invalid identifier: " + identifier);

        return '"' + identifier + '"';
    }
}
