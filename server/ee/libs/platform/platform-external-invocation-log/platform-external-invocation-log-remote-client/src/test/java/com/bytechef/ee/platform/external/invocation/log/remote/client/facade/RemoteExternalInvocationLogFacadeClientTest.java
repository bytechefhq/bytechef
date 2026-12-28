/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.external.invocation.log.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.external.invocation.log.domain.ExternalInvocationLog;
import com.bytechef.ee.platform.external.invocation.log.dto.ExternalInvocationLogDTO;
import com.bytechef.ee.platform.external.invocation.log.facade.ExternalInvocationLogFacade;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.ExternalInvocationEventProtoMapper;
import com.bytechef.ee.platform.external.invocation.log.remote.grpc.ExternalInvocationLogRemoteServiceGrpcServer;
import com.bytechef.ee.platform.external.invocation.log.service.ExternalInvocationLogService;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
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
class RemoteExternalInvocationLogFacadeClientTest {

    private static final Instant END_DATE = Instant.parse("2026-12-24T00:00:00Z");
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final Instant START_DATE = Instant.parse("2026-12-23T00:00:00Z");

    private final ExternalInvocationLogFacade externalInvocationLogFacade = mock(ExternalInvocationLogFacade.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteExternalInvocationLogFacadeClient remoteExternalInvocationLogFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new ExternalInvocationLogRemoteServiceGrpcServer(
                mock(ApplicationEventPublisher.class), new ExternalInvocationEventProtoMapper(OBJECT_MAPPER),
                externalInvocationLogFacade, mock(ExternalInvocationLogService.class)),
            List.of(), List.of());

        remoteExternalInvocationLogFacadeClient = new RemoteExternalInvocationLogFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetExternalInvocationLogsWithoutFilters() {
        when(
            externalInvocationLogFacade.getExternalInvocationLogs(
                PlatformType.EMBEDDED, null, null, null, null, null, null, null, null, null, null, 0))
                    .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 50), 0));

        Page<ExternalInvocationLogDTO> page = remoteExternalInvocationLogFacadeClient.getExternalInvocationLogs(
            PlatformType.EMBEDDED, null, null, null, null, null, null, null, null, null, null, 0);

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalPages()).isZero();
    }

    @Test
    void testGetWorkspaceExternalInvocationLogsWithEveryFilter() {
        ExternalInvocationLog externalInvocationLog = new ExternalInvocationLog();

        externalInvocationLog.setAppId(7L);
        externalInvocationLog.setAppInstanceId(8L);
        externalInvocationLog.setInvocationName("echo");
        externalInvocationLog.setSource(ExternalInvocationSource.A2A_SERVER);
        externalInvocationLog.setStatus(ExternalInvocationStatus.SUCCESS);
        externalInvocationLog.setType(PlatformType.AUTOMATION);
        externalInvocationLog.setUserId(9L);

        when(
            externalInvocationLogFacade.getWorkspaceExternalInvocationLogs(
                PlatformType.AUTOMATION, 1L, 2L, ExternalInvocationSource.A2A_SERVER, ExternalInvocationStatus.SUCCESS,
                3L,
                4L, 5L, 6L, 7L, 8L, START_DATE, END_DATE, 1))
                    .thenReturn(
                        new PageImpl<>(
                            List.of(
                                new ExternalInvocationLogDTO(externalInvocationLog, "Echo", "Ada Lovelace"),
                                new ExternalInvocationLogDTO(externalInvocationLog, null, null)),
                            PageRequest.of(1, 50), 52));

        Page<ExternalInvocationLogDTO> page =
            remoteExternalInvocationLogFacadeClient.getWorkspaceExternalInvocationLogs(
                PlatformType.AUTOMATION, 1L, 2L, ExternalInvocationSource.A2A_SERVER, ExternalInvocationStatus.SUCCESS,
                3L,
                4L, 5L, 6L, 7L, 8L, START_DATE, END_DATE, 1);

        assertThat(page.getNumber()).isEqualTo(1);
        assertThat(page.getSize()).isEqualTo(50);
        assertThat(page.getTotalElements()).isEqualTo(52);
        assertThat(page.getContent())
            .extracting(ExternalInvocationLogDTO::workflowName)
            .containsExactly("Echo", null);
        assertThat(page.getContent())
            .extracting(ExternalInvocationLogDTO::userName)
            .containsExactly("Ada Lovelace", null);
        assertThat(page.getContent()
            .getFirst()
            .externalInvocationLog())
                .usingRecursiveComparison()
                .isEqualTo(externalInvocationLog);
    }
}
