/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job.Status;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.IntegrationWorkflowExecutionProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.IntegrationWorkflowExecutionRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteIntegrationWorkflowExecutionFacadeClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final IntegrationWorkflowExecutionFacade integrationWorkflowExecutionFacade =
        mock(IntegrationWorkflowExecutionFacade.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteIntegrationWorkflowExecutionFacadeClient remoteIntegrationWorkflowExecutionFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new IntegrationWorkflowExecutionRemoteServiceGrpcServer(
                integrationWorkflowExecutionFacade, new IntegrationWorkflowExecutionProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteIntegrationWorkflowExecutionFacadeClient = new RemoteIntegrationWorkflowExecutionFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetWorkflowExecution() {
        WorkflowExecutionDTO workflowExecutionDTO = createWorkflowExecutionDTO();

        when(integrationWorkflowExecutionFacade.getWorkflowExecution(5L)).thenReturn(workflowExecutionDTO);

        assertThat(remoteIntegrationWorkflowExecutionFacadeClient.getWorkflowExecution(5L))
            .usingRecursiveComparison()
            .isEqualTo(workflowExecutionDTO);
    }

    @Test
    void testGetWorkflowExecutionEnvironment() {
        when(integrationWorkflowExecutionFacade.getWorkflowExecutionEnvironment(5L)).thenReturn(Environment.STAGING);

        assertThat(remoteIntegrationWorkflowExecutionFacadeClient.getWorkflowExecutionEnvironment(5L))
            .isEqualTo(Environment.STAGING);
        assertThat(remoteIntegrationWorkflowExecutionFacadeClient.getWorkflowExecutionEnvironment(6L)).isNull();
    }

    @Test
    void testGetWorkflowExecutions() {
        Instant jobStartDate = Instant.parse("2026-01-02T03:04:05Z");
        WorkflowExecutionDTO workflowExecutionDTO = createWorkflowExecutionDTO();

        when(integrationWorkflowExecutionFacade.getWorkflowExecutions(
            1L, Status.FAILED, jobStartDate, null, 2L, null, 3L, "workflow", 1))
                .thenReturn(new PageImpl<>(List.of(workflowExecutionDTO), PageRequest.of(1, 20), 21));

        Page<WorkflowExecutionDTO> page = remoteIntegrationWorkflowExecutionFacadeClient.getWorkflowExecutions(
            1L, Status.FAILED, jobStartDate, null, 2L, null, 3L, "workflow", 1);

        assertThat(page.getTotalElements()).isEqualTo(21);
        assertThat(page.getNumber()).isEqualTo(1);
        assertThat(page.getContent())
            .usingRecursiveComparison()
            .isEqualTo(List.of(workflowExecutionDTO));
    }

    private static WorkflowExecutionDTO createWorkflowExecutionDTO() {
        Integration integration = new Integration();

        integration.setComponentName("slack");
        integration.setId(2L);
        integration.setName("Slack");

        return new WorkflowExecutionDTO(5L, integration, null, null, null, null, null);
    }
}
