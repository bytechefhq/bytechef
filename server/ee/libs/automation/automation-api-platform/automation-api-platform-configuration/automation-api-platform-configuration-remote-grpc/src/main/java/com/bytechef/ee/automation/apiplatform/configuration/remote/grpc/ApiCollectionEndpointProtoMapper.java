/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.grpc;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionEndpointsResponse;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.google.protobuf.ByteString;
import java.util.List;
import java.util.Objects;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiCollectionEndpointProtoMapper {

    private static final TypeReference<ApiCollectionEndpoint> TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public ApiCollectionEndpointProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public List<ApiCollectionEndpoint> toApiCollectionEndpoints(ApiCollectionEndpointsResponse response) {
        List<ByteString> apiCollectionEndpointsList = response.getApiCollectionEndpointsList();

        return apiCollectionEndpointsList.stream()
            .map(bytes -> Objects.requireNonNull(jsonBytes.read(bytes, TYPE_REFERENCE)))
            .toList();
    }

    public ApiCollectionEndpointsResponse toProto(List<ApiCollectionEndpoint> apiCollectionEndpoints) {
        return ApiCollectionEndpointsResponse.newBuilder()
            .addAllApiCollectionEndpoints(
                apiCollectionEndpoints.stream()
                    .map(jsonBytes::write)
                    .toList())
            .build();
    }
}
