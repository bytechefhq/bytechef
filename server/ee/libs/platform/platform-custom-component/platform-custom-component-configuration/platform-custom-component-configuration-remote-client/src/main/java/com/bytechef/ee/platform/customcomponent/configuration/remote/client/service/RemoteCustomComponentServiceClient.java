/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.remote.client.service;

import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.CustomComponentProtoMapper;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentRemoteServiceGrpc;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.FetchCustomComponentRequest;
import com.bytechef.ee.platform.customcomponent.configuration.service.CustomComponentService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.google.protobuf.Empty;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteCustomComponentServiceClient implements CustomComponentService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final CustomComponentProtoMapper customComponentProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteCustomComponentServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.customComponentProtoMapper = new CustomComponentProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public CustomComponent create(CustomComponent customComponent) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void enableCustomComponent(long id, boolean enable) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<CustomComponent> fetchCustomComponent(String name, int version) {
        return customComponentProtoMapper.toCustomComponent(
            getStub().fetchCustomComponent(
                FetchCustomComponentRequest.newBuilder()
                    .setName(name)
                    .setVersion(version)
                    .build()));
    }

    @Override
    public CustomComponent getCustomComponent(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<CustomComponent> getCustomComponents() {
        return customComponentProtoMapper.toCustomComponents(
            getStub().getCustomComponents(Empty.getDefaultInstance()));
    }

    @Override
    public Optional<CustomComponent> fetchDraftCustomComponent(String name) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<CustomComponent> fetchLatestCustomComponent(String name) {
        throw new UnsupportedOperationException();
    }

    @Override
    public CustomComponent publishCustomComponent(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public CustomComponent update(CustomComponent customComponent) {
        throw new UnsupportedOperationException();
    }

    private CustomComponentRemoteServiceGrpc.CustomComponentRemoteServiceBlockingStub getStub() {
        return CustomComponentRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
