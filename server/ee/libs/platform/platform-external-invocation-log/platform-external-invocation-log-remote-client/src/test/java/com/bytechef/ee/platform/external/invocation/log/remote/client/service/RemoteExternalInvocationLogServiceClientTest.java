/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.external.invocation.log.domain.ExternalInvocationLog;
import com.bytechef.ee.platform.external.invocation.log.facade.ExternalInvocationLogFacade;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.ExternalInvocationEventProtoMapper;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.ExternalInvocationLogRemoteServiceGrpcServer;
import com.bytechef.ee.platform.external.invocation.log.service.ExternalInvocationLogService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteExternalInvocationLogServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final ExternalInvocationLogService externalInvocationLogService = mock(ExternalInvocationLogService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteExternalInvocationLogServiceClient remoteExternalInvocationLogServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ExternalInvocationLogRemoteServiceGrpcServer(
                mock(ApplicationEventPublisher.class), new ExternalInvocationEventProtoMapper(OBJECT_MAPPER),
                mock(ExternalInvocationLogFacade.class), externalInvocationLogService),
            List.of(), List.of());

        remoteExternalInvocationLogServiceClient = new RemoteExternalInvocationLogServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testFetchLastFailedExternalInvocationLog() {
        ExternalInvocationLog externalInvocationLog = new ExternalInvocationLog();

        externalInvocationLog.setErrorMessage("failed");
        externalInvocationLog.setInvocationName("send_report");
        externalInvocationLog.setStatus(ExternalInvocationStatus.ERROR);
        externalInvocationLog.setType(PlatformType.EMBEDDED);

        when(externalInvocationLogService.fetchLastFailedExternalInvocationLog(PlatformType.EMBEDDED, 2))
            .thenReturn(Optional.of(externalInvocationLog));

        assertThat(
            remoteExternalInvocationLogServiceClient.fetchLastFailedExternalInvocationLog(PlatformType.EMBEDDED, 2))
                .get()
                .usingRecursiveComparison()
                .isEqualTo(externalInvocationLog);
        assertThat(
            remoteExternalInvocationLogServiceClient.fetchLastFailedExternalInvocationLog(PlatformType.EMBEDDED, 0))
                .isEmpty();
    }

    @Test
    void testHasExternalInvocationLog() {
        when(
            externalInvocationLogService.hasExternalInvocationLog(
                PlatformType.EMBEDDED, 2, ExternalInvocationStatus.ERROR)).thenReturn(true);

        assertThat(
            remoteExternalInvocationLogServiceClient.hasExternalInvocationLog(
                PlatformType.EMBEDDED, 2, ExternalInvocationStatus.ERROR)).isTrue();
        assertThat(
            remoteExternalInvocationLogServiceClient.hasExternalInvocationLog(
                PlatformType.EMBEDDED, 0, ExternalInvocationStatus.ERROR)).isFalse();
    }
}
