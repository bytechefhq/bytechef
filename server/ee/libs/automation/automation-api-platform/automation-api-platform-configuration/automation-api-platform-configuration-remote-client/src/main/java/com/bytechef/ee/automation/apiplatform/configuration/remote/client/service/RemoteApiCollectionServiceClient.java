/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.client.service;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.ApiCollectionProtoMapper;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionRemoteServiceGrpc;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.GetApiCollectionsRequest;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteApiCollectionServiceClient implements ApiCollectionService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final ApiCollectionProtoMapper apiCollectionProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteApiCollectionServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.apiCollectionProtoMapper = new ApiCollectionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public ApiCollection create(ApiCollection apiCollection) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean
        existsByNameAndEnvironment(String name, long workspaceId, Environment environment, @Nullable Long excludeId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<ApiCollection> fetchApiCollection(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<ApiCollection> fetchApiCollection(UUID uuid, Environment environment) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiCollection getApiCollection(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiCollection getApiCollection(String contextPath) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Long> getApiCollectionProjectIds(long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ApiCollection>
        getApiCollections(Long workspaceId, Environment environment, Long projectId, Long tagId) {
        GetApiCollectionsRequest.Builder builder = GetApiCollectionsRequest.newBuilder()
            .setEnvironment(environment.name());

        if (workspaceId != null) {
            builder.setWorkspaceId(workspaceId);
        }

        if (projectId != null) {
            builder.setProjectId(projectId);
        }

        if (tagId != null) {
            builder.setTagId(tagId);
        }

        return apiCollectionProtoMapper.toApiCollections(
            getStub().getApiCollections(builder.build()));
    }

    @Override
    public void lockLineage(UUID uuid) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiCollection update(ApiCollection apiCollection) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ApiCollection update(long id, List<Long> tagIds) {
        throw new UnsupportedOperationException();
    }

    private ApiCollectionRemoteServiceGrpc.ApiCollectionRemoteServiceBlockingStub getStub() {
        return ApiCollectionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
