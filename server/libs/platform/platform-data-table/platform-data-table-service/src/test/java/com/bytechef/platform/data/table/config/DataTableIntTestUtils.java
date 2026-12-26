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

package com.bytechef.platform.data.table.config;

import com.bytechef.platform.data.table.util.DataTablePhysicalNameUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.DatabaseMetaData;
import java.util.List;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
public final class DataTableIntTestUtils {

    private DataTableIntTestUtils() {
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public static void addFileColumn(
        JdbcTemplate jdbcTemplate, long dataTableId, long environmentId, String columnName) {

        jdbcTemplate.update(
            "INSERT INTO data_table_file_column (data_table_id, environment_id, column_name, created_date, created_by, "
                + "last_modified_date, last_modified_by, version) "
                + "VALUES (?, ?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
            dataTableId, environmentId, columnName);

        Long dataTableFileColumnId = jdbcTemplate.queryForObject(
            "SELECT id FROM data_table_file_column WHERE data_table_id = ? AND environment_id = ? AND column_name = ?",
            Long.class, dataTableId, environmentId, columnName);

        String physicalName = DataTablePhysicalNameUtils.getPhysicalName(environmentId, dataTableId);

        jdbcTemplate.execute("ALTER TABLE \"" + physicalName + "\" ADD COLUMN \"" + columnName + "\" BIGINT");

        String databaseProductName = jdbcTemplate.execute((ConnectionCallback<String>) connection -> {
            DatabaseMetaData databaseMetaData = connection.getMetaData();

            return databaseMetaData.getDatabaseProductName();
        });

        jdbcTemplate.execute(
            "CREATE UNIQUE INDEX \"uk_dt_file_" + dataTableFileColumnId + "\" ON \"" + physicalName + "\" (\""
                + columnName + "\")"
                + ("H2".equals(databaseProductName) ? "" : " WHERE \"" + columnName + "\" IS NOT NULL"));
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    public static void dropAll(JdbcTemplate jdbcTemplate) {
        List<String> tableNames = jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema() "
                + "AND table_name LIKE 'dt\\_%'",
            String.class);

        for (String tableName : tableNames) {
            jdbcTemplate.execute("DROP TABLE IF EXISTS \"" + tableName + "\" CASCADE");
        }

        jdbcTemplate.update("DELETE FROM data_table_file");
        jdbcTemplate.update("DELETE FROM data_table_file_column");
        jdbcTemplate.update("DELETE FROM data_table_link_column");
        jdbcTemplate.update("DELETE FROM data_table_webhook");
        jdbcTemplate.update("DELETE FROM data_table_tag");
        jdbcTemplate.update("DELETE FROM data_table");
    }
}
