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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.junit.jupiter.api.AfterEach;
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
@Import(H2DataSourceConfiguration.class)
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
class DataTableStringColumnMigratorH2IntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private DataTableStringColumnMigrator dataTableStringColumnMigrator;

    @BeforeEach
    void beforeEach() {
        dataTableStringColumnMigrator = new DataTableStringColumnMigrator(jdbcTemplate);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS \"dt_0_legacyh2string\"");
    }

    @Test
    void testMigrateRemovesTheLengthLimitFromStringColumns() {
        jdbcTemplate.execute(
            "CREATE TABLE \"dt_0_legacyh2string\" (\"id\" BIGSERIAL PRIMARY KEY, \"external_id\" VARCHAR(255), "
                + "\"title\" VARCHAR(255))");

        assertThat(dataTableStringColumnMigrator.migrate()).isEqualTo(1);

        jdbcTemplate.update("INSERT INTO \"dt_0_legacyh2string\" (\"title\") VALUES (?)", "a".repeat(5000));

        assertThat(getCharacterMaximumLength("external_id")).isEqualTo(255);
    }

    @Test
    void testMigrateTwiceIsANoOp() {
        jdbcTemplate.execute(
            "CREATE TABLE \"dt_0_legacyh2string\" (\"id\" BIGSERIAL PRIMARY KEY, \"title\" VARCHAR(255))");

        assertThat(dataTableStringColumnMigrator.migrate()).isEqualTo(1);
        assertThat(dataTableStringColumnMigrator.migrate()).isZero();
    }

    private Integer getCharacterMaximumLength(String columnName) {
        return jdbcTemplate.queryForObject(
            "SELECT character_maximum_length FROM information_schema.columns "
                + "WHERE table_name = 'dt_0_legacyh2string' AND column_name = ?",
            Integer.class, columnName);
    }
}
