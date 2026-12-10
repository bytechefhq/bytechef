/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRunResolver;
import com.bytechef.ee.embedded.configuration.remote.grpc.ConnectedUserRunResolverRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteConnectedUserRunResolverClientTest {

    private final ConnectedUserRunResolver connectedUserRunResolver = mock(ConnectedUserRunResolver.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteConnectedUserRunResolverClient remoteConnectedUserRunResolverClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ConnectedUserRunResolverRemoteServiceGrpcServer(connectedUserRunResolver), List.of(), List.of());

        remoteConnectedUserRunResolverClient = new RemoteConnectedUserRunResolverClient(
            new FixedGrpcChannels(inProcessGrpc.channel()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testResolve() {
        ConnectedUserRun connectedUserRun = new ConnectedUserRun(5L, "user-1", Environment.STAGING, "agent-uuid");

        when(connectedUserRunResolver.resolve("workflow-1", PlatformType.EMBEDDED, false, 9L))
            .thenReturn(Optional.of(connectedUserRun));

        assertThat(remoteConnectedUserRunResolverClient.resolve("workflow-1", PlatformType.EMBEDDED, false, 9L))
            .contains(connectedUserRun);
    }

    @Test
    void testResolveOutsideAConnectedUserRun() {
        when(connectedUserRunResolver.resolve(null, null, true, null)).thenReturn(Optional.empty());

        assertThat(remoteConnectedUserRunResolverClient.resolve(null, null, true, null)).isEmpty();
    }
}
