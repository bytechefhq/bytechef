/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.configuration.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.ee.platform.configuration.remote.client.config.PlatformConfigurationRemoteClientIntTestConfiguration;
import com.bytechef.ee.platform.configuration.remote.grpc.ComponentConnectionFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.platform.configuration.remote.grpc.PlatformConfigurationProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = PlatformConfigurationRemoteClientIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true", "spring.liquibase.contexts=configuration"
    })
class RemoteComponentConnectionFacadeClientIntTest {

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ObjectMapper objectMapper;

    private ManagedChannel managedChannel;
    private RemoteComponentConnectionFacadeClient remoteComponentConnectionFacadeClient;
    private Server server;

    @BeforeEach
    void beforeEach() throws IOException {
        startServer(componentConnectionFacade);
    }

    @AfterEach
    void afterEach() {
        stopServer();
    }

    @Test
    void testGetComponentConnectionsForTaskResolvesTheComponentConnection() {
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of(
                "name", "airtable_1", "type", "airtable/v1/createRecord", "parameters", Map.of("baseId", "base")));

        List<ComponentConnection> componentConnections =
            remoteComponentConnectionFacadeClient.getComponentConnections(null, workflowTask);

        assertThat(componentConnections)
            .containsExactly(new ComponentConnection("airtable", 1, "airtable_1", "airtable", true));
        assertThat(componentConnections)
            .isEqualTo(componentConnectionFacade.getComponentConnections(null, workflowTask));
    }

    @Test
    void testGetComponentConnectionsForTaskWithoutAConnectionIsEmpty() {
        WorkflowTask unknownComponentWorkflowTask = new WorkflowTask(
            Map.of("name", "unknown_1", "type", "unknown/v1/doSomething", "parameters", Map.of()));
        WorkflowTask flowControlWorkflowTask = new WorkflowTask(
            Map.of("name", "condition_1", "type", "condition/v1", "parameters", Map.of()));

        assertThat(remoteComponentConnectionFacadeClient.getComponentConnections(null, unknownComponentWorkflowTask))
            .isEmpty();
        assertThat(remoteComponentConnectionFacadeClient.getComponentConnections(null, flowControlWorkflowTask))
            .isEmpty();
    }

    @Test
    void testGetComponentConnectionsForTriggerResolvesTheComponentConnection() {
        WorkflowTrigger workflowTrigger = new WorkflowTrigger(
            Map.of("name", "trigger_1", "type", "airtable/v1/newRecord", "parameters", Map.of()));

        List<ComponentConnection> componentConnections =
            remoteComponentConnectionFacadeClient.getComponentConnections(null, workflowTrigger);

        assertThat(componentConnections)
            .containsExactly(new ComponentConnection("airtable", 1, "trigger_1", "airtable", true));
    }

    @Test
    void testGetComponentConnectionsForTriggerWithoutAConnectionIsEmpty() {
        WorkflowTrigger workflowTrigger = new WorkflowTrigger(
            Map.of("name", "trigger_1", "type", "manual/v1/manual", "parameters", Map.of()));

        assertThat(remoteComponentConnectionFacadeClient.getComponentConnections(null, workflowTrigger)).isEmpty();
    }

    @Test
    void testGetComponentConnectionsCarriesTheWorkflowId() throws IOException {
        ComponentConnectionFacade workflowComponentConnectionFacade = mock(ComponentConnectionFacade.class);
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of("name", "airtable_1", "type", "airtable/v1/createRecord", "parameters", Map.of()));
        WorkflowTrigger workflowTrigger = new WorkflowTrigger(
            Map.of("name", "trigger_1", "type", "airtable/v1/newRecord", "parameters", Map.of()));

        stopServer();
        startServer(workflowComponentConnectionFacade);

        remoteComponentConnectionFacadeClient.getComponentConnections("workflow1", workflowTask);
        remoteComponentConnectionFacadeClient.getComponentConnections("workflow1", workflowTrigger);

        verify(workflowComponentConnectionFacade).getComponentConnections(eq("workflow1"), any(WorkflowTask.class));
        verify(workflowComponentConnectionFacade).getComponentConnections(eq("workflow1"), any(WorkflowTrigger.class));
    }

    @Test
    void testGetComponentConnectionsWithoutAWorkflowIdCarriesNull() throws IOException {
        ComponentConnectionFacade workflowComponentConnectionFacade = mock(ComponentConnectionFacade.class);
        WorkflowTask workflowTask = new WorkflowTask(
            Map.of("name", "airtable_1", "type", "airtable/v1/createRecord", "parameters", Map.of()));
        WorkflowTrigger workflowTrigger = new WorkflowTrigger(
            Map.of("name", "trigger_1", "type", "airtable/v1/newRecord", "parameters", Map.of()));

        stopServer();
        startServer(workflowComponentConnectionFacade);

        remoteComponentConnectionFacadeClient.getComponentConnections(null, workflowTask);
        remoteComponentConnectionFacadeClient.getComponentConnections(null, workflowTrigger);

        verify(workflowComponentConnectionFacade).getComponentConnections(isNull(), any(WorkflowTask.class));
        verify(workflowComponentConnectionFacade).getComponentConnections(isNull(), any(WorkflowTrigger.class));
    }

    private void startServer(ComponentConnectionFacade serverComponentConnectionFacade) throws IOException {
        String name = InProcessServerBuilder.generateName();

        server = InProcessServerBuilder.forName(name)
            .directExecutor()
            .addService(
                new ComponentConnectionFacadeRemoteServiceGrpcServer(
                    serverComponentConnectionFacade, new PlatformConfigurationProtoMapper(objectMapper)))
            .build()
            .start();

        managedChannel = InProcessChannelBuilder.forName(name)
            .directExecutor()
            .build();

        remoteComponentConnectionFacadeClient = new RemoteComponentConnectionFacadeClient(
            new FixedGrpcChannels(managedChannel), objectMapper);
    }

    private void stopServer() {
        managedChannel.shutdownNow();
        server.shutdownNow();
    }
}
