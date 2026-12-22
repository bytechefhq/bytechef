/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.remote.grpc;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorResult;
import com.bytechef.ee.platform.apiconnector.configuration.remote.grpc.proto.ApiConnectorsResponse;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.google.protobuf.ByteString;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiConnectorProtoMapper {

    private static final TypeReference<ApiConnector> TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public ApiConnectorProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public List<ApiConnector> toApiConnectors(ApiConnectorsResponse response) {
        List<ByteString> apiConnectorsList = response.getApiConnectorsList();

        return apiConnectorsList.stream()
            .map(bytes -> Objects.requireNonNull(jsonBytes.read(bytes, TYPE_REFERENCE)))
            .toList();
    }

    public ApiConnectorsResponse toProto(List<ApiConnector> apiConnectors) {
        return ApiConnectorsResponse.newBuilder()
            .addAllApiConnectors(
                apiConnectors.stream()
                    .map(jsonBytes::write)
                    .toList())
            .build();
    }

    public Optional<ApiConnector> toApiConnector(ApiConnectorResult result) {
        return Optional.ofNullable(jsonBytes.read(result.getApiConnector(), TYPE_REFERENCE));
    }

    public ApiConnectorResult toProto(Optional<ApiConnector> apiConnectorOptional) {
        ApiConnectorResult.Builder builder = ApiConnectorResult.newBuilder();

        apiConnectorOptional.ifPresent(apiConnector -> builder.setApiConnector(jsonBytes.write(apiConnector)));

        return builder.build();
    }
}
