/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.aws;

import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.DYNAMIC_WEBHOOK_TRIGGER_REFRESH;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_DYNAMIC_WEBHOOK_TRIGGER_REFRESH_QUEUE;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_ONE_TIME_TASK_QUEUE;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_POLLING_TRIGGER_QUEUE;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_SCHEDULE_TRIGGER_QUEUE;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants;
import com.bytechef.ee.platform.scheduler.aws.util.AwsScheduleNameUtils;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.ActionAfterCompletion;
import software.amazon.awssdk.services.scheduler.model.ConflictException;
import software.amazon.awssdk.services.scheduler.model.FlexibleTimeWindowMode;
import software.amazon.awssdk.services.scheduler.model.GetScheduleResponse;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;
import software.amazon.awssdk.services.scheduler.model.SchedulerException;
import software.amazon.awssdk.services.scheduler.model.Target;

/**
 * @version ee
 *
 * @author Marko Kriskovic
 */
public class AwsTriggerScheduler implements TriggerScheduler {

    private static final Logger log = LoggerFactory.getLogger(AwsTriggerScheduler.class);

    private static final String SCHEDULE_TRIGGER = "ScheduleTrigger";
    private static final String POLLING_TRIGGER = "PollingTrigger";
    private static final String ONE_TIME_TASK = "OneTimeTask";

    private final int pollingTriggerCheckPeriod;
    private final SchedulerClient schedulerClient;
    private final String sqsArn;
    private final String roleArn;

    @SuppressFBWarnings("EI")
    public AwsTriggerScheduler(
        ApplicationProperties.Cloud.Aws aws, ApplicationProperties.Coordinator.Trigger.Polling polling,
        SchedulerClient schedulerClient) {

        this.pollingTriggerCheckPeriod = polling.getCheckPeriod();
        this.schedulerClient = schedulerClient;

        String accountId = aws.getAccountId();

        this.sqsArn = "arn:aws:sqs:" + aws.getRegion() + ":" + accountId;
        this.roleArn = "arn:aws:iam::" + accountId + ":role/schedule-role";
    }

    @Override
    public void cancelDynamicWebhookTriggerRefresh(String workflowExecutionId) {
        try {
            deleteSchedule(DYNAMIC_WEBHOOK_TRIGGER_REFRESH, workflowExecutionId);
        } catch (RuntimeException exception) {
            log.warn(
                "Failed to delete dynamic webhook trigger refresh schedule for workflowExecutionId='{}'",
                workflowExecutionId, exception);
        }
    }

    @Override
    public void cancelScheduleTrigger(String workflowExecutionId) {
        deleteSchedule(SCHEDULE_TRIGGER, workflowExecutionId);
    }

    @Override
    public void cancelOneTimeTask(long jobId) {
        try {
            schedulerClient.deleteSchedule(request -> request.groupName(ONE_TIME_TASK)
                .name(getOneTimeTaskName(jobId)));
        } catch (ResourceNotFoundException e) {
            if (log.isDebugEnabled()) {
                log.debug("One-time task schedule already deleted: {}", jobId);
            }
        }
    }

    @Override
    public void cancelPollingTrigger(String workflowExecutionId) {
        deleteSchedule(POLLING_TRIGGER, workflowExecutionId);
    }

    @Override
    public void scheduleDynamicWebhookTriggerRefresh(
        Instant webhookExpirationDate, String componentName, int componentVersion,
        WorkflowExecutionId workflowExecutionId, Long connectionId) {

        String workflowExecutionIdString = workflowExecutionId.toString();
        String scheduleName = AwsScheduleNameUtils.getScheduleName(
            DYNAMIC_WEBHOOK_TRIGGER_REFRESH, workflowExecutionIdString);

        Target sqsTarget = Target.builder()
            .roleArn(roleArn)
            .arn(sqsArn + ":" + SCHEDULER_DYNAMIC_WEBHOOK_TRIGGER_REFRESH_QUEUE)
            .input(workflowExecutionIdString + AwsTriggerSchedulerConstants.SPLITTER + connectionId)
            .build();

        try {
            schedulerClient.createSchedule(request -> request.groupName(DYNAMIC_WEBHOOK_TRIGGER_REFRESH)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .startDate(webhookExpirationDate));
        } catch (ConflictException e) {
            schedulerClient.updateSchedule(request -> request.groupName(DYNAMIC_WEBHOOK_TRIGGER_REFRESH)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .startDate(webhookExpirationDate));
        }

        deleteLegacySchedule(DYNAMIC_WEBHOOK_TRIGGER_REFRESH, workflowExecutionIdString);
    }

    @Override
    public void schedulePollingTrigger(WorkflowExecutionId workflowExecutionId) {
        String workflowExecutionIdString = workflowExecutionId.toString();
        String scheduleName = AwsScheduleNameUtils.getScheduleName(POLLING_TRIGGER, workflowExecutionIdString);

        Target sqsTarget = Target.builder()
            .roleArn(roleArn)
            .arn(sqsArn + ":" + SCHEDULER_POLLING_TRIGGER_QUEUE)
            .input(workflowExecutionIdString)
            .build();

        try {
            schedulerClient.createSchedule(request -> request.groupName(POLLING_TRIGGER)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .startDate(Instant.now())
                .scheduleExpression("rate(%s minutes)".formatted(pollingTriggerCheckPeriod)));
        } catch (ConflictException e) {
            schedulerClient.updateSchedule(request -> request.groupName(POLLING_TRIGGER)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .startDate(Instant.now())
                .scheduleExpression("rate(%s minutes)".formatted(pollingTriggerCheckPeriod)));
        }

        deleteLegacySchedule(POLLING_TRIGGER, workflowExecutionIdString);
    }

    @Override
    public void scheduleOneTimeTask(Instant executeAt, Map<String, ?> output, long jobId) {
        cancelOneTimeTask(jobId);

        String jobIdString = String.valueOf(jobId);

        String input = AwsTriggerSchedulerConstants.ONE_TIME_TASK_MESSAGE_PREFIX + jobIdString;

        if (output != null && !output.isEmpty()) {
            input = input + AwsTriggerSchedulerConstants.SPLITTER + JsonUtils.write(output);
        }

        String finalInput = input;

        Target sqsTarget = Target.builder()
            .roleArn(roleArn)
            .arn(sqsArn + ":" + SCHEDULER_ONE_TIME_TASK_QUEUE)
            .input(finalInput)
            .build();

        schedulerClient.createSchedule(request -> request.clientToken(jobIdString + "_" + executeAt.toEpochMilli())
            .groupName(ONE_TIME_TASK)
            .name(getOneTimeTaskName(jobId))
            .actionAfterCompletion(ActionAfterCompletion.DELETE)
            .target(sqsTarget)
            .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
            .scheduleExpression(getAtExpression(executeAt))
            .scheduleExpressionTimezone("UTC"));
    }

    @Override
    public void scheduleScheduleTrigger(
        String pattern, String zoneId, Map<String, Object> output, WorkflowExecutionId workflowExecutionId) {

        String workflowExecutionIdString = workflowExecutionId.toString();
        String scheduleName = AwsScheduleNameUtils.getScheduleName(SCHEDULE_TRIGGER, workflowExecutionIdString);
        String cronExpression = "cron(" + pattern.substring(2) + ")";

        Target sqsTarget = Target.builder()
            .roleArn(roleArn)
            .arn(sqsArn + ":" + SCHEDULER_SCHEDULE_TRIGGER_QUEUE)
            .input(workflowExecutionIdString + AwsTriggerSchedulerConstants.SPLITTER + JsonUtils.write(output))
            .deadLetterConfig(builder -> builder.arn(sqsArn + ":" + SCHEDULER_SCHEDULE_TRIGGER_QUEUE)
                .build())
            .build();

        try {
            schedulerClient.createSchedule(request -> request.groupName(SCHEDULE_TRIGGER)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .scheduleExpressionTimezone(zoneId)
                .startDate(Instant.now())
                .scheduleExpression(cronExpression));
        } catch (ConflictException e) {
            schedulerClient.updateSchedule(request -> request.groupName(SCHEDULE_TRIGGER)
                .name(scheduleName)
                .target(sqsTarget)
                .flexibleTimeWindow(mode -> mode.mode(FlexibleTimeWindowMode.OFF))
                .scheduleExpressionTimezone(zoneId)
                .startDate(Instant.now())
                .scheduleExpression(cronExpression));
        }

        deleteLegacySchedule(SCHEDULE_TRIGGER, workflowExecutionIdString);
    }

    private void deleteSchedule(String groupName, String workflowExecutionId) {
        SchedulerException deleteFailure = null;

        try {
            schedulerClient.deleteSchedule(request -> request.groupName(groupName)
                .name(AwsScheduleNameUtils.getScheduleName(groupName, workflowExecutionId)));
        } catch (ResourceNotFoundException exception) {
            if (log.isDebugEnabled()) {
                log.debug("{} schedule already deleted: {}", groupName, workflowExecutionId);
            }
        } catch (SchedulerException exception) {
            deleteFailure = exception;
        }

        try {
            deleteLegacySchedule(groupName, workflowExecutionId);
        } catch (SchedulerException exception) {
            if (deleteFailure == null) {
                throw exception;
            }

            deleteFailure.addSuppressed(exception);
        }

        if (deleteFailure != null) {
            throw deleteFailure;
        }
    }

    private void deleteLegacySchedule(String groupName, String workflowExecutionId) {
        String legacyScheduleName = AwsScheduleNameUtils.getLegacyScheduleName(groupName, workflowExecutionId);

        try {
            GetScheduleResponse getScheduleResponse = schedulerClient.getSchedule(
                request -> request.groupName(groupName)
                    .name(legacyScheduleName));

            if (getScheduleResponse == null || getScheduleResponse.target() == null) {
                return;
            }

            Target target = getScheduleResponse.target();

            if (!isScheduleOfWorkflow(target.input(), workflowExecutionId)) {
                return;
            }

            schedulerClient.deleteSchedule(request -> request.groupName(groupName)
                .name(legacyScheduleName));
        } catch (ResourceNotFoundException exception) {
            if (log.isDebugEnabled()) {
                log.debug("No legacy {} schedule to delete for {}", groupName, workflowExecutionId);
            }
        } catch (SchedulerException exception) {
            log.error(
                "Failed to delete legacy {} schedule {} for workflowExecutionId='{}'", groupName, legacyScheduleName,
                workflowExecutionId, exception);

            throw exception;
        }
    }

    private static String getAtExpression(Instant executeAt) {
        Instant executeAtSecond = executeAt.truncatedTo(ChronoUnit.SECONDS);

        if (executeAtSecond.isBefore(executeAt)) {
            executeAtSecond = executeAtSecond.plusSeconds(1);
        }

        LocalDateTime executeAtDateTime = LocalDateTime.ofInstant(executeAtSecond, ZoneOffset.UTC);

        return "at(" + executeAtDateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + ")";
    }

    private static String getOneTimeTaskName(long jobId) {
        return ONE_TIME_TASK + "_resume_" + jobId;
    }

    private static boolean isScheduleOfWorkflow(String scheduleInput, String workflowExecutionId) {
        if (scheduleInput == null) {
            return false;
        }

        return scheduleInput.equals(workflowExecutionId) ||
            scheduleInput.startsWith(workflowExecutionId + AwsTriggerSchedulerConstants.SPLITTER);
    }
}
