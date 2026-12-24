/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.configuration.remote.grpc;

import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertiesRequest;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertyRemoteServiceGrpc;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.PropertyRequest;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.RemoteConfigurationProperties;
import com.bytechef.ee.platform.configuration.remote.grpc.proto.RemoteConfigurationProperty;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class PropertyRemoteServiceGrpcServer extends PropertyRemoteServiceGrpc.PropertyRemoteServiceImplBase {

    private final PlatformConfigurationProtoMapper platformConfigurationProtoMapper;
    private final PropertyService propertyService;

    @SuppressFBWarnings("EI")
    public PropertyRemoteServiceGrpcServer(
        PropertyService propertyService, PlatformConfigurationProtoMapper platformConfigurationProtoMapper) {

        this.platformConfigurationProtoMapper = platformConfigurationProtoMapper;
        this.propertyService = propertyService;
    }

    @Override
    public void getProperties(
        PropertiesRequest request, StreamObserver<RemoteConfigurationProperties> responseObserver) {

        List<Property> properties = propertyService.getProperties(
            List.copyOf(request.getKeysList()), Property.Scope.valueOf(request.getScope()),
            request.hasScopeId() ? request.getScopeId() : null,
            request.hasEnvironmentId() ? request.getEnvironmentId() : null);

        RemoteConfigurationProperties.Builder builder = RemoteConfigurationProperties.newBuilder();

        for (Property property : properties) {
            builder.addProperties(platformConfigurationProtoMapper.toProto(property));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getProperty(PropertyRequest request, StreamObserver<RemoteConfigurationProperty> responseObserver) {
        Property property = propertyService.getProperty(
            request.getKey(), Property.Scope.valueOf(request.getScope()),
            request.hasScopeId() ? request.getScopeId() : null,
            request.hasEnvironmentId() ? request.getEnvironmentId() : null);

        responseObserver.onNext(platformConfigurationProtoMapper.toProto(property));
        responseObserver.onCompleted();
    }
}
