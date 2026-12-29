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

package com.bytechef.platform.workflow.execution.job;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.workflow.execution.domain.TriggerDelivery;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * @author Ivica Cardic
 */
public class TriggerDeliveryJob {

    private static final Logger log = LoggerFactory.getLogger(TriggerDeliveryJob.class);

    private static final String DELIVERY_ID_RETENTION_PROPERTY = "bytechef.webhook.delivery-id-retention";
    private static final int START_BATCH_SIZE = 100;
    private static final Duration START_GRACE_PERIOD = Duration.ofMinutes(1);

    private final Duration deliveryIdRetention;
    private final JobFacade jobFacade;
    private final JobService jobService;
    private final TenantService tenantService;
    private final TriggerDeliveryService triggerDeliveryService;
    private final TriggerExecutionService triggerExecutionService;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public TriggerDeliveryJob(
        ApplicationProperties applicationProperties, JobFacade jobFacade, JobService jobService,
        TenantService tenantService, TriggerDeliveryService triggerDeliveryService,
        TriggerExecutionService triggerExecutionService) {

        this.deliveryIdRetention = getDeliveryIdRetention(applicationProperties);
        this.jobFacade = jobFacade;
        this.jobService = jobService;
        this.tenantService = tenantService;
        this.triggerDeliveryService = triggerDeliveryService;
        this.triggerExecutionService = triggerExecutionService;
    }

    @Scheduled(fixedDelay = 2, timeUnit = TimeUnit.MINUTES)
    @SchedulerLock(name = "startCreatedTriggerDeliveryJobs", lockAtLeastFor = "PT30S", lockAtMostFor = "PT10M")
    public void startCreatedJobs() {
        Instant startRequestedBefore = Instant.now()
            .minus(START_GRACE_PERIOD);

        runForEachTenant(() -> startJobsRequestedBefore(startRequestedBefore));
    }

    @Scheduled(cron = "0 45 * * * ?")
    @SchedulerLock(name = "purgeExpiredTriggerDeliveries", lockAtLeastFor = "PT5M", lockAtMostFor = "PT1H")
    public void purgeExpiredDeliveries() {
        Instant createdBefore = Instant.now()
            .minus(deliveryIdRetention);

        runForEachTenant(() -> purgeDeliveriesCreatedBefore(createdBefore));
    }

    private static Duration getDeliveryIdRetention(ApplicationProperties applicationProperties) {
        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        Duration deliveryIdRetention = Objects.requireNonNull(
            webhook.getDeliveryIdRetention(), DELIVERY_ID_RETENTION_PROPERTY + " must be set");

        if (deliveryIdRetention.isNegative() || deliveryIdRetention.isZero()) {
            throw new IllegalStateException(
                DELIVERY_ID_RETENTION_PROPERTY + " must be greater than 0, but is " + deliveryIdRetention);
        }

        return deliveryIdRetention;
    }

    private void purgeDeliveriesCreatedBefore(Instant createdBefore) {
        int deleted = triggerDeliveryService.deleteTriggerDeliveries(createdBefore);

        if (deleted > 0) {
            log.info("Webhook delivery retention: deleted {} row(s) created before {}", deleted, createdBefore);
        } else {
            log.debug("Webhook delivery retention: no rows created before {}", createdBefore);
        }
    }

    private void runForEachTenant(Runnable task) {
        if (!tenantService.isMultiTenantEnabled()) {
            task.run();

            return;
        }

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(tenantId, task::run);
            } catch (RuntimeException exception) {
                log.error("Webhook delivery background task failed for tenant {}", tenantId, exception);
            }
        }
    }

    private boolean startJobIfCreated(long jobId) {
        try {
            Optional<Job> jobOptional = jobService.fetchJob(jobId)
                .filter(job -> job.getStatus() == Job.Status.CREATED);

            if (jobOptional.isEmpty()) {
                return false;
            }

            jobFacade.startCreatedJob(jobId);

            return true;
        } catch (RuntimeException exception) {
            log.error("Could not start job {} of a webhook delivery", jobId, exception);

            return false;
        }
    }

    private int startJobs(TriggerDelivery triggerDelivery) {
        long triggerDeliveryId = Objects.requireNonNull(triggerDelivery.getId());
        int startedJobCount = 0;

        try {
            triggerDeliveryService.updateStartRequestedDate(triggerDeliveryId, Instant.now());

            List<TriggerExecution> triggerExecutions = triggerExecutionService.getTriggerExecutions(
                List.of(triggerDelivery.getTriggerExecutionId()));

            for (TriggerExecution triggerExecution : triggerExecutions) {
                for (long jobId : triggerExecution.getJobIds()) {
                    if (startJobIfCreated(jobId)) {
                        startedJobCount++;
                    }
                }
            }
        } catch (RuntimeException exception) {
            log.error("Could not start the runs of webhook delivery row {}", triggerDeliveryId, exception);
        }

        return startedJobCount;
    }

    private void startJobsRequestedBefore(Instant startRequestedBefore) {
        List<TriggerDelivery> triggerDeliveries = triggerDeliveryService.getTriggerDeliveriesToStart(
            startRequestedBefore, START_BATCH_SIZE);

        int startedDeliveryCount = 0;
        int startedJobCount = 0;

        for (TriggerDelivery triggerDelivery : triggerDeliveries) {
            int jobCount = startJobs(triggerDelivery);

            if (jobCount > 0) {
                startedDeliveryCount++;
                startedJobCount += jobCount;
            }
        }

        if (startedJobCount > 0) {
            Instant oldestCreatedDate = triggerDeliveries.stream()
                .map(TriggerDelivery::getCreatedDate)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);

            log.warn(
                "Tenant {}: sent the start event again for {} run(s) of {} webhook delivery(ies){}, the oldest " +
                    "created at {}",
                TenantContext.getCurrentTenantId(), startedJobCount, startedDeliveryCount,
                triggerDeliveries.size() == START_BATCH_SIZE ? " (the limit of one pass)" : "", oldestCreatedDate);
        }
    }
}
