/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.service;

import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import com.bytechef.ee.platform.component.remote.client.WorkerInstances;
import com.bytechef.ee.platform.component.remote.grpc.ComponentProtoMapper;
import com.bytechef.ee.platform.component.remote.grpc.UnifiedApiProtoMapper;
import com.bytechef.ee.platform.component.remote.grpc.proto.GetUnifiedApiComponentDefinitionsRequest;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteComponentConnection;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteComponentDefinition;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteComponentDefinitions;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedApiPage;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedModel;
import com.bytechef.ee.platform.component.remote.grpc.proto.StringResponse;
import com.bytechef.ee.platform.component.remote.grpc.proto.UnifiedApiDefinitionRemoteServiceGrpc;
import com.bytechef.ee.platform.component.remote.grpc.proto.UnifiedApiDefinitionRemoteServiceGrpc.UnifiedApiDefinitionRemoteServiceBlockingStub;
import com.bytechef.ee.platform.component.remote.grpc.proto.UnifiedApiExecuteRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import com.bytechef.platform.component.service.UnifiedApiDefinitionService;
import io.grpc.StatusRuntimeException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteUnifiedApiDefinitionServiceClient implements UnifiedApiDefinitionService {

    private static final Logger log = LoggerFactory.getLogger(RemoteUnifiedApiDefinitionServiceClient.class);

    private final ComponentProtoMapper componentProtoMapper;
    private final GrpcChannels grpcChannels;
    private final UnifiedApiProtoMapper unifiedApiProtoMapper;
    private final WorkerInstances workerInstances;

    public RemoteUnifiedApiDefinitionServiceClient(
        GrpcChannels grpcChannels, DiscoveryClient discoveryClient, ObjectMapper objectMapper) {

        this.componentProtoMapper = new ComponentProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
        this.unifiedApiProtoMapper = new UnifiedApiProtoMapper(objectMapper);
        this.workerInstances = new WorkerInstances(discoveryClient);
    }

    @Override
    public String executeCreate(
        UnifiedApiCategory category, ModelType modelType, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection) {

        StringResponse stringResponse = getStub(componentConnection).executeCreate(
            createRequestBuilder(category, modelType, componentProtoMapper.toProto(componentConnection))
                .setInputModel(unifiedApiProtoMapper.toProto(unifiedInputModel))
                .build());

        return stringResponse.hasValue() ? stringResponse.getValue() : null;
    }

    @Override
    public void executeDelete(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection) {

        getStub(componentConnection).executeDelete(
            createRequestBuilder(category, modelType, componentProtoMapper.toProto(componentConnection))
                .setId(id)
                .build());
    }

    @Override
    public UnifiedOutputModel executeGet(
        UnifiedApiCategory category, ModelType modelType, String id, ComponentConnection componentConnection) {

        RemoteUnifiedModel remoteUnifiedModel = getStub(componentConnection).executeGet(
            createRequestBuilder(category, modelType, componentProtoMapper.toProto(componentConnection))
                .setId(id)
                .build());

        return unifiedApiProtoMapper.toUnifiedModel(remoteUnifiedModel, UnifiedOutputModel.class);
    }

    @Override
    public UnifiedApiPage executeGetPage(
        UnifiedApiCategory category, ModelType modelType, Map<String, ?> cursorParameters,
        ComponentConnection componentConnection) {

        RemoteUnifiedApiPage remoteUnifiedApiPage = getStub(componentConnection).executeGetPage(
            createRequestBuilder(category, modelType, componentProtoMapper.toProto(componentConnection))
                .setCursorParameters(unifiedApiProtoMapper.toBytes(cursorParameters))
                .build());

        return unifiedApiProtoMapper.toUnifiedApiPage(remoteUnifiedApiPage);
    }

    @Override
    public void executeUpdate(
        UnifiedApiCategory category, ModelType modelType, String id, UnifiedInputModel unifiedInputModel,
        ComponentConnection componentConnection) {

        getStub(componentConnection).executeUpdate(
            createRequestBuilder(category, modelType, componentProtoMapper.toProto(componentConnection))
                .setId(id)
                .setInputModel(unifiedApiProtoMapper.toProto(unifiedInputModel))
                .build());
    }

    @Override
    public List<ComponentDefinition> getUnifiedApiComponentDefinitions(UnifiedApiCategory category) {
        GetUnifiedApiComponentDefinitionsRequest.Builder builder =
            GetUnifiedApiComponentDefinitionsRequest.newBuilder();

        if (category != null) {
            builder.setCategory(category.name());
        }

        GetUnifiedApiComponentDefinitionsRequest getUnifiedApiComponentDefinitionsRequest = builder.build();

        Map<String, ComponentDefinition> componentDefinitionMap = new LinkedHashMap<>();
        Set<ServiceInstance> serviceInstances = workerInstances.getInstances();
        StatusRuntimeException lastStatusRuntimeException = null;
        int failedInstanceCount = 0;

        for (ServiceInstance serviceInstance : serviceInstances) {
            RemoteComponentDefinitions remoteComponentDefinitions;

            try {
                remoteComponentDefinitions = getStub(serviceInstance).getUnifiedApiComponentDefinitions(
                    getUnifiedApiComponentDefinitionsRequest);
            } catch (StatusRuntimeException statusRuntimeException) {
                log.warn(
                    "Skipping worker instance {} while listing unified API component definitions: {}",
                    serviceInstance.getInstanceId(), statusRuntimeException.getStatus());

                lastStatusRuntimeException = statusRuntimeException;
                failedInstanceCount++;

                continue;
            }

            for (RemoteComponentDefinition remoteComponentDefinition : remoteComponentDefinitions
                .getComponentDefinitionsList()) {

                String key = remoteComponentDefinition.getName() + ":" + remoteComponentDefinition.getVersion();

                if (!componentDefinitionMap.containsKey(key)) {
                    componentDefinitionMap.put(
                        key, componentProtoMapper.toComponentDefinition(remoteComponentDefinition));
                }
            }
        }

        if (lastStatusRuntimeException != null && failedInstanceCount == serviceInstances.size()) {
            throw lastStatusRuntimeException;
        }

        return new ArrayList<>(componentDefinitionMap.values());
    }

    private static UnifiedApiExecuteRequest.Builder createRequestBuilder(
        UnifiedApiCategory category, ModelType modelType, RemoteComponentConnection remoteComponentConnection) {

        return UnifiedApiExecuteRequest.newBuilder()
            .setCategory(category.name())
            .setConnection(remoteComponentConnection)
            .setModelType(UnifiedApiProtoMapper.toModelTypeName(modelType));
    }

    private UnifiedApiDefinitionRemoteServiceBlockingStub getStub(ComponentConnection componentConnection) {
        return getStub(workerInstances.getInstance(componentConnection.getComponentName()));
    }

    private UnifiedApiDefinitionRemoteServiceBlockingStub getStub(ServiceInstance serviceInstance) {
        return UnifiedApiDefinitionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(serviceInstance));
    }
}
