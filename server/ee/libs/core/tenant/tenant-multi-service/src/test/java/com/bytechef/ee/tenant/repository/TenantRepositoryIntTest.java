/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.bytechef.ee.tenant.config.TenantMultiServiceIntTestConfiguration;
import com.bytechef.tenant.domain.Tenant;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = TenantMultiServiceIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "bytechef.tenant.mode=multi", "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
class TenantRepositoryIntTest {

    private static final String SENTINEL_SCHEMA = "bytechef_000001";

    private JdbcTemplate jdbcTemplate;
    private List<String> schemasBefore;
    private List<String> tablesBefore;

    @Autowired
    private ConfigurableApplicationContext applicationContext;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TenantDeletionRepository tenantDeletionRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.execute("CREATE SCHEMA " + SENTINEL_SCHEMA);
        jdbcTemplate.execute("CREATE TABLE " + SENTINEL_SCHEMA + ".users (id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE public.users (id BIGINT)");

        schemasBefore = fetchSchemas();
        tablesBefore = fetchTables();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    @AfterEach
    void afterEach() {
        for (String schema : fetchSchemas()) {
            if (schema.startsWith("bytechef_")) {
                jdbcTemplate.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }

        jdbcTemplate.execute("DROP TABLE IF EXISTS public.users");
        jdbcTemplate.update("DELETE FROM public.tenant_deletion");
    }

    @Test
    void testCreateTenantWithValidId() {
        tenantRepository.createTenant("tenant123");

        assertThat(fetchSchemas()).contains("bytechef_tenant123");
    }

    @Test
    void testCreateTenantWithAlphanumericId() {
        tenantRepository.createTenant("Tenant123ABC");

        assertThat(fetchSchemas()).contains("bytechef_tenant123abc");
    }

    @Test
    void testCreateTenantWithUnderscoreId() {
        tenantRepository.createTenant("tenant_123");

        assertThat(fetchSchemas()).contains("bytechef_tenant_123");
    }

    @Test
    void testCreateTenantWithHyphenId() {
        // The hyphen passes validation, but an unquoted schema identifier cannot contain one, so Postgres rejects the
        // statement and no schema is created.
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant-123"))
            .isInstanceOf(RuntimeException.class)
            .isNotInstanceOf(IllegalArgumentException.class);

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithSqlInjection() {
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant'; DROP SCHEMA bytechef_000001; --"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithSqlInjectionInDropSchema() {
        assertThatThrownBy(() -> tenantRepository.createTenant("000001; DROP TABLE users; --"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithSpaces() {
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant 123"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithSpecialCharacters() {
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant$123"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithQuotes() {
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant'123"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithDoubleQuotes() {
        assertThatThrownBy(() -> tenantRepository.createTenant("tenant\"123"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithNull() {
        assertThatThrownBy(() -> tenantRepository.createTenant(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testCreateTenantWithEmpty() {
        assertThatThrownBy(() -> tenantRepository.createTenant(""))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithValidId() {
        tenantRepository.createTenant("tenant123");

        tenantRepository.deleteTenant("tenant123");

        assertThat(fetchSchemas()).doesNotContain("bytechef_tenant123");
        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithValidIdOfMissingSchema() {
        assertThatThrownBy(() -> tenantRepository.deleteTenant("tenant123"))
            .isInstanceOf(RuntimeException.class)
            .isNotInstanceOf(IllegalArgumentException.class);

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithSqlInjection() {
        assertThatThrownBy(() -> tenantRepository.deleteTenant("tenant'; DROP DATABASE bytechef; --"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithSemicolon() {
        assertThatThrownBy(() -> tenantRepository.deleteTenant("000001;"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithParentheses() {
        assertThatThrownBy(() -> tenantRepository.deleteTenant("tenant()"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testDeleteTenantWithNull() {
        assertThatThrownBy(() -> tenantRepository.deleteTenant(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Invalid tenant ID");

        assertSchemasAndTablesUnchanged();
    }

    @Test
    void testRepositoryIsCreatedAfterPublicSchemaMigrations() {
        ConfigurableListableBeanFactory beanFactory = applicationContext.getBeanFactory();

        BeanDefinition beanDefinition = beanFactory.getBeanDefinition("tenantRepository");

        assertThat(beanDefinition.getDependsOn()).contains("liquibase");
    }

    @Test
    void testFindTenantIdsLeavesOutPendingTenant() {
        tenantRepository.createTenant("000002");

        savePendingDeletion("000002");

        assertThat(tenantRepository.findTenantIds()).containsExactly("000001");
        assertThat(tenantRepository.findTenantIdsIncludingPendingDeletion())
            .containsExactlyInAnyOrder("000001", "000002");
    }

    @Test
    void testFindTenantIdsLeavesOutPurgedTenantWithRemainingSchema() {
        tenantRepository.createTenant("000002");

        savePendingDeletion("000002");

        tenantDeletionRepository.updatePendingToPurged("000002");

        assertThat(tenantRepository.findTenantIds()).containsExactly("000001");
        assertThat(tenantRepository.findTenantIdsIncludingPendingDeletion()).containsExactly("000001");
    }

    @Test
    void testFindTenantIdsKeepsTenantWithCancelledDeletion() {
        savePendingDeletion("000001");

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = 2");

        assertThat(tenantRepository.findTenantIds()).containsExactly("000001");
    }

    @Test
    void testFindMaxTenantIdCountsPurgedTenant() {
        tenantRepository.createTenant("000002");

        savePendingDeletion("000002");

        tenantDeletionRepository.updatePendingToPurged("000002");
        tenantRepository.deleteTenant("000002");

        assertThat(tenantRepository.findMaxTenantId()).isEqualTo("000002");

        tenantRepository.createTenant("000003");

        assertThat(tenantRepository.findMaxTenantId()).isEqualTo("000003");
    }

    private void savePendingDeletion(String tenantId) {
        tenantDeletionRepository.savePendingDeletion(tenantId, "admin", Instant.now(), Instant.now());
    }

    @Test
    void testUserLookupsSkipATenantWhoseMigrationsHaveNotCreatedTheUserTable() {
        createMigratedTenant();

        assertThat(tenantRepository.findTenantIdsByUserEmail("ADMIN@example.com")).containsExactly("000002");
        assertThat(tenantRepository.findTenantIdsByUserLogin("admin")).containsExactly("000002");
        assertThat(tenantRepository.findTenantIdByUserActivationKey("activation")).isEqualTo("000002");
        assertThat(tenantRepository.findTenantIdByUserResetKey("reset")).isEqualTo("000002");
    }

    @Test
    void testOrganizationAndCompanyLookupsSkipATenantWhoseMigrationsHaveNotCreatedTheirTables() {
        createMigratedTenant();

        assertThat(tenantRepository.findTenantIdByOrganizationName("acme")).isEqualTo("000002");
        assertThat(tenantRepository.findTenants())
            .extracting(Tenant::getTenantId, Tenant::getCompanyName)
            .containsExactly(tuple("000002", "Acme"));
    }

    @Test
    void testFindTenantIdsStillListsATenantWhoseMigrationsAreRunning() {
        createMigratedTenant();

        assertThat(tenantRepository.findTenantIds()).containsExactlyInAnyOrder("000001", "000002");
    }

    @Test
    void testPostgresUpperMapsTheLookAlikeCharactersToAsciiLetters() {
        assertThat(jdbcTemplate.queryForObject("SELECT UPPER(CAST(? AS VARCHAR))", String.class, "\u0131"))
            .isEqualTo("I");
        assertThat(jdbcTemplate.queryForObject("SELECT UPPER(CAST(? AS VARCHAR))", String.class, "\u017F"))
            .isEqualTo("S");
    }

    @Test
    void testUserLookupsIgnoreLookAlikes() {
        createUserTenant("000002", "sister@example.com", "sister");

        for (String lookAlike : List.of("s\u0131ster", "\u017Fister")) {
            assertThat(tenantRepository.findTenantIdsByUserEmail(lookAlike + "@example.com")).isEmpty();
            assertThat(tenantRepository.findTenantIdsByUserLogin(lookAlike)).isEmpty();
        }

        assertThat(tenantRepository.findTenantIdsByUserEmail("Sister@Example.com")).containsExactly("000002");
        assertThat(tenantRepository.findTenantIdsByUserLogin("Sister")).containsExactly("000002");
    }

    @Test
    void testUserLookupsFindTheExactTenantWhenAnotherTenantHoldsALookAlike() {
        createUserTenant("000002", "sister@example.com", "sister");
        createUserTenant("000003", "s\u0131ster@example.com", "s\u0131ster");

        assertThat(tenantRepository.findTenantIdsByUserEmail("sister@example.com")).containsExactly("000002");
        assertThat(tenantRepository.findTenantIdsByUserEmail("s\u0131ster@example.com")).containsExactly("000003");
        assertThat(tenantRepository.findTenantIdsByUserLogin("sister")).containsExactly("000002");
        assertThat(tenantRepository.findTenantIdsByUserLogin("s\u0131ster")).containsExactly("000003");
    }

    @Test
    void testUserLookupsIgnoreAKelvinSignAndNull() {
        createUserTenant("000002", "kelvin@example.com", "kelvin");
        createUserTenant("000003", null, "no-email");

        assertThat(tenantRepository.findTenantIdsByUserEmail("\u212Aelvin@example.com")).isEmpty();
        assertThat(tenantRepository.findTenantIdsByUserLogin("\u212Aelvin")).isEmpty();
        assertThat(tenantRepository.findTenantIdsByUserEmail(null)).isEmpty();
        assertThat(tenantRepository.findTenantIdsByUserLogin(null)).isEmpty();
    }

    @Test
    void testSimilarUserLookupsFindLookAlikes() {
        createUserTenant("000002", "sikster@example.com", "sikster");

        for (String lookAlike : List.of("s\u0131kster", "\u017Fikster", "si\u212Aster", "Sikster")) {
            assertThat(tenantRepository.findTenantIdsBySimilarUserEmail(lookAlike + "@example.com"))
                .containsExactly("000002");
            assertThat(tenantRepository.findTenantIdsBySimilarUserLogin(lookAlike)).containsExactly("000002");
        }

        assertThat(tenantRepository.findTenantIdsBySimilarUserEmail("other@example.com")).isEmpty();
        assertThat(tenantRepository.findTenantIdsBySimilarUserEmail(null)).isEmpty();
        assertThat(tenantRepository.findTenantIdsBySimilarUserLogin(null)).isEmpty();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void createUserTenant(String tenantId, String email, String login) {
        String schema = "bytechef_" + tenantId;

        jdbcTemplate.execute("CREATE SCHEMA " + schema);
        jdbcTemplate.execute("CREATE TABLE " + schema + ".\"user\" (email VARCHAR, login VARCHAR)");
        jdbcTemplate.update("INSERT INTO " + schema + ".\"user\" VALUES (?, ?)", email, login);
    }

    private void createMigratedTenant() {
        jdbcTemplate.execute("CREATE SCHEMA bytechef_000002");
        jdbcTemplate.execute(
            "CREATE TABLE bytechef_000002.\"user\" (email VARCHAR, login VARCHAR, activation_key VARCHAR, " +
                "reset_key VARCHAR)");
        jdbcTemplate.execute(
            "INSERT INTO bytechef_000002.\"user\" VALUES ('admin@example.com', 'admin', 'activation', 'reset')");
        jdbcTemplate.execute("CREATE TABLE bytechef_000002.organization (name VARCHAR)");
        jdbcTemplate.execute("INSERT INTO bytechef_000002.organization VALUES ('Acme')");
        jdbcTemplate.execute("CREATE TABLE bytechef_000002.company (id VARCHAR, name VARCHAR)");
        jdbcTemplate.execute("INSERT INTO bytechef_000002.company VALUES ('1', 'Acme')");
    }

    private void assertSchemasAndTablesUnchanged() {
        assertThat(fetchSchemas()).containsExactlyElementsOf(schemasBefore);
        assertThat(fetchTables()).containsExactlyElementsOf(tablesBefore);
        assertThat(tablesBefore).contains(SENTINEL_SCHEMA + ".users", "public.users");
    }

    private List<String> fetchSchemas() {
        return jdbcTemplate.queryForList(
            "SELECT schema_name FROM information_schema.schemata ORDER BY schema_name", String.class);
    }

    private List<String> fetchTables() {
        return jdbcTemplate.queryForList(
            "SELECT table_schema || '.' || table_name FROM information_schema.tables "
                + "WHERE table_schema NOT IN ('pg_catalog', 'information_schema') ORDER BY 1",
            String.class);
    }
}
