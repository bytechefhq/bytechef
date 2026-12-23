/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.ee.atlas.execution.remote.web.rest.service.RemoteTaskExecutionServiceController;
import com.bytechef.ee.remote.client.LoadBalancedRestClient;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcClientHttpRequestFactory;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;

/**
 * Sends the calls through the controller of the other app.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteTaskExecutionServiceClientTest {

    private static final Instant DATE = Instant.parse("2026-12-23T12:00:00.123456Z");

    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);

    private RemoteTaskExecutionServiceClient remoteTaskExecutionServiceClient;

    @BeforeEach
    void beforeEach() {
        MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new RemoteTaskExecutionServiceController(taskExecutionService))
            .build();

        RestClient.Builder restClientBuilder = RestClient.builder()
            .baseUrl("http://localhost")
            .requestFactory(new MockMvcClientHttpRequestFactory(mockMvc));

        remoteTaskExecutionServiceClient = new RemoteTaskExecutionServiceClient(
            new LoadBalancedRestClient(restClientBuilder));
    }

    @Test
    void testClaimLostTaskExecutions() {
        TaskExecution taskExecution = TaskExecution.builder()
            .workflowTask(new WorkflowTask(Map.of("name", "springAgent_1", "type", "springAgent/v1/run")))
            .build();

        taskExecution.setId(7L);

        when(taskExecutionService.claimLostTaskExecutions(DATE)).thenReturn(List.of(taskExecution));

        assertThat(remoteTaskExecutionServiceClient.claimLostTaskExecutions(DATE))
            .extracting(TaskExecution::getId)
            .containsExactly(7L);
    }

    @Test
    void testGetTaskPath() {
        when(taskExecutionService.getTaskPath(7L)).thenReturn("1:loop_1/3:task_1:2");

        assertThat(remoteTaskExecutionServiceClient.getTaskPath(7L)).isEqualTo("1:loop_1/3:task_1:2");
    }

    @Test
    void testSaveHeartbeats() {
        remoteTaskExecutionServiceClient.saveHeartbeats(List.of(1L, 2L), List.of(3L), DATE);

        verify(taskExecutionService).saveHeartbeats(List.of(1L, 2L), List.of(3L), DATE);
    }
}
