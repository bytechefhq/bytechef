/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.remote.client;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteTriggerSchedulerClientTest {

    private static final String TRIGGER_SCHEDULER = "http://scheduler-app/remote/trigger-scheduler";

    private RemoteTriggerSchedulerClient remoteTriggerSchedulerClient;
    private MockRestServiceServer server;
    private WorkflowExecutionId workflowExecutionId;

    @BeforeEach
    void beforeEach() {
        TenantContext.setCurrentTenantId("public");

        RestClient.Builder builder = RestClient.builder()
            .baseUrl("http://scheduler-app");

        server = MockRestServiceServer.bindTo(builder)
            .build();
        remoteTriggerSchedulerClient = new RemoteTriggerSchedulerClient(new LoadBalancedRestClient(builder));
        workflowExecutionId = WorkflowExecutionId.of(PlatformType.AUTOMATION, 7L, "workflow-uuid", "trigger_1");
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testCancelDynamicWebhookTriggerRefreshPostsTheExecutionIdAsJson() {
        expectWorkflowExecutionIdRequest("/cancel-dynamic-webhook-trigger-refresh");

        remoteTriggerSchedulerClient.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());

        server.verify();
    }

    @Test
    void testCancelOneTimeTaskPostsTheJobId() {
        server.expect(requestTo(TRIGGER_SCHEDULER + "/cancel-one-time-task"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.jobId").value(5))
            .andRespond(withSuccess());

        remoteTriggerSchedulerClient.cancelOneTimeTask(5L);

        server.verify();
    }

    @Test
    void testCancelPollingTriggerPostsTheExecutionIdAsJson() {
        expectWorkflowExecutionIdRequest("/cancel-polling-trigger");

        remoteTriggerSchedulerClient.cancelPollingTrigger(workflowExecutionId.toString());

        server.verify();
    }

    @Test
    void testCancelScheduleTriggerPostsTheExecutionIdAsJson() {
        expectWorkflowExecutionIdRequest("/cancel-schedule-trigger");

        remoteTriggerSchedulerClient.cancelScheduleTrigger(workflowExecutionId.toString());

        server.verify();
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefreshSendsTheExecutionIdAsAString() {
        server.expect(requestTo(TRIGGER_SCHEDULER + "/schedule-dynamic-webhook-trigger-refresh"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.workflowExecutionId").value(workflowExecutionId.toString()))
            .andExpect(jsonPath("$.componentName").value("github"))
            .andExpect(jsonPath("$.componentVersion").value(1))
            .andExpect(jsonPath("$.connectionId").value(42))
            .andExpect(jsonPath("$.webhookExpirationDate").exists())
            .andRespond(withSuccess());

        remoteTriggerSchedulerClient.scheduleDynamicWebhookTriggerRefresh(
            Instant.parse("2026-12-24T10:00:00Z"), "github", 1, workflowExecutionId, 42L);

        server.verify();
    }

    @Test
    void testScheduleOneTimeTaskPostsToTheResumeRoute() {
        server.expect(requestTo(TRIGGER_SCHEDULER + "/schedule-one-time-task-resume"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.jobId").value(5))
            .andExpect(jsonPath("$.continueParameters.approved").value(true))
            .andExpect(jsonPath("$.executeAt").exists())
            .andRespond(withSuccess());

        remoteTriggerSchedulerClient.scheduleOneTimeTask(
            Instant.parse("2026-12-24T10:00:00Z"), Map.of("approved", true), 5L);

        server.verify();
    }

    @Test
    void testSchedulePollingTriggerPostsTheExecutionIdAsJson() {
        expectWorkflowExecutionIdRequest("/schedule-polling-trigger");

        remoteTriggerSchedulerClient.schedulePollingTrigger(workflowExecutionId);

        server.verify();
    }

    @Test
    void testScheduleScheduleTriggerSendsTheExecutionIdAsAString() {
        server.expect(requestTo(TRIGGER_SCHEDULER + "/schedule-schedule-trigger"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.workflowExecutionId").value(workflowExecutionId.toString()))
            .andExpect(jsonPath("$.pattern").value("0 0 * * * ?"))
            .andExpect(jsonPath("$.zoneId").value("UTC"))
            .andExpect(jsonPath("$.output.key").value("value"))
            .andRespond(withSuccess());

        remoteTriggerSchedulerClient.scheduleScheduleTrigger(
            "0 0 * * * ?", "UTC", Map.of("key", "value"), workflowExecutionId);

        server.verify();
    }

    private void expectWorkflowExecutionIdRequest(String path) {
        server.expect(requestTo(TRIGGER_SCHEDULER + path))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.workflowExecutionId").value(workflowExecutionId.toString()))
            .andRespond(withSuccess());
    }
}
