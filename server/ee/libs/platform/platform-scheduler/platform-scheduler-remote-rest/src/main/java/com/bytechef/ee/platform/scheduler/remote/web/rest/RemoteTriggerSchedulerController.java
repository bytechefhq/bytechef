/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.remote.web.rest;

import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("/remote/trigger-scheduler")
public class RemoteTriggerSchedulerController {

    private final TriggerScheduler triggerScheduler;

    public RemoteTriggerSchedulerController(TriggerScheduler triggerScheduler) {
        this.triggerScheduler = triggerScheduler;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/cancel-dynamic-webhook-trigger-refresh",
        consumes = {
            "application/json"
        })
    void cancelDynamicWebhookRefreshTask(@Valid @RequestBody WorkflowExecutionIdRequest workflowExecutionIdRequest) {
        triggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionIdRequest.workflowExecutionId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/cancel-one-time-task",
        consumes = {
            "application/json"
        })
    void cancelOneTimeTask(@Valid @RequestBody OneTimeTaskRequest oneTimeTaskRequest) {
        triggerScheduler.cancelOneTimeTask(oneTimeTaskRequest.jobId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/cancel-polling-trigger",
        consumes = {
            "application/json"
        })
    void cancelPollTask(@Valid @RequestBody WorkflowExecutionIdRequest workflowExecutionIdRequest) {
        triggerScheduler.cancelPollingTrigger(workflowExecutionIdRequest.workflowExecutionId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/cancel-schedule-trigger",
        consumes = {
            "application/json"
        })
    void cancelTriggerWorkflowTask(@Valid @RequestBody WorkflowExecutionIdRequest workflowExecutionIdRequest) {
        triggerScheduler.cancelScheduleTrigger(workflowExecutionIdRequest.workflowExecutionId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/schedule-dynamic-webhook-trigger-refresh",
        consumes = {
            "application/json"
        })
    void scheduleDynamicWebhookRefreshTask(
        @Valid @RequestBody DynamicWebhookRefreshTaskRequest dynamicWebhookRefreshTaskRequest) {

        triggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            dynamicWebhookRefreshTaskRequest.webhookExpirationDate, dynamicWebhookRefreshTaskRequest.componentName,
            dynamicWebhookRefreshTaskRequest.componentVersion,
            WorkflowExecutionId.parse(dynamicWebhookRefreshTaskRequest.workflowExecutionId),
            dynamicWebhookRefreshTaskRequest.connectionId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/schedule-one-time-task-resume",
        consumes = {
            "application/json"
        })
    void scheduleOneTimeTask(@Valid @RequestBody ResumeOneTimeTaskRequest resumeOneTimeTaskRequest) {
        triggerScheduler.scheduleOneTimeTask(
            resumeOneTimeTaskRequest.executeAt, resumeOneTimeTaskRequest.continueParameters,
            resumeOneTimeTaskRequest.jobId);
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/schedule-polling-trigger",
        consumes = {
            "application/json"
        })
    void schedulePollTask(@Valid @RequestBody WorkflowExecutionIdRequest workflowExecutionIdRequest) {
        triggerScheduler
            .schedulePollingTrigger(WorkflowExecutionId.parse(workflowExecutionIdRequest.workflowExecutionId));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/schedule-schedule-trigger",
        consumes = {
            "application/json"
        })
    void scheduleTriggerWorkflowTask(@Valid @RequestBody TriggerWorkflowTaskRequest triggerWorkflowTaskRequest) {
        triggerScheduler.scheduleScheduleTrigger(
            triggerWorkflowTaskRequest.pattern, triggerWorkflowTaskRequest.zoneId, triggerWorkflowTaskRequest.output,
            WorkflowExecutionId.parse(triggerWorkflowTaskRequest.workflowExecutionId));
    }

    @SuppressFBWarnings("EI")
    private record DynamicWebhookRefreshTaskRequest(
        Instant webhookExpirationDate, String componentName, int componentVersion, String workflowExecutionId,
        @Nullable Long connectionId) {
    }

    private record OneTimeTaskRequest(long jobId) {
    }

    @SuppressFBWarnings("EI")
    private record ResumeOneTimeTaskRequest(Instant executeAt, long jobId, Map<String, Object> continueParameters) {
    }

    @SuppressFBWarnings("EI")
    private record TriggerWorkflowTaskRequest(
        String pattern, String zoneId, Map<String, Object> output, String workflowExecutionId) {
    }

    private record WorkflowExecutionIdRequest(String workflowExecutionId) {
    }
}
