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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class DataTableStringColumnMigratorIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private DataTableStringColumnMigrator dataTableStringColumnMigrator;

    @BeforeEach
    void beforeEach() {
        dataTableStringColumnMigrator = new DataTableStringColumnMigrator(jdbcTemplate);
    }

    @Test
    void testMigrateRemovesTheLengthLimitFromStringColumns() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS \"dt_0_legacystring\"");
        jdbcTemplate.execute(
            "CREATE TABLE \"dt_0_legacystring\" (\"id\" BIGSERIAL PRIMARY KEY, \"external_id\" VARCHAR(255), "
                + "\"title\" VARCHAR(255), \"amount\" INTEGER)");
        jdbcTemplate.update("INSERT INTO \"dt_0_legacystring\" (\"title\") VALUES ('kept')");

        assertTrue(dataTableStringColumnMigrator.migrate() >= 1);

        assertNull(getCharacterMaximumLength("dt_0_legacystring", "title"));
        assertEquals(255, getCharacterMaximumLength("dt_0_legacystring", "external_id"));

        jdbcTemplate.update("INSERT INTO \"dt_0_legacystring\" (\"title\") VALUES (?)", "a".repeat(5000));

        Integer keptCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM \"dt_0_legacystring\" WHERE \"title\" = 'kept'", Integer.class);

        assertEquals(1, keptCount);
    }

    @Test
    void testMigrateIsIdempotent() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS \"dt_0_legacystring_two\"");
        jdbcTemplate.execute(
            "CREATE TABLE \"dt_0_legacystring_two\" (\"id\" BIGSERIAL PRIMARY KEY, \"title\" VARCHAR(255))");

        dataTableStringColumnMigrator.migrate();

        assertEquals(0, dataTableStringColumnMigrator.migrate());
    }

    @Test
    void testMigrateIgnoresNonDataTables() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS \"not_a_string_table\"");
        jdbcTemplate.execute(
            "CREATE TABLE \"not_a_string_table\" (\"id\" BIGSERIAL PRIMARY KEY, \"title\" VARCHAR(255))");

        dataTableStringColumnMigrator.migrate();

        assertEquals(255, getCharacterMaximumLength("not_a_string_table", "title"));
    }

    @Test
    void testLiquibaseRanTheStringColumnChangeset() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM databasechangelog WHERE id = ?", Integer.class, "20261203000001-1");

        assertEquals(1, count);
    }

    private Integer getCharacterMaximumLength(String tableName, String columnName) {
        return jdbcTemplate.queryForObject(
            "SELECT character_maximum_length FROM information_schema.columns "
                + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?",
            Integer.class, tableName, columnName);
    }
}
