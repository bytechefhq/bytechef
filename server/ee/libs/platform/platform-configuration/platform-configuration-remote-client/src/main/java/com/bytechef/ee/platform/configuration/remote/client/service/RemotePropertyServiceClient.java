/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.configuration.remote.client.service;

import com.bytechef.ee.platform.configuration.remote.grpc.PlatformConfigurationProtoMapper;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertiesRequest;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertyRemoteServiceGrpc;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertyRequest;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.RemoteConfigurationProperties;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemotePropertyServiceClient implements PropertyService {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;
    private final PlatformConfigurationProtoMapper platformConfigurationProtoMapper;

    public RemotePropertyServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.platformConfigurationProtoMapper = new PlatformConfigurationProtoMapper(objectMapper);
    }

    @Override
    public Property createPropertyIfAbsent(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(String key, Property.Scope scope, Long scopeId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Property> fetchProperty(String key, Property.Scope scope, @Nullable Long scopeId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Property> fetchProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public Property getProperty(String key, Property.Scope scope, @Nullable Long scopeId) {
        return getProperty(key, scope, scopeId, null);
    }

    @Override
    public Property getProperty(
        String key, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        PropertyRequest.Builder builder = PropertyRequest.newBuilder()
            .setKey(key)
            .setScope(scope.name());

        if (scopeId != null) {
            builder.setScopeId(scopeId);
        }

        if (environmentId != null) {
            builder.setEnvironmentId(environmentId);
        }

        return platformConfigurationProtoMapper.toProperty(getStub().getProperty(builder.build()));
    }

    @Override
    public List<Property> getProperties(List<String> keys, Property.Scope scope, @Nullable Long scopeId) {
        return getProperties(keys, scope, scopeId, null);
    }

    @Override
    public List<Property> getProperties(
        List<String> keys, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        PropertiesRequest.Builder builder = PropertiesRequest.newBuilder()
            .addAllKeys(keys)
            .setScope(scope.name());

        if (scopeId != null) {
            builder.setScopeId(scopeId);
        }

        if (environmentId != null) {
            builder.setEnvironmentId(environmentId);
        }

        RemoteConfigurationProperties remoteConfigurationProperties = getStub().getProperties(builder.build());

        return remoteConfigurationProperties.getPropertiesList()
            .stream()
            .map(platformConfigurationProtoMapper::toProperty)
            .toList();
    }

    @Override
    public List<Property> getPropertiesByKeyPrefix(
        String keyPrefix, Property.Scope scope, @Nullable Long scopeId, Long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void save(String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void save(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Property> tryCreateProperty(
        String key, Map<String, ?> value, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteProperty(Property property) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Property> tryUpdateProperty(Property property, String key, Map<String, ?> value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void update(String key, boolean enabled, Property.Scope scope, @Nullable Long scopeID) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void update(
        String key, boolean enabled, Property.Scope scope, @Nullable Long scopeId, @Nullable Long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateValue(
        String key, UnaryOperator<Map<String, ?>> valueUpdater, Property.Scope scope, @Nullable Long scopeId) {

        throw new UnsupportedOperationException();
    }

    private PropertyRemoteServiceGrpc.PropertyRemoteServiceBlockingStub getStub() {
        return PropertyRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }
}
