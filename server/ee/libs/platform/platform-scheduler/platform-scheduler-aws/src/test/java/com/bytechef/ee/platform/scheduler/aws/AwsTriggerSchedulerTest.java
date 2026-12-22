/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.aws;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.tenant.TenantContext;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.ActionAfterCompletion;
import software.amazon.awssdk.services.scheduler.model.ConflictException;
import software.amazon.awssdk.services.scheduler.model.CreateScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.CreateScheduleResponse;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.DeleteScheduleResponse;
import software.amazon.awssdk.services.scheduler.model.GetScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.GetScheduleResponse;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;
import software.amazon.awssdk.services.scheduler.model.Target;
import software.amazon.awssdk.services.scheduler.model.ThrottlingException;
import software.amazon.awssdk.services.scheduler.model.UpdateScheduleRequest;
import software.amazon.awssdk.services.scheduler.model.UpdateScheduleResponse;

/**
 * Unit tests for the AwsTriggerScheduler class that ensure all scheduling and cancellation methods interacting with AWS
 * SchedulerClient function as expected. This test class verifies the behavior of scheduled triggers, polling triggers,
 * one-time tasks, dynamic webhook trigger refresh functionalities, and their respective cancellation flows.
 *
 * The implemented tests mock the AWS SchedulerClient interactions and validate that the request-building process is
 * correct, following the expected setups for AWS scheduling resources.
 *
 * Key functionalities covered include: - Scheduling and cancellation of various types of triggers (schedule, polling,
 * dynamic webhook). - Construction and validation of AWS-specific properties (such as ARNs, schedule expressions). -
 * Handling of input/output transformations involving JSON utilities. - Ensuring robust exception handling within the
 * tested methods.
 *
 * This test class also verifies the correct application of account and region-specific settings during instantiation of
 * the AwsTriggerScheduler.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class AwsTriggerSchedulerTest {

    private static final String TEST_ACCOUNT_ID = "123456789012";
    private static final String TEST_REGION = "us-east-1";
    private static final String FIRST_WORKFLOW_UUID = "11111111-1111-1111-1111-111111111111";
    private static final String LEGACY_SCHEDULE_TRIGGER_NAME = "ScheduleTriggercHVibGljOjA6MTA1";
    private static final String SCHEDULE_TRIGGER_NAME = "ScheduleTrigger_b96fbed6d55703fdcfd8221ad900322c";
    private static final String SECOND_WORKFLOW_UUID = "22222222-2222-2222-2222-222222222222";

    private SchedulerClient mockSchedulerClient;
    private AwsTriggerScheduler awsTriggerScheduler;
    private MockedStatic<JsonUtils> jsonUtilsMock;

    @BeforeEach
    void beforeEach() {
        jsonUtilsMock = mockStatic(JsonUtils.class);

        jsonUtilsMock.when(() -> JsonUtils.write(any()))
            .thenReturn("{\"mocked\":\"json\"}");

        ApplicationProperties.Cloud.Aws awsProperties = new ApplicationProperties.Cloud.Aws();

        awsProperties.setAccountId(TEST_ACCOUNT_ID);
        awsProperties.setRegion(TEST_REGION);

        ApplicationProperties.Coordinator.Trigger.Polling polling =
            new ApplicationProperties.Coordinator.Trigger.Polling();

        polling.setCheckPeriod(5);

        mockSchedulerClient = mock(SchedulerClient.class);

        awsTriggerScheduler = new AwsTriggerScheduler(awsProperties, polling, mockSchedulerClient);

        when(mockSchedulerClient.createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any()))
            .thenReturn(CreateScheduleResponse.builder()
                .build());
        when(mockSchedulerClient.deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any()))
            .thenReturn(DeleteScheduleResponse.builder()
                .build());
        when(mockSchedulerClient.updateSchedule(ArgumentMatchers.<Consumer<UpdateScheduleRequest.Builder>>any()))
            .thenReturn(UpdateScheduleResponse.builder()
                .build());
        when(mockSchedulerClient.getSchedule(ArgumentMatchers.<Consumer<GetScheduleRequest.Builder>>any()))
            .thenThrow(ResourceNotFoundException.builder()
                .message("Schedule not found")
                .build());
    }

    @AfterEach
    void tearDown() {
        if (jsonUtilsMock != null) {
            jsonUtilsMock.close();
        }
    }

    @Test
    void testScheduleScheduleTrigger() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 123L, "test-workflow", "test-trigger");
        String pattern = "0 0 12 * * ?"; // Daily at noon
        String zoneId = "UTC";
        Map<String, Object> output = Map.of("key", "value");

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.scheduleScheduleTrigger(
            pattern, zoneId, output, workflowExecutionId));

        // Then
        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).createSchedule(captor.capture());

        // Verify the request was built correctly
        CreateScheduleRequest.Builder builder = CreateScheduleRequest.builder();
        captor.getValue()
            .accept(builder);
        CreateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("ScheduleTrigger", request.groupName());
        assertEquals("cron(0 12 * * ?)", request.scheduleExpression());
        assertEquals(zoneId, request.scheduleExpressionTimezone());
    }

    @Test
    void testSchedulePollingTrigger() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 456L, "test-polling-workflow", "test-trigger");

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.schedulePollingTrigger(workflowExecutionId));

        // Then
        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).createSchedule(captor.capture());

        // Verify the request was built correctly
        CreateScheduleRequest.Builder builder = CreateScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        CreateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("PollingTrigger", request.groupName());
        assertEquals("rate(5 minutes)", request.scheduleExpression());
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefresh() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 101L, "test-webhook-workflow", "test-trigger");
        Instant webhookExpirationDate = LocalDateTime.now()
            .plusHours(1)
            .toInstant(ZoneOffset.UTC);
        String componentName = "testComponent";
        int componentVersion = 1;
        Long connectionId = 456L;

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            webhookExpirationDate, componentName, componentVersion, workflowExecutionId, connectionId));

        // Then
        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).createSchedule(captor.capture());

        // Verify the request was built correctly
        CreateScheduleRequest.Builder builder = CreateScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        CreateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("DynamicWebhookTriggerRefresh", request.groupName());
        assertNotNull(request.target());
        assertNotNull(request.target()
            .arn());
    }

    @Test
    void testCancelScheduleTrigger() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 202L, "test-cancel-workflow", "test-trigger");

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString()));

        // Then
        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).deleteSchedule(captor.capture());

        // Verify the request was built correctly
        DeleteScheduleRequest.Builder builder = DeleteScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        DeleteScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("ScheduleTrigger", request.groupName());
    }

    @Test
    void testCancelOneTimeTask() {
        assertDoesNotThrow(() -> awsTriggerScheduler.cancelOneTimeTask(404L));

        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).deleteSchedule(captor.capture());

        DeleteScheduleRequest.Builder builder = DeleteScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        DeleteScheduleRequest request = builder.build();

        assertEquals("OneTimeTask", request.groupName());
        assertEquals("OneTimeTask_resume_404", request.name());
    }

    @Test
    void testScheduleOneTimeTaskReplacesAnyEarlierScheduleOfTheJobAndIsCancelledByTheSameName() {
        Instant executeAt = Instant.parse("2026-10-03T12:00:00Z");

        awsTriggerScheduler.scheduleOneTimeTask(executeAt, Map.of("jobResumeId", "abc"), 404L);
        awsTriggerScheduler.cancelOneTimeTask(404L);

        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> createCaptor =
            ArgumentCaptor.captor();
        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> deleteCaptor =
            ArgumentCaptor.captor();

        InOrder inOrder = inOrder(mockSchedulerClient);

        inOrder.verify(mockSchedulerClient)
            .deleteSchedule(deleteCaptor.capture());
        inOrder.verify(mockSchedulerClient)
            .createSchedule(createCaptor.capture());
        inOrder.verify(mockSchedulerClient)
            .deleteSchedule(deleteCaptor.capture());

        CreateScheduleRequest.Builder createBuilder = CreateScheduleRequest.builder();

        createCaptor.getValue()
            .accept(createBuilder);

        CreateScheduleRequest createRequest = createBuilder.build();

        assertEquals(ActionAfterCompletion.DELETE, createRequest.actionAfterCompletion());
        assertEquals("at(2026-10-03T12:00:00)", createRequest.scheduleExpression());
        assertEquals("UTC", createRequest.scheduleExpressionTimezone());
        assertEquals("404_" + executeAt.toEpochMilli(), createRequest.clientToken());

        for (Consumer<DeleteScheduleRequest.Builder> deleteRequestConsumer : deleteCaptor.getAllValues()) {
            DeleteScheduleRequest.Builder deleteBuilder = DeleteScheduleRequest.builder();

            deleteRequestConsumer.accept(deleteBuilder);

            DeleteScheduleRequest deleteRequest = deleteBuilder.build();

            assertEquals(createRequest.groupName(), deleteRequest.groupName());
            assertEquals(createRequest.name(), deleteRequest.name());
        }
    }

    @Test
    void testScheduleOneTimeTaskKeepsTheTasksOfTwoTenantsWithTheSameJobIdApart() {
        Instant executeAt = Instant.parse("2026-10-03T12:00:00Z");

        TenantContext.runWithTenantId(
            "000001", () -> awsTriggerScheduler.scheduleOneTimeTask(executeAt, Map.of(), 404L));
        TenantContext.runWithTenantId(
            "000002", () -> awsTriggerScheduler.scheduleOneTimeTask(executeAt, Map.of(), 404L));

        List<CreateScheduleRequest> createScheduleRequests = captureCreateScheduleRequests(2);

        CreateScheduleRequest firstCreateScheduleRequest = createScheduleRequests.getFirst();
        CreateScheduleRequest secondCreateScheduleRequest = createScheduleRequests.getLast();

        assertEquals("OneTimeTask_resume_000001_404", firstCreateScheduleRequest.name());
        assertEquals("OneTimeTask_resume_000002_404", secondCreateScheduleRequest.name());
        assertEquals("000001_404_" + executeAt.toEpochMilli(), firstCreateScheduleRequest.clientToken());

        jsonUtilsMock.verify(() -> JsonUtils.write(Map.of("tenantId", "000001")));
        jsonUtilsMock.verify(() -> JsonUtils.write(Map.of("tenantId", "000002")));
    }

    @Test
    void testCancelOneTimeTaskDeletesTheTenantsOwnLegacyTask() {
        JobResumeId jobResumeId = JobResumeId.of("000001", 404L);

        stubLegacySchedule("resume:404_;_{}");
        jsonUtilsMock.when(() -> JsonUtils.readMap("{}", Object.class))
            .thenReturn(Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, jobResumeId.toString()));

        TenantContext.runWithTenantId("000001", () -> awsTriggerScheduler.cancelOneTimeTask(404L));

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(2);

        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();
        DeleteScheduleRequest legacyDeleteScheduleRequest = deleteScheduleRequests.getLast();

        assertEquals("OneTimeTask_resume_000001_404", deleteScheduleRequest.name());
        assertEquals("OneTimeTask_resume_404", legacyDeleteScheduleRequest.name());
    }

    @Test
    void testCancelOneTimeTaskKeepsTheLegacyTaskOfAnotherTenant() {
        JobResumeId jobResumeId = JobResumeId.of("000002", 404L);

        stubLegacySchedule("resume:404_;_{}");
        jsonUtilsMock.when(() -> JsonUtils.readMap("{}", Object.class))
            .thenReturn(Map.of(JobResumeId.TIMEOUT_TASK_PARAMETER, jobResumeId.toString()));

        TenantContext.runWithTenantId("000001", () -> awsTriggerScheduler.cancelOneTimeTask(404L));

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(1);

        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();

        assertEquals("OneTimeTask_resume_000001_404", deleteScheduleRequest.name());
    }

    @Test
    void testScheduleOneTimeTaskRoundsAFractionalExpiryUpToTheNextSecond() {
        awsTriggerScheduler.scheduleOneTimeTask(
            Instant.parse("2026-10-03T12:00:00.001Z"), Map.of("jobResumeId", "abc"), 404L);

        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> createCaptor =
            ArgumentCaptor.captor();

        verify(mockSchedulerClient).createSchedule(createCaptor.capture());

        CreateScheduleRequest.Builder createBuilder = CreateScheduleRequest.builder();

        createCaptor.getValue()
            .accept(createBuilder);

        assertEquals("at(2026-10-03T12:00:01)", createBuilder.build()
            .scheduleExpression());
    }

    @Test
    void testCancelOneTimeTaskIgnoresAnAlreadyDeletedSchedule() {
        when(mockSchedulerClient.deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any()))
            .thenThrow(ResourceNotFoundException.builder()
                .message("Schedule not found")
                .build());

        assertDoesNotThrow(() -> awsTriggerScheduler.cancelOneTimeTask(404L));
    }

    @Test
    void testCancelPollingTrigger() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 303L, "test-cancel-polling-workflow", "test-trigger");

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.cancelPollingTrigger(workflowExecutionId.toString()));

        // Then
        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).deleteSchedule(captor.capture());

        // Verify the request was built correctly
        DeleteScheduleRequest.Builder builder = DeleteScheduleRequest.builder();
        captor.getValue()
            .accept(builder);
        DeleteScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("PollingTrigger", request.groupName());
    }

    @Test
    void testCancelDynamicWebhookTriggerRefresh() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 404L, "test-cancel-webhook-workflow", "test-trigger");

        // When & Then - should not throw exception (exceptions are caught and logged)
        assertDoesNotThrow(
            () -> awsTriggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString()));

        // Then
        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).deleteSchedule(captor.capture());

        // Verify the request was built correctly
        DeleteScheduleRequest.Builder builder = DeleteScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        DeleteScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("DynamicWebhookTriggerRefresh", request.groupName());
    }

    @Test
    void testScheduleScheduleTriggerUpdatesOnConflict() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 123L, "test-workflow", "test-trigger");
        String pattern = "0 0 12 * * ?";
        String zoneId = "UTC";
        Map<String, Object> output = Map.of("key", "value");

        when(mockSchedulerClient.createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any()))
            .thenThrow(ConflictException.builder()
                .message("Schedule already exists")
                .build());

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.scheduleScheduleTrigger(
            pattern, zoneId, output, workflowExecutionId));

        // Then
        ArgumentCaptor<Consumer<UpdateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).updateSchedule(captor.capture());

        UpdateScheduleRequest.Builder builder = UpdateScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        UpdateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("ScheduleTrigger", request.groupName());
        assertEquals("cron(0 12 * * ?)", request.scheduleExpression());
        assertEquals(zoneId, request.scheduleExpressionTimezone());
    }

    @Test
    void testSchedulePollingTriggerUpdatesOnConflict() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 456L, "test-polling-workflow", "test-trigger");

        when(mockSchedulerClient.createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any()))
            .thenThrow(ConflictException.builder()
                .message("Schedule already exists")
                .build());

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.schedulePollingTrigger(workflowExecutionId));

        // Then
        ArgumentCaptor<Consumer<UpdateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).updateSchedule(captor.capture());

        UpdateScheduleRequest.Builder builder = UpdateScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        UpdateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("PollingTrigger", request.groupName());
        assertEquals("rate(5 minutes)", request.scheduleExpression());
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefreshUpdatesOnConflict() {
        // Given
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 101L, "test-webhook-workflow", "test-trigger");
        Instant webhookExpirationDate = LocalDateTime.now()
            .plusHours(1)
            .toInstant(ZoneOffset.UTC);
        String componentName = "testComponent";
        int componentVersion = 1;
        Long connectionId = 456L;

        when(mockSchedulerClient.createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any()))
            .thenThrow(ConflictException.builder()
                .message("Schedule already exists")
                .build());

        // When
        assertDoesNotThrow(() -> awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            webhookExpirationDate, componentName, componentVersion, workflowExecutionId, connectionId));

        // Then
        ArgumentCaptor<Consumer<UpdateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).updateSchedule(captor.capture());

        UpdateScheduleRequest.Builder builder = UpdateScheduleRequest.builder();

        captor.getValue()
            .accept(builder);

        UpdateScheduleRequest request = builder.build();

        assertNotNull(request);
        assertEquals("DynamicWebhookTriggerRefresh", request.groupName());
        assertNotNull(request.target());
        assertNotNull(request.target()
            .arn());
    }

    @Test
    void testConstructorSetsCorrectArns() {
        // Given
        ApplicationProperties.Cloud.Aws testAws = new ApplicationProperties.Cloud.Aws();

        testAws.setAccountId("999888777666");
        testAws.setRegion("eu-west-1");

        // Create Trigger Polling properties
        ApplicationProperties.Coordinator.Trigger.Polling polling =
            new ApplicationProperties.Coordinator.Trigger.Polling();

        // When
        AwsTriggerScheduler scheduler = new AwsTriggerScheduler(testAws, polling, mockSchedulerClient);

        // Then - verify constructor doesn't throw and object is created
        assertNotNull(scheduler);

        // Test that the ARNs are constructed correctly by triggering a schedule operation
        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 123L, "test-workflow", "test-trigger");

        assertDoesNotThrow(() -> scheduler.schedulePollingTrigger(workflowExecutionId));

        // Verify the scheduler client was called
        verify(mockSchedulerClient).createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any());
    }

    @Test
    void testScheduleTriggersOfWorkflowsInOneDeploymentGetDifferentValidNames() {
        WorkflowExecutionId firstWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1050L, FIRST_WORKFLOW_UUID, "trigger_1");
        WorkflowExecutionId secondWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1051L, SECOND_WORKFLOW_UUID, "trigger_1");

        awsTriggerScheduler.scheduleScheduleTrigger("0 */5 * ? * *", "UTC", Map.of(), firstWorkflowExecutionId);
        awsTriggerScheduler.scheduleScheduleTrigger("0 */5 * ? * *", "UTC", Map.of(), secondWorkflowExecutionId);

        List<CreateScheduleRequest> createScheduleRequests = captureCreateScheduleRequests(2);

        CreateScheduleRequest firstCreateScheduleRequest = createScheduleRequests.get(0);
        CreateScheduleRequest secondCreateScheduleRequest = createScheduleRequests.get(1);

        String firstName = firstCreateScheduleRequest.name();
        String secondName = secondCreateScheduleRequest.name();

        assertNotEquals(firstName, secondName);
        assertTrue(firstName.matches("ScheduleTrigger_[0-9a-f]{32}"), firstName);
        assertTrue(secondName.matches("ScheduleTrigger_[0-9a-f]{32}"), secondName);
    }

    @Test
    void testPollingAndWebhookRefreshNamesAreUniquePerWorkflowAndFitTheAwsLimit() {
        WorkflowExecutionId firstWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1050L, FIRST_WORKFLOW_UUID, "trigger_1");
        WorkflowExecutionId secondWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1050L, SECOND_WORKFLOW_UUID, "trigger_1");

        awsTriggerScheduler.schedulePollingTrigger(firstWorkflowExecutionId);
        awsTriggerScheduler.schedulePollingTrigger(secondWorkflowExecutionId);
        awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            Instant.now(), "component", 1, firstWorkflowExecutionId, 1L);
        awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            Instant.now(), "component", 1, secondWorkflowExecutionId, 1L);

        List<CreateScheduleRequest> createScheduleRequests = captureCreateScheduleRequests(4);

        List<String> names = createScheduleRequests.stream()
            .map(CreateScheduleRequest::name)
            .toList();

        assertNotEquals(names.get(0), names.get(1));
        assertNotEquals(names.get(2), names.get(3));

        for (CreateScheduleRequest createScheduleRequest : createScheduleRequests) {
            String name = createScheduleRequest.name();

            assertTrue(name.length() <= 64, name);
            assertTrue(name.matches("[0-9a-zA-Z-_.]+"), name);
            assertNull(createScheduleRequest.clientToken());
        }
    }

    @Test
    void testCancelScheduleTriggerDeletesTheScheduleCreatedForTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        awsTriggerScheduler.scheduleScheduleTrigger("0 */5 * ? * *", "UTC", Map.of(), workflowExecutionId);
        awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString());

        assertCancelDeletesTheCreatedSchedule();
    }

    @Test
    void testCancelPollingTriggerDeletesTheScheduleCreatedForTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        awsTriggerScheduler.schedulePollingTrigger(workflowExecutionId);
        awsTriggerScheduler.cancelPollingTrigger(workflowExecutionId.toString());

        assertCancelDeletesTheCreatedSchedule();
    }

    @Test
    void testCancelDynamicWebhookTriggerRefreshDeletesTheScheduleCreatedForTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            Instant.now(), "component", 1, workflowExecutionId, 1L);
        awsTriggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());

        assertCancelDeletesTheCreatedSchedule();
    }

    @Test
    void testCancelScheduleTriggerIgnoresAnAlreadyDeletedSchedule() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        when(mockSchedulerClient.deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any()))
            .thenThrow(ResourceNotFoundException.builder()
                .message("Schedule not found")
                .build());

        assertDoesNotThrow(() -> awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString()));
    }

    @Test
    void testScheduleMethodsCreateTheScheduleWhenNoLegacyScheduleExists() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        awsTriggerScheduler.scheduleScheduleTrigger("0 */5 * ? * *", "UTC", Map.of(), workflowExecutionId);
        awsTriggerScheduler.schedulePollingTrigger(workflowExecutionId);
        awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            Instant.now(), "component", 1, workflowExecutionId, 1L);

        captureCreateScheduleRequests(3);

        verify(mockSchedulerClient, never())
            .deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any());
    }

    @Test
    void testCancelScheduleTriggerDeletesLegacyScheduleTargetingTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId + "_;_{}");

        awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString());

        GetScheduleRequest getScheduleRequest = captureGetScheduleRequest();

        assertEquals("ScheduleTrigger", getScheduleRequest.groupName());
        assertEquals(LEGACY_SCHEDULE_TRIGGER_NAME, getScheduleRequest.name());

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(2);

        DeleteScheduleRequest scheduleDeleteScheduleRequest = deleteScheduleRequests.get(0);
        DeleteScheduleRequest legacyDeleteScheduleRequest = deleteScheduleRequests.get(1);

        assertEquals(SCHEDULE_TRIGGER_NAME, scheduleDeleteScheduleRequest.name());
        assertEquals(LEGACY_SCHEDULE_TRIGGER_NAME, legacyDeleteScheduleRequest.name());
    }

    @Test
    void testCancelScheduleTriggerKeepsLegacyScheduleOfAnotherWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();
        WorkflowExecutionId otherWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 1050L, SECOND_WORKFLOW_UUID, "trigger_1");

        stubLegacySchedule(otherWorkflowExecutionId + "_;_{}");

        awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString());

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(1);

        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();

        assertEquals(SCHEDULE_TRIGGER_NAME, deleteScheduleRequest.name());
    }

    @Test
    void testCancelScheduleTriggerKeepsLegacyScheduleOfAWorkflowWhoseIdStartsWithThisId() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId + "MA_;_{}");

        awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString());

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(1);

        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();

        assertEquals(SCHEDULE_TRIGGER_NAME, deleteScheduleRequest.name());
    }

    @Test
    void testScheduleScheduleTriggerRemovesLegacyScheduleAfterCreatingTheNewOne() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId + "_;_{}");

        awsTriggerScheduler.scheduleScheduleTrigger("0 */5 * ? * *", "UTC", Map.of(), workflowExecutionId);

        assertLegacyScheduleRemovedAfterCreate(SCHEDULE_TRIGGER_NAME, LEGACY_SCHEDULE_TRIGGER_NAME);
    }

    @Test
    void testSchedulePollingTriggerRemovesLegacyPollingScheduleOfTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId.toString());

        awsTriggerScheduler.schedulePollingTrigger(workflowExecutionId);

        assertLegacyScheduleRemovedAfterCreate(
            "PollingTrigger_b96fbed6d55703fdcfd8221ad900322c", "PollingTriggercHVibGljOjA6MTA1");
    }

    @Test
    void testScheduleDynamicWebhookTriggerRefreshRemovesLegacyRefreshScheduleOfTheSameWorkflow() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId + "_;_1");

        awsTriggerScheduler.scheduleDynamicWebhookTriggerRefresh(
            Instant.now(), "component", 1, workflowExecutionId, 1L);

        assertLegacyScheduleRemovedAfterCreate(
            "DynamicWebhookTriggerRefresh_b96fbed6d55703fdcfd8221ad900322c",
            "DynamicWebhookTriggerRefreshcHVibGljOjA6MTA1");
    }

    @Test
    void testScheduleScheduleTriggerFailsWhenTheLegacyScheduleCannotBeRead() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        doThrow(ThrottlingException.builder()
            .message("Rate exceeded")
            .build())
                .when(mockSchedulerClient)
                .getSchedule(ArgumentMatchers.<Consumer<GetScheduleRequest.Builder>>any());

        assertThrows(
            ThrottlingException.class,
            () -> awsTriggerScheduler.scheduleScheduleTrigger(
                "0 */5 * ? * *", "UTC", Map.of(), workflowExecutionId));

        captureCreateScheduleRequests(1);
    }

    @Test
    void testCancelScheduleTriggerStillDeletesLegacyScheduleWhenTheNewDeleteFails() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        stubLegacySchedule(workflowExecutionId + "_;_{}");

        when(mockSchedulerClient.deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any()))
            .thenThrow(ThrottlingException.builder()
                .message("Rate exceeded")
                .build())
            .thenReturn(DeleteScheduleResponse.builder()
                .build());

        assertThrows(
            ThrottlingException.class,
            () -> awsTriggerScheduler.cancelScheduleTrigger(workflowExecutionId.toString()));

        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(2);

        DeleteScheduleRequest legacyDeleteScheduleRequest = deleteScheduleRequests.get(1);

        assertEquals(LEGACY_SCHEDULE_TRIGGER_NAME, legacyDeleteScheduleRequest.name());
    }

    @Test
    void testCancelDynamicWebhookTriggerRefreshDoesNotThrowWhenTheDeleteFails() {
        WorkflowExecutionId workflowExecutionId = getWorkflowExecutionId();

        when(mockSchedulerClient.deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any()))
            .thenThrow(ThrottlingException.builder()
                .message("Rate exceeded")
                .build());

        assertDoesNotThrow(
            () -> awsTriggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString()));
    }

    private void assertCancelDeletesTheCreatedSchedule() {
        List<CreateScheduleRequest> createScheduleRequests = captureCreateScheduleRequests(1);
        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(1);

        CreateScheduleRequest createScheduleRequest = createScheduleRequests.getFirst();
        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();

        assertEquals(createScheduleRequest.groupName(), deleteScheduleRequest.groupName());
        assertEquals(createScheduleRequest.name(), deleteScheduleRequest.name());
    }

    private void assertLegacyScheduleRemovedAfterCreate(String scheduleName, String legacyScheduleName) {
        InOrder inOrder = inOrder(mockSchedulerClient);

        inOrder.verify(mockSchedulerClient)
            .createSchedule(ArgumentMatchers.<Consumer<CreateScheduleRequest.Builder>>any());
        inOrder.verify(mockSchedulerClient)
            .deleteSchedule(ArgumentMatchers.<Consumer<DeleteScheduleRequest.Builder>>any());

        List<CreateScheduleRequest> createScheduleRequests = captureCreateScheduleRequests(1);
        List<DeleteScheduleRequest> deleteScheduleRequests = captureDeleteScheduleRequests(1);

        CreateScheduleRequest createScheduleRequest = createScheduleRequests.getFirst();
        DeleteScheduleRequest deleteScheduleRequest = deleteScheduleRequests.getFirst();

        assertEquals(scheduleName, createScheduleRequest.name());
        assertEquals(legacyScheduleName, deleteScheduleRequest.name());
    }

    private List<CreateScheduleRequest> captureCreateScheduleRequests(int count) {
        ArgumentCaptor<Consumer<CreateScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient, times(count)).createSchedule(captor.capture());

        return captor.getAllValues()
            .stream()
            .map(consumer -> {
                CreateScheduleRequest.Builder builder = CreateScheduleRequest.builder();

                consumer.accept(builder);

                return builder.build();
            })
            .toList();
    }

    private List<DeleteScheduleRequest> captureDeleteScheduleRequests(int count) {
        ArgumentCaptor<Consumer<DeleteScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient, times(count)).deleteSchedule(captor.capture());

        return captor.getAllValues()
            .stream()
            .map(consumer -> {
                DeleteScheduleRequest.Builder builder = DeleteScheduleRequest.builder();

                consumer.accept(builder);

                return builder.build();
            })
            .toList();
    }

    private GetScheduleRequest captureGetScheduleRequest() {
        ArgumentCaptor<Consumer<GetScheduleRequest.Builder>> captor = ArgumentCaptor.captor();

        verify(mockSchedulerClient).getSchedule(captor.capture());

        GetScheduleRequest.Builder builder = GetScheduleRequest.builder();

        Consumer<GetScheduleRequest.Builder> consumer = captor.getValue();

        consumer.accept(builder);

        return builder.build();
    }

    private static WorkflowExecutionId getWorkflowExecutionId() {
        return WorkflowExecutionId.of(PlatformType.AUTOMATION, 1050L, FIRST_WORKFLOW_UUID, "trigger_1");
    }

    private void stubLegacySchedule(String targetInput) {
        Target target = Target.builder()
            .arn("arn:aws:sqs:us-east-1:123456789012:queue")
            .roleArn("arn:aws:iam::123456789012:role/schedule-role")
            .input(targetInput)
            .build();

        doReturn(GetScheduleResponse.builder()
            .target(target)
            .build())
                .when(mockSchedulerClient)
                .getSchedule(ArgumentMatchers.<Consumer<GetScheduleRequest.Builder>>any());
    }
}
