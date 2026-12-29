/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProjectWorkflow;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserWorkflowReferenceFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteConnectedUserWorkflowReferenceFacadeClientTest {

    private final ConnectedUserWorkflowReferenceFacade connectedUserWorkflowReferenceFacade =
        mock(ConnectedUserWorkflowReferenceFacade.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteConnectedUserWorkflowReferenceFacadeClient remoteConnectedUserWorkflowReferenceFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ConnectedUserWorkflowReferenceFacadeRemoteServiceGrpcServer(connectedUserWorkflowReferenceFacade),
            List.of(), List.of());

        remoteConnectedUserWorkflowReferenceFacadeClient = new RemoteConnectedUserWorkflowReferenceFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetConnectedUserWorkflows() {
        ConnectedUserProjectWorkflow connectedUserProjectWorkflow = new ConnectedUserProjectWorkflow();

        connectedUserProjectWorkflow.setAutomationUuid("automation-uuid");
        connectedUserProjectWorkflow.setConnectedUserProjectId(2L);
        connectedUserProjectWorkflow.setEnabled(true);
        connectedUserProjectWorkflow.setId(1L);
        connectedUserProjectWorkflow.setProjectWorkflowId(3L);
        connectedUserProjectWorkflow.setWorkflowVersion(4);

        when(connectedUserWorkflowReferenceFacade.getConnectedUserWorkflows(5L))
            .thenReturn(List.of(connectedUserProjectWorkflow));

        assertThat(remoteConnectedUserWorkflowReferenceFacadeClient.getConnectedUserWorkflows(5L))
            .usingRecursiveFieldByFieldElementComparator()
            .containsExactly(connectedUserProjectWorkflow);
    }
}
