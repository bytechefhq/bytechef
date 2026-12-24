/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.tenant.config.TenantMultiServiceIntTestConfiguration;
import com.bytechef.tenant.domain.TenantDeletion;
import com.bytechef.tenant.domain.TenantDeletion.Status;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
class TenantDeletionRepositoryIntTest {

    private static final Instant PURGE_AFTER = Instant.parse("2027-01-31T10:00:00Z");
    private static final Instant REQUESTED_DATE = Instant.parse("2027-01-01T10:00:00Z");
    private static final Instant TEARDOWN_DATE = Instant.parse("2027-01-01T10:15:00Z");

    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TenantDeletionRepository tenantDeletionRepository;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM public.tenant_deletion");
    }

    @Test
    void testSavePendingDeletion() {
        assertThat(savePendingDeletion("admin")).isTrue();

        assertThat(tenantDeletionRepository.findByTenantId("000001")).contains(
            new TenantDeletion("000001", Status.PENDING_DELETION, "admin", REQUESTED_DATE, PURGE_AFTER, null));
        assertThat(tenantDeletionRepository.findByTenantId("000002")).isEmpty();
        assertThat(tenantDeletionRepository.findInactiveTenantIds()).containsExactly("000001");
    }

    @Test
    void testSavePendingDeletionKeepsFirstRequest() {
        savePendingDeletion("first");

        assertThat(savePendingDeletion("second")).isFalse();
        assertThat(tenantDeletionRepository.findByTenantId("000001"))
            .map(TenantDeletion::requestedBy)
            .contains("first");
    }

    @Test
    void testSavePendingDeletionDoesNotReopenPurgedTenant() {
        savePendingDeletion("first");

        assertThat(tenantDeletionRepository.updatePendingToPurged("000001")).isTrue();
        assertThat(savePendingDeletion("second")).isFalse();
        assertThat(tenantDeletionRepository.findByTenantId("000001"))
            .map(TenantDeletion::status)
            .contains(Status.PURGED);
        assertThat(tenantDeletionRepository.findInactiveTenantIds()).containsExactly("000001");
    }

    @Test
    void testSavePendingDeletionRenewsCancelledDeletion() {
        savePendingDeletion("first");

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = ?", Status.CANCELLED.ordinal());

        assertThat(tenantDeletionRepository.findInactiveTenantIds()).isEmpty();
        assertThat(savePendingDeletion("second")).isTrue();
        assertThat(tenantDeletionRepository.findByTenantId("000001")).contains(
            new TenantDeletion("000001", Status.PENDING_DELETION, "second", REQUESTED_DATE, PURGE_AFTER, null));
    }

    @Test
    void testUpdatePendingToPurgedOnlyFromPending() {
        assertThat(tenantDeletionRepository.updatePendingToPurged("000001")).isFalse();

        savePendingDeletion("admin");

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = ?", Status.CANCELLED.ordinal());

        assertThat(tenantDeletionRepository.updatePendingToPurged("000001")).isFalse();
    }

    @Test
    void testFindPendingTeardowns() {
        savePendingDeletion("admin");

        assertThat(tenantDeletionRepository.findPendingTeardowns())
            .map(TenantDeletion::tenantId)
            .containsExactly("000001");

        tenantDeletionRepository.updatePendingTeardownDate("000001", TEARDOWN_DATE);

        assertThat(tenantDeletionRepository.findPendingTeardowns()).isEmpty();
        assertThat(tenantDeletionRepository.findByTenantId("000001"))
            .map(TenantDeletion::teardownDate)
            .contains(TEARDOWN_DATE);
    }

    @Test
    void testSavePendingDeletionClearsTeardownDateOfCancelledDeletion() {
        savePendingDeletion("first");

        tenantDeletionRepository.updatePendingTeardownDate("000001", TEARDOWN_DATE);

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = ?", Status.CANCELLED.ordinal());

        assertThat(tenantDeletionRepository.findPendingTeardowns()).isEmpty();

        savePendingDeletion("second");

        assertThat(tenantDeletionRepository.findPendingTeardowns()).hasSize(1);
    }

    @Test
    void testUpdatePendingTeardownDateOnlyWhilePending() {
        savePendingDeletion("admin");

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = ?", Status.CANCELLED.ordinal());

        tenantDeletionRepository.updatePendingTeardownDate("000001", TEARDOWN_DATE);

        TenantDeletion tenantDeletion = tenantDeletionRepository.findByTenantId("000001")
            .orElseThrow();

        assertThat(tenantDeletion.teardownDate()).isNull();
    }

    @Test
    void testFindDuePurges() {
        savePendingDeletion("admin");

        assertThat(tenantDeletionRepository.findDuePurges(PURGE_AFTER.minusSeconds(1))).isEmpty();
        assertThat(tenantDeletionRepository.findDuePurges(PURGE_AFTER))
            .extracting(TenantDeletion::tenantId)
            .containsExactly("000001");

        jdbcTemplate.update("UPDATE public.tenant_deletion SET status = ?", Status.CANCELLED.ordinal());

        assertThat(tenantDeletionRepository.findDuePurges(PURGE_AFTER)).isEmpty();
    }

    @Test
    void testRunWithPurgeLockExcludesTheSameTenantOnly() {
        List<Boolean> results = new ArrayList<>();
        Runnable nothing = () -> {};

        assertThatThrownBy(() -> tenantDeletionRepository.runWithPurgeLock("000001", () -> {
            results.add(tenantDeletionRepository.runWithPurgeLock("000001", nothing));
            results.add(tenantDeletionRepository.runWithPurgeLock("000002", nothing));

            throw new IllegalStateException("purge failed");
        })).hasMessage("purge failed");

        assertThat(results).containsExactly(false, true);
        assertThat(tenantDeletionRepository.runWithPurgeLock("000001", nothing)).isTrue();
    }

    private boolean savePendingDeletion(String requestedBy) {
        return tenantDeletionRepository.savePendingDeletion("000001", requestedBy, REQUESTED_DATE, PURGE_AFTER);
    }
}
