/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.ee.tenant.config.TenantMultiServiceIntTestConfiguration;
import com.bytechef.ee.tenant.repository.TenantDeletionRepository;
import com.bytechef.ee.tenant.repository.TenantRepository;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.constant.Tenancy;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URL;
import java.net.URLClassLoader;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;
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
class MultiTenantServiceIntTest {

    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private LiquibaseProperties liquibaseProperties;

    @Autowired
    private MultiTenantService multiTenantService;

    @Autowired
    private TenantDeletionRepository tenantDeletionRepository;

    @Autowired
    private ResourceLoader resourceLoader;

    @Autowired
    private TenantRepository tenantRepository;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(dataSource);

        tenantRepository.createTenant("000001");
        tenantRepository.createTenant("000002");
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();

        jdbcTemplate.update("DELETE FROM public.tenant_deletion");

        for (String tenantId : tenantRepository.findTenantIds()) {
            tenantRepository.deleteTenant(tenantId);
        }
    }

    @Test
    void testTenantIdsByUserExistCountsPendingTenant() {
        for (String schema : List.of("bytechef_000001", "bytechef_000002")) {
            createUserTable(schema);
        }

        jdbcTemplate.update("INSERT INTO bytechef_000002.user VALUES ('pending@example.com', 'pending')");

        tenantDeletionRepository.savePendingDeletion("000002", "admin", Instant.now(), Instant.now());

        assertThat(multiTenantService.tenantIdsByUserEmailExist("pending@example.com")).isTrue();
        assertThat(multiTenantService.tenantIdsByUserLoginExist("pending")).isTrue();
        assertThat(multiTenantService.tenantIdsByUserEmailExist("other@example.com")).isFalse();
        assertThat(multiTenantService.tenantIdsByUserLoginExist("other")).isFalse();
        assertThat(multiTenantService.getTenantIdsByUserIdentityIncludingPendingDeletion("pending@example.com"))
            .containsExactly("000002");
        assertThat(multiTenantService.getTenantIdsByUserIdentityIncludingPendingDeletion("pending"))
            .containsExactly("000002");
        assertThat(multiTenantService.getTenantIdsByUserIdentityIncludingPendingDeletion("other@example.com"))
            .isEmpty();
        assertThat(multiTenantService.getTenantIdsByUserEmail("pending@example.com")).isEmpty();
        assertThat(multiTenantService.getTenantIdsByUserLogin("pending")).isEmpty();
    }

    @Test
    void testLoadChangelogDoesNotCreateTenantDeletionTableInTenantSchema() {
        multiTenantService.loadChangelog(List.of("000001"), Tenancy.MULTITENANT);

        assertThat(
            jdbcTemplate.queryForList(
                "SELECT table_schema::text FROM information_schema.tables WHERE table_name = 'tenant_deletion'",
                String.class))
                    .containsExactly("public");
    }

    @Test
    void testCreateTenantDropsSchemaWhenEventListenerFails() {
        IllegalStateException listenerException = new IllegalStateException("Tenant listener failed");

        MultiTenantService failingMultiTenantService = createMultiTenantService(
            event -> {
                assertThat(tenantRepository.findTenantIds()).contains("000003");
                assertThat(countAppliedChangeSets("bytechef_000003")).isEqualTo(2);

                throw listenerException;
            },
            resourceLoader);

        assertThatThrownBy(failingMultiTenantService::createTenant).isSameAs(listenerException);

        assertThat(tenantRepository.findTenantIds()).containsExactlyInAnyOrder("000001", "000002");

        assertTenantCanBeCreated();
    }

    @Test
    void testCreateTenantDropsSchemaWhenChangelogFails() throws Exception {
        try (URLClassLoader emptyClassLoader = new URLClassLoader(new URL[0], null)) {
            MultiTenantService failingMultiTenantService = createMultiTenantService(
                eventPublisher, new DefaultResourceLoader(emptyClassLoader));

            assertThatThrownBy(failingMultiTenantService::createTenant)
                .hasStackTraceContaining("config/liquibase/master.xml");
        }

        assertThat(tenantRepository.findTenantIds()).containsExactlyInAnyOrder("000001", "000002");

        assertTenantCanBeCreated();
    }

    @Test
    void testUniquenessLookupsStillFindLookAlikes() {
        jdbcTemplate.execute("CREATE TABLE bytechef_000001.\"user\" (email VARCHAR, login VARCHAR)");
        jdbcTemplate.execute("INSERT INTO bytechef_000001.\"user\" VALUES ('sister@example.com', 'sister')");

        assertThat(multiTenantService.tenantIdsByUserEmailExist("s\u0131ster@example.com")).isTrue();
        assertThat(multiTenantService.tenantIdsByUserLoginExist("s\u0131ster")).isTrue();
        assertThat(multiTenantService.tenantIdsByUserEmailExist("other@example.com")).isFalse();
        assertThat(multiTenantService.getTenantIdsBySimilarUserEmail("s\u0131ster@example.com"))
            .containsExactly("000001");
        assertThat(multiTenantService.getTenantIdsByUserEmail("s\u0131ster@example.com")).isEmpty();
        assertThat(multiTenantService.getTenantIdsByUserLogin("s\u0131ster")).isEmpty();
        assertThat(multiTenantService.getTenantIdsByUserEmail("Sister@example.com")).containsExactly("000001");
    }

    @Test
    void testLoadChangelogRunsEachTenantWithinItsTenantContext() {
        multiTenantService.loadChangelog(List.of("000001", "000002"), Tenancy.MULTITENANT);

        // The tenant id observed while each tenant's changelog runs must match the tenant being upgraded, not the
        // default "public" value (see GitHub issue bytechef-cloud#119).

        assertThat(fetchProbeTenantIds("bytechef_000001")).containsExactly("000001");
        assertThat(fetchProbeTenantIds("bytechef_000002")).containsExactly("000002");
        assertThat(countAppliedChangeSets("bytechef_000001")).isEqualTo(2);
        assertThat(countAppliedChangeSets("bytechef_000002")).isEqualTo(2);
    }

    @Test
    void testLoadChangelogRestoresPreviousTenantId() {
        TenantContext.setCurrentTenantId("000099");

        multiTenantService.loadChangelog(List.of("000001"), Tenancy.MULTITENANT);

        // The tenant id active before the upgrade must be restored afterward, not reset to the default "public".

        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("000099");
        assertThat(fetchProbeTenantIds("bytechef_000001")).containsExactly("000001");
    }

    @Test
    void testLoadChangelogUpgradesPendingTenantThatIsRefusedOtherwise() {
        tenantDeletionRepository.savePendingDeletion("000002", "admin", Instant.now(), Instant.now());

        AtomicReference<TenantDeletionService> tenantDeletionServiceReference = new AtomicReference<>();

        DataSource guardedDataSource = new BaseDataSource(
            dataSource, new TenantAccessGuard(tenantDeletionServiceReference::get)) {};

        // The service reads through the data source it guards, as in the application.

        tenantDeletionServiceReference.set(
            new TenantDeletionServiceImpl(new TenantDeletionRepository(guardedDataSource)));

        MultiTenantService guardedMultiTenantService = new MultiTenantService(
            guardedDataSource, mock(ApplicationEventPublisher.class), liquibaseProperties, tenantRepository);

        guardedMultiTenantService.setResourceLoader(resourceLoader);

        guardedMultiTenantService.loadChangelog(List.of("000001", "000002"), Tenancy.MULTITENANT);

        assertThat(countAppliedChangeSets("bytechef_000002")).isEqualTo(2);
        assertThatThrownBy(() -> TenantContext.callWithTenantId("000002", guardedDataSource::getConnection))
            .matches(InactiveTenantException::isCauseOf);
    }

    private void assertTenantCanBeCreated() {
        assertThat(multiTenantService.createTenant()).isEqualTo("000003");

        assertThat(tenantRepository.findTenantIds()).containsExactlyInAnyOrder("000001", "000002", "000003");
        assertThat(countAppliedChangeSets("bytechef_000003")).isEqualTo(2);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private void createUserTable(String schema) {
        jdbcTemplate.execute("CREATE TABLE " + schema + ".user (email VARCHAR(255), login VARCHAR(255))");
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private int countAppliedChangeSets(String schema) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + schema + ".databasechangelog WHERE id LIKE '20261031000000%'", Integer.class);

        return count == null ? 0 : count;
    }

    private MultiTenantService createMultiTenantService(
        ApplicationEventPublisher applicationEventPublisher, ResourceLoader changelogResourceLoader) {

        MultiTenantService newMultiTenantService = new MultiTenantService(
            dataSource, applicationEventPublisher, liquibaseProperties, tenantRepository);

        newMultiTenantService.setResourceLoader(changelogResourceLoader);

        return newMultiTenantService;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<String> fetchProbeTenantIds(String schema) {
        return jdbcTemplate.queryForList("SELECT tenant_id FROM " + schema + ".tenant_changelog_probe", String.class);
    }
}
