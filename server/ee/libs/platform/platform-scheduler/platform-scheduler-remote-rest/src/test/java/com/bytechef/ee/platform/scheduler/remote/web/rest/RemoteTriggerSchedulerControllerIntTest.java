/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.remote.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@WebMvcTest(RemoteTriggerSchedulerController.class)
@ContextConfiguration(classes = RemoteTriggerSchedulerControllerIntTest.TestConfiguration.class)
class RemoteTriggerSchedulerControllerIntTest {

    private static final String TRIGGER_SCHEDULER = "/remote/trigger-scheduler";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TriggerScheduler triggerScheduler;

    private WorkflowExecutionId workflowExecutionId;

    @BeforeEach
    void beforeEach() {
        workflowExecutionId = WorkflowExecutionId.of(PlatformType.AUTOMATION, 7L, "workflow-uuid", "trigger_1");
    }

    @Test
    void testCancelDynamicWebhookTriggerRefresh() throws Exception {
        postWorkflowExecutionId("/cancel-dynamic-webhook-trigger-refresh");

        verify(triggerScheduler).cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());
        verifyNoMoreInteractions(triggerScheduler);
    }

    @Test
    void testCancelOneTimeTask() throws Exception {
        perform("/cancel-one-time-task", "{\"jobId\":5}");

        verify(triggerScheduler).cancelOneTimeTask(5L);
        verifyNoMoreInteractions(triggerScheduler);
    }

    @Test
    void testCancelPollingTrigger() throws Exception {
        postWorkflowExecutionId("/cancel-polling-trigger");

        verify(triggerScheduler).cancelPollingTrigger(workflowExecutionId.toString());
        verifyNoMoreInteractions(triggerScheduler);
    }

    @Test
    void testCancelScheduleTrigger() throws Exception {
        postWorkflowExecutionId("/cancel-schedule-trigger");

        verify(triggerScheduler).cancelScheduleTrigger(workflowExecutionId.toString());
        verifyNoMoreInteractions(triggerScheduler);
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefresh() throws Exception {
        perform(
            "/schedule-dynamic-webhook-trigger-refresh",
            """
                {"workflowExecutionId":"WORKFLOW_EXECUTION_ID","webhookExpirationDate":"2026-12-24T10:00:00Z",
                "componentName":"github","componentVersion":1,"connectionId":42}"""
                .replace("WORKFLOW_EXECUTION_ID", workflowExecutionId.toString()));

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor = ArgumentCaptor.forClass(
            WorkflowExecutionId.class);

        verify(triggerScheduler).scheduleDynamicWebhookTriggerRefresh(
            eq(Instant.parse("2026-12-24T10:00:00Z")), eq("github"), eq(1), workflowExecutionIdCaptor.capture(),
            eq(42L));
        verifyNoMoreInteractions(triggerScheduler);

        assertThat(workflowExecutionIdCaptor.getValue()).hasToString(workflowExecutionId.toString());
    }

    @Test
    void testScheduleOneTimeTask() throws Exception {
        perform(
            "/schedule-one-time-task-resume",
            "{\"executeAt\":\"2026-12-24T10:00:00Z\",\"jobId\":5,\"continueParameters\":{\"approved\":true}}");

        verify(triggerScheduler).scheduleOneTimeTask(
            Instant.parse("2026-12-24T10:00:00Z"), Map.of("approved", true), 5L);
        verifyNoMoreInteractions(triggerScheduler);
    }

    @Test
    void testSchedulePollingTrigger() throws Exception {
        postWorkflowExecutionId("/schedule-polling-trigger");

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor = ArgumentCaptor.forClass(
            WorkflowExecutionId.class);

        verify(triggerScheduler).schedulePollingTrigger(workflowExecutionIdCaptor.capture());
        verifyNoMoreInteractions(triggerScheduler);

        assertThat(workflowExecutionIdCaptor.getValue()).hasToString(workflowExecutionId.toString());
    }

    @Test
    void testScheduleScheduleTrigger() throws Exception {
        perform(
            "/schedule-schedule-trigger",
            """
                {"workflowExecutionId":"WORKFLOW_EXECUTION_ID","pattern":"0 0 * * * ?","zoneId":"UTC",
                "output":{"key":"value"}}"""
                .replace("WORKFLOW_EXECUTION_ID", workflowExecutionId.toString()));

        ArgumentCaptor<WorkflowExecutionId> workflowExecutionIdCaptor = ArgumentCaptor.forClass(
            WorkflowExecutionId.class);

        verify(triggerScheduler).scheduleScheduleTrigger(
            eq("0 0 * * * ?"), eq("UTC"), eq(Map.of("key", "value")), workflowExecutionIdCaptor.capture());
        verifyNoMoreInteractions(triggerScheduler);

        assertThat(workflowExecutionIdCaptor.getValue()).hasToString(workflowExecutionId.toString());
    }

    private void perform(String path, String content) throws Exception {
        mockMvc.perform(
            post(TRIGGER_SCHEDULER + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(content))
            .andExpect(status().isOk());
    }

    private void postWorkflowExecutionId(String path) throws Exception {
        perform(path, "{\"workflowExecutionId\":\"" + workflowExecutionId + "\"}");
    }

    @Configuration
    @Import(RemoteTriggerSchedulerController.class)
    static class TestConfiguration {
    }
}
