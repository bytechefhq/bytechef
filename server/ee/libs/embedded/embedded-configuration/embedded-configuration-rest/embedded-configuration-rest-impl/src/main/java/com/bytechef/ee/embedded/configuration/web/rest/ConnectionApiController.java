/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.embedded.configuration.domain.ConnectionOrigin;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserConnectionFacade;
import com.bytechef.ee.embedded.configuration.facade.ConnectionFacade;
import com.bytechef.ee.embedded.configuration.web.rest.model.ConnectionModel;
import com.bytechef.ee.embedded.configuration.web.rest.model.UpdateConnectionCredentialsRequestModel;
import com.bytechef.ee.embedded.configuration.web.rest.model.UpdateConnectionRequestModel;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.embedded.configuration.web.rest.ConnectionApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/internal")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ConnectionApiController implements ConnectionApi {

    private final ConnectedUserConnectionFacade connectedUserConnectionFacade;
    private final ConnectionFacade connectionFacade;
    private final ConversionService conversionService;

    @SuppressFBWarnings("EI")
    public ConnectionApiController(
        ConnectedUserConnectionFacade connectedUserConnectionFacade, ConnectionFacade connectionFacade,
        ConversionService conversionService) {

        this.connectedUserConnectionFacade = connectedUserConnectionFacade;
        this.connectionFacade = connectionFacade;
        this.conversionService = conversionService;
    }

    @Override
    public ResponseEntity<Long> createConnection(ConnectionModel connectionModel) {
        return ResponseEntity.ok(
            connectionFacade.createConnection(
                conversionService.convert(connectionModel, ConnectionDTO.class),
                Boolean.TRUE.equals(connectionModel.getShared())));
    }

    @Override
    public ResponseEntity<Long> createConnectedUserConnection(Long connectedUserId, ConnectionModel connectionModel) {
        ConnectionDTO connectionDTO = conversionService.convert(connectionModel, ConnectionDTO.class);

        if (ConnectedUserAuthentications.isConnectedUser()) {
            return ResponseEntity.ok(
                connectedUserConnectionFacade.createConnectedUserConnection(connectedUserId, connectionDTO));
        }

        return ResponseEntity.ok(
            connectedUserConnectionFacade.createConnectedUserConnectionAsAdmin(connectedUserId, connectionDTO));
    }

    @Override
    public ResponseEntity<Void> deleteConnectedUserConnection(Long connectedUserId, Long connectionId) {
        connectedUserConnectionFacade.deleteConnectedUserConnection(connectedUserId, connectionId);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> deleteConnection(Long id) {
        connectionFacade.deleteConnection(id);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<List<ConnectionModel>> getAllConnectedUserConnections(Long connectedUserId) {
        return ResponseEntity.ok(getConnectedUserConnectionModels(connectedUserId, null, List.of()));
    }

    @Override
    public ResponseEntity<List<ConnectionModel>> getConnectedUserConnections(
        Long connectedUserId, String componentName, List<Long> connectionIds) {

        return ResponseEntity.ok(
            getConnectedUserConnectionModels(
                connectedUserId, componentName, connectionIds == null ? List.of() : connectionIds));
    }

    @Override
    public ResponseEntity<ConnectionModel> getConnection(Long id) {
        return ResponseEntity.ok(
            toConnectionModel(
                connectionFacade.getConnection(Validate.notNull(id, "id")),
                connectionFacade.getSharedConnectionIds()));
    }

    @Override
    public ResponseEntity<List<ConnectionModel>> getConnections(
        String componentName, Integer connectionVersion, Long environmentId, Long tagId) {

        Set<Long> sharedConnectionIds = connectionFacade.getSharedConnectionIds();

        List<ConnectionDTO> connectionDTOs = connectionFacade.getConnections(
            componentName, connectionVersion, environmentId, tagId);

        Map<Long, Integer> connectionWorkflowCounts = connectionFacade.getConnectionWorkflowCounts(
            connectionDTOs.stream()
                .map(ConnectionDTO::id)
                .filter(Objects::nonNull)
                .toList());

        return ResponseEntity.ok(
            connectionDTOs.stream()
                .map(connectionDTO -> toConnectionModel(
                    connectionDTO, sharedConnectionIds, connectionWorkflowCounts.getOrDefault(connectionDTO.id(), 0)))
                .toList());
    }

    @Override
    public ResponseEntity<Void> updateConnection(Long id, UpdateConnectionRequestModel updateConnectionRequestModel) {
        List<Tag> list = updateConnectionRequestModel.getTags()
            .stream()
            .map(tagModel -> conversionService.convert(tagModel, Tag.class))
            .toList();

        connectionFacade.updateConnection(
            id, updateConnectionRequestModel.getName(), list, updateConnectionRequestModel.getShared(),
            Objects.requireNonNull(updateConnectionRequestModel.getVersion()));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateConnectedUserConnectionCredentials(
        Long connectedUserId, Long connectionId,
        UpdateConnectionCredentialsRequestModel updateConnectionCredentialsRequestModel) {

        connectedUserConnectionFacade.updateConnectedUserConnectionCredentials(
            connectedUserId, connectionId, updateConnectionCredentialsRequestModel.getParameters(),
            Objects.requireNonNull(updateConnectionCredentialsRequestModel.getVersion()));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> updateConnectionCredentials(
        Long id, UpdateConnectionCredentialsRequestModel updateConnectionCredentialsRequestModel) {

        connectionFacade.updateConnectionCredentials(
            id, updateConnectionCredentialsRequestModel.getParameters(),
            Objects.requireNonNull(updateConnectionCredentialsRequestModel.getVersion()));

        return ResponseEntity.noContent()
            .build();
    }

    private List<ConnectionModel> getConnectedUserConnectionModels(
        long connectedUserId, @Nullable String componentName, List<Long> connectionIds) {

        Set<Long> sharedConnectionIds = connectedUserConnectionFacade.getSharedConnectionIds();

        List<ConnectionDTO> connectionDTOs;

        if (ConnectedUserAuthentications.isConnectedUser()) {
            connectionDTOs = connectedUserConnectionFacade.getConnectedUserConnections(
                connectedUserId, componentName, connectionIds);
        } else {
            connectionDTOs = connectedUserConnectionFacade.getConnectedUserConnectionsForAdmin(
                connectedUserId, componentName, connectionIds);
        }

        Map<Long, ConnectionOrigin> connectionOrigins = connectedUserConnectionFacade.getConnectionOrigins(
            connectedUserId, connectionDTOs.stream()
                .map(ConnectionDTO::id)
                .filter(Objects::nonNull)
                .toList());

        return connectionDTOs.stream()
            .map(connectionDTO -> toConnectionModel(connectionDTO, sharedConnectionIds)
                .origin(toOriginEnum(connectionOrigins.get(connectionDTO.id()))))
            .toList();
    }

    private static ConnectionModel.@Nullable OriginEnum toOriginEnum(@Nullable ConnectionOrigin connectionOrigin) {
        if (connectionOrigin == null) {
            return null;
        }

        return ConnectionModel.OriginEnum.valueOf(connectionOrigin.name());
    }

    private ConnectionModel toConnectionModel(
        ConnectionDTO connection, Set<Long> sharedConnectionIds, int workflowCount) {

        ConnectionModel connectionModel = toConnectionModel(connection, sharedConnectionIds);

        connectionModel.setWorkflowCount(workflowCount);

        return connectionModel;
    }

    private ConnectionModel toConnectionModel(ConnectionDTO connection, Set<Long> sharedConnectionIds) {
        ConnectionModel connectionModel = Validate.notNull(
            conversionService.convert(connection, ConnectionModel.class), "connectionModel");

        connectionModel.shared(sharedConnectionIds.contains(connection.id()));

        return ConnectionModelObfuscator.obfuscate(connectionModel);
    }
}
