/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.connection.remote.client.service;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.platform.connection.remote.grpc.ConnectionProtoMapper;
import com.bytechef.ee.platform.connection.remote.grpc.proto.BoolResponse;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionParametersRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionRemoteServiceGrpc;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionRemoteServiceGrpc.ConnectionRemoteServiceBlockingStub;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionResult;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionStatusRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ConnectionVisibilityRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.CreateConnectionRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.FindConnectionsRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.GetComponentConnectionsRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.IdRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.IdsRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.OwnedConnectionStatusRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ReassignConnectionOwnerRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.TypeRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.UpdateConnectionRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.UpdateConnectionTagIdsRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.ValidateConnectionsActiveRequest;
import com.bytechef.ee.platform.connection.remote.grpc.proto.VisibilityTypeRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.ConnectionStatus;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteConnectionServiceClient implements ConnectionService {

    private static final String CONNECTION_APP = "connection-app";

    private final ConnectionProtoMapper connectionProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteConnectionServiceClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.connectionProtoMapper = new ConnectionProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public Connection create(Connection connection) {
        return connectionProtoMapper.toConnection(getStub().create(connectionProtoMapper.toProto(connection)));
    }

    @Override
    public Connection create(
        @Nullable AuthorizationType authorizationType, String componentName, int connectionVersion,
        int environmentId, String name, Map<String, Object> parameters, PlatformType type) {

        CreateConnectionRequest.Builder builder = CreateConnectionRequest.newBuilder()
            .setComponentName(componentName)
            .setConnectionVersion(connectionVersion)
            .setEnvironmentId(environmentId)
            .setName(name)
            .setParameters(connectionProtoMapper.toBytes(parameters));

        if (authorizationType != null) {
            builder.setAuthorizationType(authorizationType.name());
        }

        if (type != null) {
            builder.setType(type.name());
        }

        return connectionProtoMapper.toConnection(getStub().createWithParameters(builder.build()));
    }

    @Override
    public void delete(long id) {
        getStub().delete(toIdRequest(id));
    }

    @Override
    public Connection getConnection(long id) {
        return connectionProtoMapper.toConnection(getStub().getConnection(toIdRequest(id)));
    }

    @Override
    public Optional<Connection> fetchConnection(long id) {
        ConnectionResult connectionResult = getStub().fetchConnection(toIdRequest(id));

        if (!connectionResult.hasConnection()) {
            return Optional.empty();
        }

        return Optional.of(connectionProtoMapper.toConnection(connectionResult.getConnection()));
    }

    @Override
    public List<Connection> getConnections(PlatformType type) {
        TypeRequest.Builder builder = TypeRequest.newBuilder();

        if (type != null) {
            builder.setType(type.name());
        }

        return connectionProtoMapper.toConnections(getStub().getConnectionsByType(builder.build()));
    }

    @Override
    public List<Connection> getConnectionsByVisibility(ResourceVisibility visibility, PlatformType type) {
        VisibilityTypeRequest.Builder builder = VisibilityTypeRequest.newBuilder()
            .setVisibility(visibility.name());

        if (type != null) {
            builder.setType(type.name());
        }

        return connectionProtoMapper.toConnections(getStub().getConnectionsByVisibility(builder.build()));
    }

    @Override
    public List<Connection> getConnections(String componentName, int version, PlatformType type) {
        GetComponentConnectionsRequest.Builder builder = GetComponentConnectionsRequest.newBuilder()
            .setComponentName(componentName)
            .setVersion(version);

        if (type != null) {
            builder.setType(type.name());
        }

        return connectionProtoMapper.toConnections(getStub().getComponentConnections(builder.build()));
    }

    @Override
    public List<Connection> getConnections(
        String componentName, Integer connectionVersion, Long tagId, Long environmentId, PlatformType type) {

        FindConnectionsRequest.Builder builder = FindConnectionsRequest.newBuilder();

        if (componentName != null) {
            builder.setComponentName(componentName);
        }

        if (connectionVersion != null) {
            builder.setConnectionVersion(connectionVersion);
        }

        if (tagId != null) {
            builder.setTagId(tagId);
        }

        if (environmentId != null) {
            builder.setEnvironmentId(environmentId);
        }

        if (type != null) {
            builder.setType(type.name());
        }

        return connectionProtoMapper.toConnections(getStub().findConnections(builder.build()));
    }

    @Override
    public List<Connection> getConnections(List<Long> connectionIds) {
        IdsRequest idsRequest = IdsRequest.newBuilder()
            .addAllIds(connectionIds)
            .build();

        return connectionProtoMapper.toConnections(getStub().getConnectionsByIds(idsRequest));
    }

    @Override
    public Connection update(long id, List<Long> tagIds) {
        UpdateConnectionTagIdsRequest updateConnectionTagIdsRequest = UpdateConnectionTagIdsRequest.newBuilder()
            .setId(id)
            .addAllTagIds(tagIds)
            .build();

        return connectionProtoMapper.toConnection(getStub().updateTagIds(updateConnectionTagIdsRequest));
    }

    @Override
    public Connection update(long id, String name, List<Long> tagIds, int version) {
        UpdateConnectionRequest.Builder builder = UpdateConnectionRequest.newBuilder()
            .setId(id)
            .setVersion(version);

        if (name != null) {
            builder.setName(name);
        }

        if (tagIds == null) {
            builder.setKeepTagIds(true);
        } else {
            builder.addAllTagIds(tagIds);
        }

        return connectionProtoMapper.toConnection(getStub().update(builder.build()));
    }

    @Override
    public Connection update(long id, String name, List<Long> tagIds, Map<String, ?> parameters, int version) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Connection updateConnectionCredentialStatus(long connectionId, Connection.CredentialStatus status) {
        return connectionProtoMapper.toConnection(
            getStub().updateCredentialStatus(toConnectionStatusRequest(connectionId, status.name())));
    }

    @Override
    public Connection updateConnectionStatus(long connectionId, ConnectionStatus status) {
        return connectionProtoMapper.toConnection(
            getStub().updateStatus(toConnectionStatusRequest(connectionId, status.name())));
    }

    @Override
    public boolean updateConnectionStatusIfOwnedBy(long connectionId, String ownerLogin, ConnectionStatus status) {
        BoolResponse boolResponse = getStub().updateStatusIfOwnedBy(
            OwnedConnectionStatusRequest.newBuilder()
                .setConnectionId(connectionId)
                .setOwnerLogin(ownerLogin)
                .setStatus(status.name())
                .build());

        return boolResponse.getValue();
    }

    @Override
    public Connection reassignOwner(long id, String newOwnerLogin) {
        ReassignConnectionOwnerRequest reassignConnectionOwnerRequest = ReassignConnectionOwnerRequest.newBuilder()
            .setId(id)
            .setNewOwnerLogin(newOwnerLogin)
            .build();

        return connectionProtoMapper.toConnection(getStub().reassignOwner(reassignConnectionOwnerRequest));
    }

    @Override
    public Connection updateConnectionParameters(long connectionId, Map<String, ?> parameters) {
        return connectionProtoMapper.toConnection(
            getStub().updateParameters(toConnectionParametersRequest(connectionId, parameters)));
    }

    @Override
    public Connection replaceConnectionParameters(long connectionId, Map<String, ?> parameters) {
        return connectionProtoMapper.toConnection(
            getStub().replaceParameters(toConnectionParametersRequest(connectionId, parameters)));
    }

    private ConnectionRemoteServiceBlockingStub getStub() {
        return ConnectionRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONNECTION_APP));
    }

    private ConnectionParametersRequest toConnectionParametersRequest(
        long connectionId, Map<String, ?> parameters) {

        return ConnectionParametersRequest.newBuilder()
            .setConnectionId(connectionId)
            .setParameters(connectionProtoMapper.toBytes(parameters))
            .build();
    }

    private static ConnectionStatusRequest toConnectionStatusRequest(long connectionId, String status) {
        return ConnectionStatusRequest.newBuilder()
            .setConnectionId(connectionId)
            .setStatus(status)
            .build();
    }

    private static IdRequest toIdRequest(long id) {
        return IdRequest.newBuilder()
            .setId(id)
            .build();
    }

    @Override
    public Connection replaceConnectionParameters(long connectionId, Map<String, ?> parameters, int version) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Connection updateVisibility(long id, ResourceVisibility visibility) {
        ConnectionVisibilityRequest connectionVisibilityRequest = ConnectionVisibilityRequest.newBuilder()
            .setConnectionId(id)
            .setVisibility(visibility.name())
            .build();

        return connectionProtoMapper.toConnection(getStub().updateVisibility(connectionVisibilityRequest));
    }

    @Override
    public List<Connection> getInactiveConnections(List<Long> connectionIds) {
        if (connectionIds == null || connectionIds.isEmpty()) {
            return List.of();
        }

        IdsRequest idsRequest = IdsRequest.newBuilder()
            .addAllIds(connectionIds)
            .build();

        return connectionProtoMapper.toConnections(getStub().getInactiveConnections(idsRequest));
    }

    @Override
    public void validateConnectionsActive(long jobPrincipalId, String workflowId, List<Long> connectionIds) {
        if (connectionIds == null || connectionIds.isEmpty()) {
            return;
        }

        ValidateConnectionsActiveRequest validateConnectionsActiveRequest =
            ValidateConnectionsActiveRequest.newBuilder()
                .setJobPrincipalId(jobPrincipalId)
                .setWorkflowId(workflowId)
                .addAllConnectionIds(connectionIds)
                .build();

        getStub().validateConnectionsActive(validateConnectionsActiveRequest);
    }
}
