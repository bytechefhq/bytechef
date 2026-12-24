/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.configuration.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.configuration.remote.grpc.PlatformConfigurationProtoMapper;
import com.bytechef.ee.platform.configuration.remote.grpc.PropertyRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemotePropertyServiceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final PropertyService propertyService = mock(PropertyService.class);

    private InProcessGrpc inProcessGrpc;
    private RemotePropertyServiceClient remotePropertyServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new PropertyRemoteServiceGrpcServer(propertyService, new PlatformConfigurationProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remotePropertyServiceClient = new RemotePropertyServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetProperty() {
        Property property = createProperty("copilot", Map.of("model", "local"));

        when(propertyService.getProperty("copilot", Property.Scope.WORKSPACE, 4L, 1L)).thenReturn(property);

        assertThat(remotePropertyServiceClient.getProperty("copilot", Property.Scope.WORKSPACE, 4L, 1L))
            .usingRecursiveComparison()
            .isEqualTo(property);
    }

    @Test
    void testGetPropertiesWithoutAScopeId() {
        Property property = createProperty("anthropic", Map.of("apiKey", "key"));

        when(propertyService.getProperties(List.of("anthropic", "openAi"), Property.Scope.PLATFORM, null))
            .thenReturn(List.of(property));
        when(propertyService.getProperties(List.of("anthropic", "openAi"), Property.Scope.PLATFORM, null, null))
            .thenReturn(List.of(property));

        assertThat(
            remotePropertyServiceClient.getProperties(
                List.of("anthropic", "openAi"), Property.Scope.PLATFORM, null))
                    .usingRecursiveFieldByFieldElementComparator()
                    .containsExactly(property);
    }

    private static Property createProperty(String key, Map<String, ?> value) {
        Property property = new Property();

        property.setEnabled(true);
        property.setId(3L);
        property.setKey(key);
        property.setScope(Property.Scope.PLATFORM);
        property.setValue(value);
        property.setVersion(2);

        return property;
    }
}
