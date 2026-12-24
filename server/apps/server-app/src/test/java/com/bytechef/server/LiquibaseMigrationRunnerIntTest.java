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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
class LiquibaseMigrationRunnerIntTest {

    @ParameterizedTest
    @CsvSource({
        "postgres:14-alpine, ce", "postgres:14-alpine, ee", "postgres:16-alpine, ce", "postgres:16-alpine, ee"
    })
    void testMigrationRunCompletesAndShutsDown(String image, String edition) throws SQLException {
        try (PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>(image)) {
            postgreSQLContainer.start();

            ConfigurableApplicationContext applicationContext = runMigrations(
                postgreSQLContainer, edition, "single");

            assertThat(applicationContext.isActive()).isFalse();
            assertThat(countAppliedChangeSets(postgreSQLContainer)).isPositive();
        }
    }

    @Test
    void testUpgradeFromDatabaseWithoutTenantDeletionTable() throws SQLException {
        try (PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>("postgres:16-alpine")) {
            postgreSQLContainer.start();

            runMigrations(postgreSQLContainer, "ee", "multi");

            // Bring the database back to the state before the table was added, with one tenant that is not upgraded
            // yet.

            execute(
                postgreSQLContainer, "DROP TABLE public.tenant_deletion",
                "DELETE FROM public.databasechangelog WHERE filename LIKE '%/changelog/tenant/%'",
                "CREATE SCHEMA bytechef_000001");

            ConfigurableApplicationContext applicationContext = runMigrations(postgreSQLContainer, "ee", "multi");

            assertThat(applicationContext.isActive()).isFalse();
            assertThat(
                queryForStrings(
                    postgreSQLContainer,
                    "SELECT table_schema FROM information_schema.tables WHERE table_name = 'tenant_deletion'"))
                        .containsExactly("public");
            assertThat(
                queryForStrings(
                    postgreSQLContainer,
                    "SELECT table_schema FROM information_schema.tables WHERE table_name = 'workflow'"))
                        .contains("bytechef_000001");
        }
    }

    @Test
    void testPendingTenantIsUpgradedAndPurgedTenantIsNot() throws SQLException {
        try (PostgreSQLContainer<?> postgreSQLContainer = new PostgreSQLContainer<>("postgres:16-alpine")) {
            postgreSQLContainer.start();

            runMigrations(postgreSQLContainer, "ee", "multi");

            execute(
                postgreSQLContainer, "CREATE SCHEMA bytechef_000001", "CREATE SCHEMA bytechef_000002",
                "INSERT INTO public.tenant_deletion VALUES ('000001', 0, 'admin', now(), now()), " +
                    "('000002', 1, 'admin', now(), now())");

            runMigrations(postgreSQLContainer, "ee", "multi");

            assertThat(
                queryForStrings(
                    postgreSQLContainer,
                    "SELECT table_schema FROM information_schema.tables WHERE table_name = 'workflow'"))
                        .contains("bytechef_000001")
                        .doesNotContain("bytechef_000002");
        }
    }

    private static ConfigurableApplicationContext runMigrations(
        PostgreSQLContainer<?> postgreSQLContainer, String edition, String tenantMode) {

        return SpringApplication.run(
            ServerApplication.class, "--spring.profiles.active=liquibase,testint", "--bytechef.edition=" + edition,
            "--bytechef.tenant.mode=" + tenantMode, "--bytechef.datasource.url=" + postgreSQLContainer.getJdbcUrl(),
            "--bytechef.datasource.username=" + postgreSQLContainer.getUsername(),
            "--bytechef.datasource.password=" + postgreSQLContainer.getPassword());
    }

    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    private static void execute(PostgreSQLContainer<?> postgreSQLContainer, String... sqls) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
            Statement statement = connection.createStatement()) {

            for (String sql : sqls) {
                statement.execute(sql);
            }
        }
    }

    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    private static List<String> queryForStrings(PostgreSQLContainer<?> postgreSQLContainer, String sql)
        throws SQLException {

        try (Connection connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery(sql)) {

            List<String> strings = new ArrayList<>();

            while (resultSet.next()) {
                strings.add(resultSet.getString(1));
            }

            return strings;
        }
    }

    private static int countAppliedChangeSets(PostgreSQLContainer<?> postgreSQLContainer) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
            postgreSQLContainer.getJdbcUrl(), postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
            Statement statement = connection.createStatement();
            ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM databasechangelog")) {

            if (resultSet.next()) {
                return resultSet.getInt(1);
            }

            return 0;
        }
    }
}
