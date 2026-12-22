/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.remote.grpc;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.remote.grpc.proto.ApiCollectionsResponse;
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
public class ApiCollectionProtoMapper {

    private static final TypeReference<ApiCollection> TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public ApiCollectionProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public List<ApiCollection> toApiCollections(ApiCollectionsResponse response) {
        List<ByteString> apiCollectionsList = response.getApiCollectionsList();

        return apiCollectionsList.stream()
            .map(bytes -> Objects.requireNonNull(jsonBytes.read(bytes, TYPE_REFERENCE)))
            .toList();
    }

    public ApiCollectionsResponse toProto(List<ApiCollection> apiCollections) {
        return ApiCollectionsResponse.newBuilder()
            .addAllApiCollections(
                apiCollections.stream()
                    .map(jsonBytes::write)
                    .toList())
            .build();
    }
}
