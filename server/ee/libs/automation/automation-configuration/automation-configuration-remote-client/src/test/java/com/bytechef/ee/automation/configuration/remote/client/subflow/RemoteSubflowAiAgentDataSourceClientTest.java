/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.remote.grpc.SubflowAiAgentDataSourceRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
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
class RemoteSubflowAiAgentDataSourceClientTest {

    private final SubflowAiAgentDataSource subflowAiAgentDataSource = mock(SubflowAiAgentDataSource.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteSubflowAiAgentDataSourceClient remoteSubflowAiAgentDataSourceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new SubflowAiAgentDataSourceRemoteServiceGrpcServer(subflowAiAgentDataSource), List.of(), List.of());

        remoteSubflowAiAgentDataSourceClient = new RemoteSubflowAiAgentDataSourceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetCallableAgents() {
        CallableAiAgentEntry callableAiAgentEntry = new CallableAiAgentEntry("agent-uuid", "Support Bot", "Helps.");

        when(subflowAiAgentDataSource.getCallableAgents("caller-id", "support"))
            .thenReturn(List.of(callableAiAgentEntry));

        assertThat(remoteSubflowAiAgentDataSourceClient.getCallableAgents("caller-id", "support"))
            .containsExactly(callableAiAgentEntry);
    }

    @Test
    void testMissingValuesStayMissing() {
        CallableAiAgentEntry callableAiAgentEntry = new CallableAiAgentEntry("agent-uuid", "Support Bot", null);

        when(subflowAiAgentDataSource.getCallableAgents(null, null)).thenReturn(List.of(callableAiAgentEntry));

        assertThat(remoteSubflowAiAgentDataSourceClient.getCallableAgents(null, null))
            .containsExactly(callableAiAgentEntry);
    }

    @Test
    void testResolveAgent() {
        ResolvedAiAgent resolvedAiAgent = new ResolvedAiAgent("workflow-uuid", "supportBot", "Helps.");

        when(subflowAiAgentDataSource.resolveAgent("agent-uuid", "caller-id", false)).thenReturn(resolvedAiAgent);

        assertThat(remoteSubflowAiAgentDataSourceClient.resolveAgent("agent-uuid", "caller-id", false))
            .isEqualTo(resolvedAiAgent);
    }
}
