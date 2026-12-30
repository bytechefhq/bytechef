/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.ee.atlas.execution.remote.grpc.AtlasExecutionProtoMapper;
import com.bytechef.ee.atlas.execution.remote.grpc.JobFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteJobFacadeClientTest {

    private final JobFacade jobFacade = mock(JobFacade.class);

    private ManagedChannel managedChannel;
    private RemoteJobFacadeClient remoteJobFacadeClient;
    private Server server;

    @BeforeEach
    void beforeEach() throws IOException {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();
        String serverName = InProcessServerBuilder.generateName();

        server = InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(new JobFacadeRemoteServiceGrpcServer(jobFacade, new AtlasExecutionProtoMapper(objectMapper)))
            .build()
            .start();

        managedChannel = InProcessChannelBuilder.forName(serverName)
            .directExecutor()
            .build();

        remoteJobFacadeClient = new RemoteJobFacadeClient(new FixedGrpcChannels(managedChannel), objectMapper);
    }

    @AfterEach
    void afterEach() {
        managedChannel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void testGetEarlierJobIds() {
        when(jobFacade.getEarlierJobIds(7L)).thenReturn(List.of(5L, 3L));

        assertThat(remoteJobFacadeClient.getEarlierJobIds(7L)).containsExactly(5L, 3L);
        assertThat(remoteJobFacadeClient.getEarlierJobIds(8L)).isEmpty();
    }
}
