/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.client.facade;

import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.AppEventDispatchProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchRemoteServiceGrpc;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.proto.AppEventDispatchRemoteServiceGrpc.AppEventDispatchRemoteServiceBlockingStub;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteAppEventDispatchFacadeClient implements AppEventDispatchFacade {

    private static final int DISPATCH_DEADLINE_MINUTES = 2;
    private static final String EXECUTION_APP = "execution-app";

    private final AppEventDispatchProtoMapper appEventDispatchProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteAppEventDispatchFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.appEventDispatchProtoMapper = new AppEventDispatchProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public AppEventDispatchResultDTO dispatch(AppEventDispatchRequestDTO appEventDispatchRequestDTO) {
        return appEventDispatchProtoMapper.toAppEventDispatchResultDTO(
            getStub().dispatch(appEventDispatchProtoMapper.toProto(appEventDispatchRequestDTO)));
    }

    private AppEventDispatchRemoteServiceBlockingStub getStub() {
        AppEventDispatchRemoteServiceBlockingStub stub = AppEventDispatchRemoteServiceGrpc.newBlockingStub(
            grpcChannels.getChannel(EXECUTION_APP));

        return stub.withDeadlineAfter(DISPATCH_DEADLINE_MINUTES, TimeUnit.MINUTES);
    }
}
