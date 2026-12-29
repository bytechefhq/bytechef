/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.remote.grpc;

import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentResult;
import com.bytechef.ee.platform.customcomponent.configuration.remote.grpc.proto.CustomComponentsResponse;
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
public class CustomComponentProtoMapper {

    private static final TypeReference<CustomComponent> TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public CustomComponentProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public List<CustomComponent> toCustomComponents(CustomComponentsResponse response) {
        List<ByteString> customComponentsList = response.getCustomComponentsList();

        return customComponentsList.stream()
            .map(bytes -> Objects.requireNonNull(jsonBytes.read(bytes, TYPE_REFERENCE)))
            .toList();
    }

    public CustomComponentsResponse toProto(List<CustomComponent> customComponents) {
        return CustomComponentsResponse.newBuilder()
            .addAllCustomComponents(
                customComponents.stream()
                    .map(jsonBytes::write)
                    .toList())
            .build();
    }

    public Optional<CustomComponent> toCustomComponent(CustomComponentResult result) {
        return Optional.ofNullable(jsonBytes.read(result.getCustomComponent(), TYPE_REFERENCE));
    }

    public CustomComponentResult toProto(Optional<CustomComponent> customComponentOptional) {
        CustomComponentResult.Builder builder = CustomComponentResult.newBuilder();

        customComponentOptional
            .ifPresent(customComponent -> builder.setCustomComponent(jsonBytes.write(customComponent)));

        return builder.build();
    }
}
