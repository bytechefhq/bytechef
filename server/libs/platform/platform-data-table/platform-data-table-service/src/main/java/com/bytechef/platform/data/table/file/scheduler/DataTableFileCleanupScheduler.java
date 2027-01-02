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

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnCoordinator
public class DataTableFileCleanupScheduler {

    private static final Duration WAITING_UPLOAD_RETENTION = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(DataTableFileCleanupScheduler.class);

    private final DataTableFileFacade dataTableFileFacade;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public DataTableFileCleanupScheduler(DataTableFileFacade dataTableFileFacade, TenantService tenantService) {
        this.dataTableFileFacade = dataTableFileFacade;
        this.tenantService = tenantService;
    }

    @Scheduled(cron = "${bytechef.data-table.file.cleanup-cron:0 50 2 * * *}")
    @SchedulerLock(name = "dataTableFileCleanup", lockAtLeastFor = "PT5M", lockAtMostFor = "PT1H")
    public void cleanUpFiles() {
        if (!tenantService.isMultiTenantEnabled()) {
            cleanUpTenantFiles();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, this::cleanUpTenantFiles);
            } catch (RuntimeException exception) {
                log.error("Data table file cleanup failed for tenant {}", tenantId, exception);
            }
        }
    }

    private void cleanUpTenantFiles() {
        Instant now = Instant.now();

        int removedCount = dataTableFileFacade.cleanUpFiles(now.minus(WAITING_UPLOAD_RETENTION));

        if (log.isDebugEnabled()) {
            log.debug("Removed {} data table files", removedCount);
        }
    }
}
