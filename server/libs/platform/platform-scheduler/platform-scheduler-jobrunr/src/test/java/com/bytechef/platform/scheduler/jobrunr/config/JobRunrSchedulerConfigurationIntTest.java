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

package com.bytechef.platform.scheduler.jobrunr.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.scheduler.jobrunr.JobRunrSchedules;
import com.bytechef.platform.scheduler.jobrunr.JobRunrTriggerScheduler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantDeletionService;
import com.bytechef.tenant.sql.BaseDataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobrunr.jobs.states.StateName;
import org.jobrunr.scheduling.JobScheduler;
import org.jobrunr.storage.StorageProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class JobRunrSchedulerConfigurationIntTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:16-alpine");

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testTimerOfAnInactiveTenantIsCancelledDuringTeardown() throws Exception {
        PGSimpleDataSource postgresDataSource = new PGSimpleDataSource();

        postgresDataSource.setUrl(POSTGRESQL_CONTAINER.getJdbcUrl());
        postgresDataSource.setUser(POSTGRESQL_CONTAINER.getUsername());
        postgresDataSource.setPassword(POSTGRESQL_CONTAINER.getPassword());

        try (Connection connection = postgresDataSource.getConnection();
            Statement statement = connection.createStatement()) {

            statement.execute("CREATE SCHEMA bytechef_000004");
        }

        AtomicBoolean inactive = new AtomicBoolean();
        TenantDeletionService tenantDeletionService = Mockito.mock(TenantDeletionService.class);

        Mockito.when(tenantDeletionService.isInactive("000004"))
            .thenAnswer(invocation -> inactive.get());

        BaseDataSource dataSource = new BaseDataSource(
            postgresDataSource, new TenantAccessGuard(() -> tenantDeletionService)) {};

        JobRunrSchedulerConfiguration configuration = new JobRunrSchedulerConfiguration();

        try (StorageProvider storageProvider = configuration.jobRunrStorageProvider(
            dataSource, configuration.jobRunrJsonMapper())) {

            JobScheduler jobScheduler = configuration.jobRunrJobScheduler(storageProvider);

            JobRunrSchedules jobRunrSchedules = configuration.jobRunrSchedules(jobScheduler, storageProvider);

            JobRunrTriggerScheduler triggerScheduler = new JobRunrTriggerScheduler(
                new ApplicationProperties.Coordinator.Trigger.Polling(), jobRunrSchedules);

            TenantContext.setCurrentTenantId("000004");

            triggerScheduler.scheduleOneTimeTask(
                Instant.now()
                    .plusSeconds(3600),
                Map.of(), 1L);

            assertThat(storageProvider.countJobs(StateName.SCHEDULED)).isOne();

            inactive.set(true);

            assertThatThrownBy(dataSource::getConnection).isInstanceOf(InactiveTenantException.class);

            TenantAccessGuard.runAsTeardown(() -> triggerScheduler.cancelOneTimeTask(1L));

            assertThat(storageProvider.countJobs(StateName.SCHEDULED)).isZero();
        }
    }
}
