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

package com.bytechef.platform.data.table.file.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class DataTableFileCleanupSchedulerTest {

    @Mock
    private DataTableFileFacade dataTableFileFacade;

    @InjectMocks
    private DataTableFileCleanupScheduler dataTableFileCleanupScheduler;

    @Mock
    private TenantService tenantService;

    @Test
    void testCleanUpFilesContinuesAfterTenantFailure() {
        List<String> cleanedTenantIds = new ArrayList<>();

        when(tenantService.isMultiTenantEnabled()).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002"));
        when(dataTableFileFacade.cleanUpFiles(any())).thenAnswer(invocation -> {
            String tenantId = TenantContext.getCurrentTenantId();

            if (tenantId.equals("000001")) {
                throw new IllegalStateException("Schema unavailable");
            }

            cleanedTenantIds.add(tenantId);

            return 1;
        });

        dataTableFileCleanupScheduler.cleanUpFiles();

        assertThat(cleanedTenantIds).containsExactly("000002");
    }

    @Test
    void testCleanUpFilesOfASingleTenant() {
        when(tenantService.isMultiTenantEnabled()).thenReturn(false);

        dataTableFileCleanupScheduler.cleanUpFiles();

        ArgumentCaptor<Instant> instantArgumentCaptor = ArgumentCaptor.forClass(Instant.class);

        verify(dataTableFileFacade).cleanUpFiles(instantArgumentCaptor.capture());
        verify(tenantService, never()).getTenantIds();

        Instant now = Instant.now();

        assertThat(instantArgumentCaptor.getValue())
            .isCloseTo(now.minus(Duration.ofHours(24)), within(1, ChronoUnit.MINUTES));
    }

    @Test
    void testCleanUpFilesRunsOnOneCoordinatorAtATime() throws NoSuchMethodException {
        SchedulerLock schedulerLock = DataTableFileCleanupScheduler.class
            .getMethod("cleanUpFiles")
            .getAnnotation(SchedulerLock.class);
        Scheduled scheduled = DataTableFileCleanupScheduler.class
            .getMethod("cleanUpFiles")
            .getAnnotation(Scheduled.class);

        assertThat(schedulerLock.name()).isEqualTo("dataTableFileCleanup");
        assertThat(schedulerLock.lockAtLeastFor()).isEqualTo("PT5M");
        assertThat(schedulerLock.lockAtMostFor()).isEqualTo("PT1H");
        assertThat(scheduled.cron()).isEqualTo("${bytechef.data-table.file.cleanup-cron:0 50 2 * * *}");
    }

    @Test
    void testRegisteredOnCoordinatorOnly() {
        ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
            .withUserConfiguration(DataTableFileCleanupScheduler.class)
            .withBean(DataTableFileFacade.class, () -> mock(DataTableFileFacade.class))
            .withBean(TenantService.class, () -> mock(TenantService.class));

        applicationContextRunner.run(context -> assertThat(context).hasSingleBean(DataTableFileCleanupScheduler.class));

        applicationContextRunner.withPropertyValues("bytechef.coordinator.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(DataTableFileCleanupScheduler.class));
    }
}
