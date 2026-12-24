/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.grpc;

import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.ee.platform.component.remote.grpc.proto.GetUnifiedApiComponentDefinitionsRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteComponentDefinitions;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedApiPage;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedModel;
import com.bytechef.ee.platform.component.remote.grpc.proto.StringResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.UnifiedApiDefinitionRemoteServiceGrpc;
import com.bytechef.ee.platform.component.remote.grpc.proto.UnifiedApiExecuteRequest;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.UnifiedApiDefinitionService;
import com.google.protobuf.Empty;
import io.grpc.stub.StreamObserver;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UnifiedApiDefinitionRemoteServiceGrpcServer
    extends UnifiedApiDefinitionRemoteServiceGrpc.UnifiedApiDefinitionRemoteServiceImplBase {

    private final ComponentProtoMapper componentProtoMapper;
    private final UnifiedApiDefinitionService unifiedApiDefinitionService;
    private final UnifiedApiProtoMapper unifiedApiProtoMapper;

    public UnifiedApiDefinitionRemoteServiceGrpcServer(
        UnifiedApiDefinitionService unifiedApiDefinitionService, ComponentProtoMapper componentProtoMapper,
        UnifiedApiProtoMapper unifiedApiProtoMapper) {

        this.componentProtoMapper = componentProtoMapper;
        this.unifiedApiDefinitionService = unifiedApiDefinitionService;
        this.unifiedApiProtoMapper = unifiedApiProtoMapper;
    }

    @Override
    public void executeCreate(UnifiedApiExecuteRequest request, StreamObserver<StringResponse> responseObserver) {
        String id = unifiedApiDefinitionService.executeCreate(
            getCategory(request), getModelType(request), getUnifiedInputModel(request), getConnection(request));

        StringResponse.Builder builder = StringResponse.newBuilder();

        if (id != null) {
            builder.setValue(id);
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void executeDelete(UnifiedApiExecuteRequest request, StreamObserver<Empty> responseObserver) {
        unifiedApiDefinitionService.executeDelete(
            getCategory(request), getModelType(request), request.getId(), getConnection(request));

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void executeGet(UnifiedApiExecuteRequest request, StreamObserver<RemoteUnifiedModel> responseObserver) {
        responseObserver.onNext(
            unifiedApiProtoMapper.toProto(
                unifiedApiDefinitionService.executeGet(
                    getCategory(request), getModelType(request), request.getId(), getConnection(request))));
        responseObserver.onCompleted();
    }

    @Override
    public void executeGetPage(
        UnifiedApiExecuteRequest request, StreamObserver<RemoteUnifiedApiPage> responseObserver) {

        responseObserver.onNext(
            unifiedApiProtoMapper.toProto(
                unifiedApiDefinitionService.executeGetPage(
                    getCategory(request), getModelType(request),
                    unifiedApiProtoMapper.toCursorParameters(request.getCursorParameters()),
                    getConnection(request))));
        responseObserver.onCompleted();
    }

    @Override
    public void executeUpdate(UnifiedApiExecuteRequest request, StreamObserver<Empty> responseObserver) {
        unifiedApiDefinitionService.executeUpdate(
            getCategory(request), getModelType(request), request.getId(), getUnifiedInputModel(request),
            getConnection(request));

        responseObserver.onNext(Empty.getDefaultInstance());
        responseObserver.onCompleted();
    }

    @Override
    public void getUnifiedApiComponentDefinitions(
        GetUnifiedApiComponentDefinitionsRequest request, StreamObserver<RemoteComponentDefinitions> responseObserver) {

        List<ComponentDefinition> componentDefinitions = unifiedApiDefinitionService.getUnifiedApiComponentDefinitions(
            request.hasCategory() ? UnifiedApiCategory.valueOf(request.getCategory()) : null);

        RemoteComponentDefinitions.Builder builder = RemoteComponentDefinitions.newBuilder();

        for (ComponentDefinition componentDefinition : componentDefinitions) {
            builder.addComponentDefinitions(componentProtoMapper.toProto(componentDefinition));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static UnifiedApiCategory getCategory(UnifiedApiExecuteRequest request) {
        return UnifiedApiCategory.valueOf(request.getCategory());
    }

    private ComponentConnection getConnection(UnifiedApiExecuteRequest request) {
        return componentProtoMapper.toComponentConnection(request.getConnection());
    }

    private static ModelType getModelType(UnifiedApiExecuteRequest request) {
        return UnifiedApiProtoMapper.toModelType(getCategory(request), request.getModelType());
    }

    private UnifiedInputModel getUnifiedInputModel(UnifiedApiExecuteRequest request) {
        return unifiedApiProtoMapper.toUnifiedModel(request.getInputModel(), UnifiedInputModel.class);
    }
}
