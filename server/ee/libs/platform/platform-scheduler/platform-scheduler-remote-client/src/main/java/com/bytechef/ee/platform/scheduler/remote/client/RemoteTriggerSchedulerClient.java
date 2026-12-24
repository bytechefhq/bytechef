/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.remote.client;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteTriggerSchedulerClient implements TriggerScheduler {

    private static final String SCHEDULER_APP = "scheduler-app";
    private static final String TRIGGER_SCHEDULER = "/remote/trigger-scheduler";

    private final LoadBalancedRestClient loadBalancedRestClient;

    @SuppressFBWarnings("EI")
    public RemoteTriggerSchedulerClient(LoadBalancedRestClient loadBalancedRestClient) {
        this.loadBalancedRestClient = loadBalancedRestClient;
    }

    @Override
    public void cancelDynamicWebhookTriggerRefresh(String workflowExecutionId) {
        post("/cancel-dynamic-webhook-trigger-refresh", new WorkflowExecutionIdRequest(workflowExecutionId));
    }

    @Override
    public void cancelOneTimeTask(long jobId) {
        post("/cancel-one-time-task", new OneTimeTaskRequest(jobId));
    }

    @Override
    public void cancelPollingTrigger(String workflowExecutionId) {
        post("/cancel-polling-trigger", new WorkflowExecutionIdRequest(workflowExecutionId));
    }

    @Override
    public void cancelScheduleTrigger(String workflowExecutionId) {
        post("/cancel-schedule-trigger", new WorkflowExecutionIdRequest(workflowExecutionId));
    }

    @Override
    public void scheduleDynamicWebhookTriggerRefresh(
        Instant webhookExpirationDate, String componentName, int componentVersion,
        WorkflowExecutionId workflowExecutionId, Long connectionId) {

        post(
            "/schedule-dynamic-webhook-trigger-refresh",
            new DynamicWebhookRefreshTaskRequest(
                workflowExecutionId.toString(), webhookExpirationDate, componentName, componentVersion,
                connectionId));
    }

    @Override
    public void schedulePollingTrigger(WorkflowExecutionId workflowExecutionId) {
        post("/schedule-polling-trigger", new WorkflowExecutionIdRequest(workflowExecutionId.toString()));
    }

    @Override
    public void scheduleScheduleTrigger(
        String pattern, String zoneId, Map<String, Object> output, WorkflowExecutionId workflowExecutionId) {

        post(
            "/schedule-schedule-trigger",
            new TriggerWorkflowTaskRequest(workflowExecutionId.toString(), pattern, zoneId, output));
    }

    @Override
    public void scheduleOneTimeTask(Instant executeAt, Map<String, ?> output, long jobId) {
        post("/schedule-one-time-task-resume", new ResumeOneTimeTaskRequest(executeAt, jobId, output));
    }

    private void post(String path, Object request) {
        loadBalancedRestClient.post(
            uriBuilder -> uriBuilder
                .host(SCHEDULER_APP)
                .path(TRIGGER_SCHEDULER + path)
                .build(),
            request);
    }

    @SuppressFBWarnings("EI")
    private record DynamicWebhookRefreshTaskRequest(
        String workflowExecutionId, Instant webhookExpirationDate, String componentName, int componentVersion,
        @Nullable Long connectionId) {
    }

    private record OneTimeTaskRequest(long jobId) {
    }

    @SuppressFBWarnings("EI")
    private record ResumeOneTimeTaskRequest(Instant executeAt, long jobId, Map<String, ?> continueParameters) {
    }

    @SuppressFBWarnings("EI")
    private record TriggerWorkflowTaskRequest(
        String workflowExecutionId, String pattern, String zoneId, Map<String, Object> output) {
    }

    private record WorkflowExecutionIdRequest(String workflowExecutionId) {
    }
}
