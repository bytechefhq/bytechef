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

package com.bytechef.platform.coordinator.monitor;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Deletes the Current Execution Data Storage values of runs that failed or were stopped long ago. They are kept until
 * then, because a restart goes on from them.
 *
 * @author Ivica Cardic
 */
public class ExecutionDataMonitor {

    private static final Logger log = LoggerFactory.getLogger(ExecutionDataMonitor.class);

    private final @Nullable DataStorage dataStorage;
    private final JobService jobService;
    private final Duration retention;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public ExecutionDataMonitor(
        @Nullable DataStorage dataStorage, JobService jobService, Duration retention, TenantService tenantService) {

        this.dataStorage = dataStorage;
        this.jobService = jobService;
        this.retention = retention;
        this.tenantService = tenantService;
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT6H")
    @SchedulerLock(name = "executionDataMonitor", lockAtLeastFor = "PT5M", lockAtMostFor = "PT2H")
    public void deleteExpiredExecutionData() {
        if (dataStorage == null) {
            return;
        }

        Instant now = Instant.now();

        Instant endDateBefore = now.minus(retention);

        for (String tenantId : tenantService.getTenantIds()) {
            for (PlatformType type : PlatformType.values()) {
                try {
                    TenantContext.runWithTenantId(
                        tenantId, () -> deleteExpiredExecutionData(dataStorage, type, endDateBefore));
                } catch (UnsupportedOperationException exception) {
                    log.debug("This Data Storage provider cannot list its values, so none are deleted");

                    return;
                } catch (RuntimeException exception) {
                    log.warn("The deletion of old Data Storage values failed for tenant {}", tenantId, exception);
                }
            }
        }
    }

    private void deleteExpiredExecutionData(DataStorage dataStorage, PlatformType type, Instant endDateBefore) {
        for (String scopeId : dataStorage.getScopeIds(DataStorageScope.CURRENT_EXECUTION, type, endDateBefore)) {
            try {
                if (isEndedBefore(scopeId, endDateBefore)) {
                    dataStorage.deleteScopeData(DataStorageScope.CURRENT_EXECUTION, scopeId, type);
                }
            } catch (UnsupportedOperationException exception) {
                throw exception;
            } catch (RuntimeException exception) {
                log.warn("Failed to delete the Current Execution Data Storage values of job {}", scopeId, exception);
            }
        }
    }

    private boolean isEndedBefore(String scopeId, Instant endDateBefore) {
        long jobId;

        try {
            jobId = Long.parseLong(scopeId);
        } catch (NumberFormatException exception) {
            return false;
        }

        // the values of a deleted job are deleted together with it

        return jobService.fetchJob(jobId)
            .map(job -> isEndedBefore(getRootJob(job), endDateBefore))
            .orElse(false);
    }

    /**
     * A restart of a run reads the values of its subflows, so they are kept as long as the ones of the run.
     */
    private Job getRootJob(Job job) {
        Job rootJob = job;

        while (rootJob.getParentTaskExecutionId() != null) {
            Optional<Job> parentJobOptional = jobService.fetchTaskExecutionJob(rootJob.getParentTaskExecutionId());

            if (parentJobOptional.isEmpty()) {
                break;
            }

            rootJob = parentJobOptional.get();
        }

        return rootJob;
    }

    private static boolean isEndedBefore(Job job, Instant endDateBefore) {
        boolean ended = switch (job.getStatus()) {
            case CANCELLED, COMPLETED, FAILED, PAYMENT_REQUIRED -> true;
            case STOPPED -> !JobSuspends.isAwaitingResume(job);
            default -> false;
        };

        if (!ended) {
            return false;
        }

        // the end date of a stopped run can be the one of an earlier pause

        Instant lastModifiedDate = job.getLastModifiedDate();
        Instant endDate = job.getEndDate();

        return (lastModifiedDate == null || lastModifiedDate.isBefore(endDateBefore)) &&
            (endDate == null || endDate.isBefore(endDateBefore)) && (lastModifiedDate != null || endDate != null);
    }
}
