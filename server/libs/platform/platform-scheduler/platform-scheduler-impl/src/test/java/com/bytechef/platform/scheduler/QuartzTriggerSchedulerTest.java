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

package com.bytechef.platform.scheduler;

import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.ONE_TIME_TASK;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.scheduler.job.OneTimeSchedulerJob;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class QuartzTriggerSchedulerTest {

    private final Scheduler scheduler = mock(Scheduler.class);
    private final QuartzTriggerScheduler quartzTriggerScheduler = new QuartzTriggerScheduler(
        new ApplicationProperties.Coordinator.Trigger.Polling(), scheduler);

    @Test
    void testScheduleOneTimeTaskKeepsTheSameJobIdOfTwoTenantsApart() throws Exception {
        Instant executeAt = Instant.now()
            .plus(5, ChronoUnit.MINUTES);

        TenantContext.runWithTenantId(
            "tenant1", () -> quartzTriggerScheduler.scheduleOneTimeTask(executeAt, Map.of(), 7L));
        TenantContext.runWithTenantId(
            "tenant2", () -> quartzTriggerScheduler.scheduleOneTimeTask(executeAt, Map.of(), 7L));

        ArgumentCaptor<JobDetail> jobDetailArgumentCaptor = ArgumentCaptor.forClass(JobDetail.class);
        ArgumentCaptor<Trigger> triggerArgumentCaptor = ArgumentCaptor.forClass(Trigger.class);

        verify(scheduler, times(2)).scheduleJob(jobDetailArgumentCaptor.capture(), triggerArgumentCaptor.capture());

        List<JobDetail> jobDetails = jobDetailArgumentCaptor.getAllValues();
        List<Trigger> triggers = triggerArgumentCaptor.getAllValues();

        Assertions.assertEquals(JobKey.jobKey("tenant1_7", ONE_TIME_TASK), jobDetails.getFirst()
            .getKey());
        Assertions.assertEquals(JobKey.jobKey("tenant2_7", ONE_TIME_TASK), jobDetails.getLast()
            .getKey());
        Assertions.assertEquals("tenant1_7", triggers.getFirst()
            .getKey()
            .getName());
        Assertions.assertEquals("tenant1", jobDetails.getFirst()
            .getJobDataMap()
            .getString(OneTimeSchedulerJob.TENANT_ID));
        Assertions.assertEquals("tenant2", jobDetails.getLast()
            .getJobDataMap()
            .getString(OneTimeSchedulerJob.TENANT_ID));
    }

    @Test
    void testScheduleOneTimeTaskKeepsTheUnqualifiedKeyForTheDefaultTenant() throws Exception {
        quartzTriggerScheduler.scheduleOneTimeTask(
            Instant.now()
                .plus(5, ChronoUnit.MINUTES),
            Map.of(), 7L);

        ArgumentCaptor<JobDetail> jobDetailArgumentCaptor = ArgumentCaptor.forClass(JobDetail.class);

        verify(scheduler).scheduleJob(jobDetailArgumentCaptor.capture(), any());

        JobDetail jobDetail = jobDetailArgumentCaptor.getValue();

        Assertions.assertEquals(JobKey.jobKey("7", ONE_TIME_TASK), jobDetail.getKey());
        Assertions.assertEquals(
            TenantContext.DEFAULT_TENANT_ID, jobDetail.getJobDataMap()
                .getString(OneTimeSchedulerJob.TENANT_ID));
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefreshThrowsWhenTheJobCannotBeScheduled() throws Exception {
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 7L, "workflow-uuid", "trigger_1");
        SchedulerException schedulerException = new SchedulerException("job store unavailable");
        Instant webhookExpirationDate = Instant.now()
            .plus(5, ChronoUnit.MINUTES);

        when(scheduler.scheduleJob(any(JobDetail.class), any(Trigger.class))).thenThrow(schedulerException);

        IllegalStateException exception = Assertions.assertThrows(
            IllegalStateException.class,
            () -> quartzTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
                webhookExpirationDate, "webhook", 1, workflowExecutionId, 42L));

        Assertions.assertSame(schedulerException, exception.getCause());
    }

    @Test
    void testSchedulePollingTriggerLogsAFailureToScheduleTheJob() throws Exception {
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 7L, "workflow-uuid", "trigger_1");

        when(scheduler.scheduleJob(any(JobDetail.class), any(Trigger.class)))
            .thenThrow(new SchedulerException("job store unavailable"));

        Assertions.assertDoesNotThrow(() -> quartzTriggerScheduler.schedulePollingTrigger(workflowExecutionId));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0 0 9 ? * 2-6", "0 0 9 ? * MON-FRI 2099", "0 0 9 ? * MON *", "0 0 9 L * ?", "0 0 9 ? * MON#2"
    })
    void testValidateScheduleTriggerAcceptsWhatQuartzRuns(String pattern) {
        Assertions.assertDoesNotThrow(
            () -> quartzTriggerScheduler.validateScheduleTrigger(pattern, "Europe/Zagreb"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0 0 9 * * *", "0 61 9 ? * *", "0 0 9 31 2 ?", "0 0 9 ? * MON 2020", "0 0 9 *"
    })
    void testValidateScheduleTriggerRefusesWhatQuartzCannotRun(String pattern) {
        Assertions.assertThrows(
            IllegalArgumentException.class, () -> quartzTriggerScheduler.validateScheduleTrigger(pattern, "UTC"));
    }

    @Test
    void testValidateScheduleTriggerLooksForTheNextRunInTheGivenTimezone() {
        String westernZoneId = "Etc/GMT+12";
        String easternZoneId = "Etc/GMT-14";

        ZonedDateTime nextWesternRun = ZonedDateTime.now(ZoneId.of(westernZoneId))
            .plusHours(1);
        ZonedDateTime lastEasternRun = ZonedDateTime.now(ZoneId.of(easternZoneId))
            .minusHours(1);

        Assertions.assertDoesNotThrow(
            () -> quartzTriggerScheduler.validateScheduleTrigger(toSingleRunPattern(nextWesternRun), westernZoneId));
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> quartzTriggerScheduler.validateScheduleTrigger(toSingleRunPattern(lastEasternRun), easternZoneId));
    }

    private static String toSingleRunPattern(ZonedDateTime zonedDateTime) {
        return zonedDateTime.format(DateTimeFormatter.ofPattern("0 m H d M '?' yyyy"));
    }

    @Test
    void testValidateScheduleTriggerRefusesAnUnknownTimezone() {
        IllegalArgumentException exception = Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> quartzTriggerScheduler.validateScheduleTrigger("0 0 9 * * ?", "Zagreb"));

        Assertions.assertEquals("Unknown timezone 'Zagreb'", exception.getMessage());
    }

    @Test
    void testCancelOneTimeTaskDeletesOnlyTheCurrentTenantsTask() throws Exception {
        JobKey tenantJobKey = JobKey.jobKey("tenant1_7", ONE_TIME_TASK);

        when(scheduler.checkExists(tenantJobKey)).thenReturn(true);
        when(scheduler.deleteJob(tenantJobKey)).thenReturn(true);

        TenantContext.runWithTenantId("tenant1", () -> quartzTriggerScheduler.cancelOneTimeTask(7L));

        verify(scheduler).deleteJob(tenantJobKey);
        verify(scheduler, never()).deleteJob(JobKey.jobKey("7", ONE_TIME_TASK));
    }

    @Test
    void testCancelFailsWhenTheJobCannotBeDeleted() throws Exception {
        when(scheduler.checkExists(any(JobKey.class))).thenThrow(new SchedulerException("database is down"));

        QuartzConnectionRefreshScheduler quartzConnectionRefreshScheduler = new QuartzConnectionRefreshScheduler(
            scheduler);

        Assertions.assertThrows(
            IllegalStateException.class, () -> quartzTriggerScheduler.cancelPollingTrigger("workflow"));
        Assertions.assertThrows(
            IllegalStateException.class,
            () -> quartzConnectionRefreshScheduler.cancelConnectionRefresh(1L, "000001"));
    }
}
