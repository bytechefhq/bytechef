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

import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.CONNECTION_ID;
import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.DYNAMIC_WEBHOOK_TRIGGER_REFRESH;
import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.ONE_TIME_TASK;
import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.POLLING_TRIGGER;
import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.SCHEDULE_TRIGGER;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.scheduler.job.DynamicWebhookTriggerRefreshJob;
import com.bytechef.platform.scheduler.job.OneTimeSchedulerJob;
import com.bytechef.platform.scheduler.job.PollingTriggerJob;
import com.bytechef.platform.scheduler.job.ScheduleTriggerJob;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.text.ParseException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import org.quartz.CronExpression;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class QuartzTriggerScheduler implements TriggerScheduler {

    private final int pollingTriggerCheckPeriod;
    private final Scheduler scheduler;

    private static final Logger log = LoggerFactory.getLogger(QuartzTriggerScheduler.class);

    @SuppressFBWarnings("EI")
    public QuartzTriggerScheduler(
        ApplicationProperties.Coordinator.Trigger.Polling polling, Scheduler scheduler) {

        this.pollingTriggerCheckPeriod = polling.getCheckPeriod();
        this.scheduler = scheduler;
    }

    public void cancelDynamicWebhookTriggerRefresh(String workflowExecutionId) {
        deleteJob(workflowExecutionId, DYNAMIC_WEBHOOK_TRIGGER_REFRESH);
    }

    @Override
    public void cancelOneTimeTask(long jobId) {
        deleteJob(getOneTimeTaskName(jobId), ONE_TIME_TASK);
    }

    @Override
    public void cancelScheduleTrigger(String workflowExecutionId) {
        deleteJob(workflowExecutionId, SCHEDULE_TRIGGER);
    }

    @Override
    public void cancelPollingTrigger(String workflowExecutionId) {
        deleteJob(workflowExecutionId, POLLING_TRIGGER);
    }

    @Override
    public void scheduleDynamicWebhookTriggerRefresh(
        Instant webhookExpirationDate, String componentName, int componentVersion,
        WorkflowExecutionId workflowExecutionId, Long connectionId) {

        JobDetail jobDetail = JobBuilder.newJob(DynamicWebhookTriggerRefreshJob.class)
            .withIdentity(JobKey.jobKey(workflowExecutionId.toString(), DYNAMIC_WEBHOOK_TRIGGER_REFRESH))
            .usingJobData("workflowExecutionId", workflowExecutionId.toString())
            .usingJobData(CONNECTION_ID, connectionId)
            .build();

        Trigger trigger = TriggerBuilder.newTrigger()
            .withIdentity(TriggerKey.triggerKey(workflowExecutionId.toString(), DYNAMIC_WEBHOOK_TRIGGER_REFRESH))
            .startAt(Date.from(webhookExpirationDate))
            .build();

        try {
            scheduleJob(jobDetail, trigger);
        } catch (SchedulerException exception) {
            throw new IllegalStateException(
                "Unable to schedule the refresh of dynamic webhook trigger with workflowExecutionId: " +
                    workflowExecutionId,
                exception);
        }
    }

    @Override
    public void scheduleScheduleTrigger(
        String pattern, String zoneId, Map<String, Object> output, WorkflowExecutionId workflowExecutionId) {

        JobDetail jobDetail = JobBuilder.newJob(ScheduleTriggerJob.class)
            .withIdentity(JobKey.jobKey(workflowExecutionId.toString(), SCHEDULE_TRIGGER))
            .usingJobData("output", JsonUtils.write(output))
            .usingJobData("workflowExecutionId", workflowExecutionId.toString())
            .build();

        CronScheduleBuilder cronScheduleBuilder = CronScheduleBuilder.cronSchedule(pattern)
            .inTimeZone(TimeZone.getTimeZone(ZoneId.of(zoneId)));

        Trigger trigger = TriggerBuilder.newTrigger()
            .withIdentity(TriggerKey.triggerKey(workflowExecutionId.toString(), SCHEDULE_TRIGGER))
            .withSchedule(cronScheduleBuilder)
            .startNow()
            .build();

        schedule(jobDetail, trigger);
    }

    @Override
    public void validateScheduleTrigger(String pattern, String zoneId) {
        TriggerScheduler.super.validateScheduleTrigger(pattern, zoneId);

        CronExpression cronExpression;

        try {
            cronExpression = new CronExpression(pattern);
        } catch (ParseException exception) {
            throw new IllegalArgumentException(exception.getMessage(), exception);
        }

        cronExpression.setTimeZone(TimeZone.getTimeZone(ZoneId.of(zoneId)));

        if (cronExpression.getNextValidTimeAfter(new Date()) == null) {
            throw new IllegalArgumentException("The cron expression never runs");
        }
    }

    @Override
    public void schedulePollingTrigger(WorkflowExecutionId workflowExecutionId) {
        JobDetail jobDetail = JobBuilder.newJob(PollingTriggerJob.class)
            .withIdentity(JobKey.jobKey(workflowExecutionId.toString(), POLLING_TRIGGER))
            .usingJobData("workflowExecutionId", workflowExecutionId.toString())
            .build();

        Trigger trigger = TriggerBuilder.newTrigger()
            .withIdentity(TriggerKey.triggerKey(workflowExecutionId.toString(), POLLING_TRIGGER))
            .withSchedule(
                SimpleScheduleBuilder.repeatMinutelyForever(pollingTriggerCheckPeriod))
            .startNow()
            .build();

        schedule(jobDetail, trigger);
    }

    @Override
    public void scheduleOneTimeTask(Instant executeAt, Map<String, ?> output, long jobId) {
        String oneTimeTaskName = getOneTimeTaskName(jobId);

        JobBuilder jobBuilder = JobBuilder.newJob(OneTimeSchedulerJob.class)
            .withIdentity(JobKey.jobKey(oneTimeTaskName, ONE_TIME_TASK))
            .usingJobData("jobId", jobId)
            .usingJobData(OneTimeSchedulerJob.TENANT_ID, TenantContext.getCurrentTenantId());

        if (output != null && !output.isEmpty()) {
            jobBuilder.usingJobData(OneTimeSchedulerJob.CONTINUE_PARAMETERS, JsonUtils.write(output));
        }

        JobDetail jobDetail = jobBuilder.build();

        Trigger trigger = TriggerBuilder.newTrigger()
            .withIdentity(TriggerKey.triggerKey(oneTimeTaskName, ONE_TIME_TASK))
            .startAt(Date.from(executeAt))
            .build();

        schedule(jobDetail, trigger);
    }

    private void deleteJob(String jobName, String jobGroup) {
        try {
            JobKey jobKey = JobKey.jobKey(jobName, jobGroup);

            if (scheduler.checkExists(jobKey) && scheduler.deleteJob(jobKey)) {
                log.trace("Trigger job removed for jobName: {}, jobGroup: {}", jobName, jobGroup);

                return;
            }

            log.debug("Trigger job not found for jobName: {}, jobGroup: {}", jobName, jobGroup);
        } catch (SchedulerException e) {
            throw new IllegalStateException(
                "Unable to delete trigger job for jobName: %s, jobGroup: %s".formatted(jobName, jobGroup), e);
        }
    }

    private static String getOneTimeTaskName(long jobId) {
        String tenantId = TenantContext.getCurrentTenantId();

        if (TenantContext.DEFAULT_TENANT_ID.equals(tenantId)) {
            return String.valueOf(jobId);
        }

        return tenantId + "_" + jobId;
    }

    private void schedule(JobDetail jobDetail, Trigger trigger) {
        try {
            scheduleJob(jobDetail, trigger);
        } catch (SchedulerException e) {
            log.error("Unable to re-schedule trigger job with key: {}", jobDetail.getKey(), e);
        }
    }

    private void scheduleJob(JobDetail jobDetail, Trigger trigger) throws SchedulerException {
        if (scheduler.checkExists(jobDetail.getKey())) {
            scheduler.deleteJob(jobDetail.getKey());
        }

        scheduler.scheduleJob(jobDetail, trigger);

        log.trace("Re-scheduled trigger job with key: {}", jobDetail.getKey());
    }
}
