/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.monitor;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.tenant.config.TenantMultiServiceIntTestConfiguration;
import com.bytechef.ee.tenant.repository.TenantDeletionRepository;
import com.bytechef.ee.tenant.teardown.TenantTeardownExecutor;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.domain.TenantDeletion.Status;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.tenant.sql.BaseDataSource;
import com.bytechef.tenant.teardown.TenantPurgeContributor;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Two monitors stand in for two nodes.
 *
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
class TenantPurgeMonitorIntTest {

    private static final String TENANT_ID = "990001";

    private JdbcTemplate jdbcTemplate;
    private JdbcTemplate tenantJdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TenantDeletionRepository tenantDeletionRepository;

    @Autowired
    private TenantDeletionService tenantDeletionService;

    @Autowired
    private TenantService tenantService;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(dataSource);
        tenantJdbcTemplate = new JdbcTemplate(
            new BaseDataSource(dataSource, new TenantAccessGuard(() -> tenantDeletionService)) {});

        jdbcTemplate.execute("CREATE TABLE public.purge_probe (id INT)");
        jdbcTemplate.execute("INSERT INTO public.purge_probe VALUES (1), (2)");
        jdbcTemplate.execute("CREATE SCHEMA bytechef_" + TENANT_ID);
        jdbcTemplate.execute("CREATE TABLE bytechef_" + TENANT_ID + ".purge_probe (id INT)");

        Instant requestedDate = Instant.now()
            .minus(Duration.ofDays(31));

        tenantDeletionRepository.savePendingDeletion(
            TENANT_ID, "admin", requestedDate, requestedDate.plus(Duration.ofDays(30)));
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("DROP TABLE public.purge_probe");
        jdbcTemplate.execute("DROP SCHEMA IF EXISTS bytechef_" + TENANT_ID + " CASCADE");
        jdbcTemplate.update("DELETE FROM public.tenant_deletion");
    }

    @Test
    void testPurgeDueTenantsOnTwoNodesRunsOnceAndLeavesThePublicSchemaAlone() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releasedLatch = new CountDownLatch(1);
        AtomicInteger runCount = new AtomicInteger();

        TenantPurgeContributor tenantPurgeContributor = tenantId -> {
            runCount.incrementAndGet();
            startedLatch.countDown();

            await(releasedLatch);

            tenantJdbcTemplate.update("DELETE FROM purge_probe");
        };

        CompletableFuture<Void> firstNode = CompletableFuture.runAsync(
            tenantPurgeMonitor(tenantPurgeContributor)::purgeDueTenants);

        await(startedLatch);

        tenantPurgeMonitor(tenantPurgeContributor).purgeDueTenants();

        assertThat(getStatus()).isEqualTo(Status.PENDING_DELETION);

        releasedLatch.countDown();

        firstNode.get(30, TimeUnit.SECONDS);

        assertThat(runCount).hasValue(1);

        assertPurged();
    }

    @Test
    void testPurgeDueTenantsFailsInsteadOfDeletingPublicRowsWhenTheSchemaDisappears() {
        TenantPurgeContributor tenantPurgeContributor = tenantId -> {
            jdbcTemplate.execute("DROP SCHEMA bytechef_" + TENANT_ID + " CASCADE");

            tenantJdbcTemplate.update("DELETE FROM purge_probe");
        };

        tenantPurgeMonitor(tenantPurgeContributor).purgeDueTenants();

        assertThat(getStatus()).isEqualTo(Status.PENDING_DELETION);
        assertThat(countPublicRows()).isEqualTo(2);

        // The next sweep finds no schema left and completes the purge.
        tenantPurgeMonitor(tenantPurgeContributor).purgeDueTenants();

        assertPurged();
    }

    private void assertPurged() {
        assertThat(getStatus()).isEqualTo(Status.PURGED);
        assertThat(countPublicRows()).isEqualTo(2);
        assertThat(tenantService.getTenantIdsIncludingPendingDeletion()).doesNotContain(TENANT_ID);
        assertThat(
            jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = ?", Integer.class,
                "bytechef_" + TENANT_ID)).isZero();
    }

    private Integer countPublicRows() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM public.purge_probe", Integer.class);
    }

    private Status getStatus() {
        return tenantDeletionRepository.findByTenantId(TENANT_ID)
            .map(TenantDeletion::status)
            .orElseThrow();
    }

    private TenantPurgeMonitor tenantPurgeMonitor(TenantPurgeContributor tenantPurgeContributor) {
        return new TenantPurgeMonitor(
            tenantDeletionService, tenantService,
            new TenantTeardownExecutor(List.of(tenantPurgeContributor), List.of()));
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            assertThat(countDownLatch.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }
}
