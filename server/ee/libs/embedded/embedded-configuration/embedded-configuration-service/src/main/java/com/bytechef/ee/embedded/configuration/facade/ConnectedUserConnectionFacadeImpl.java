/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.embedded.configuration.audit.ConnectionAuditEvents;
import com.bytechef.ee.embedded.configuration.domain.ConnectionOrigin;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionMembership;
import com.bytechef.ee.embedded.configuration.security.ConnectedUserConnectionReader;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.connected.user.constant.ConnectedUserConstants;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.security.ConnectionOwnershipExemption;
import com.bytechef.platform.connection.security.ConnectionSecrets;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ConnectedUserConnectionFacadeImpl implements ConnectedUserConnectionFacade {

    private static final Logger log = LoggerFactory.getLogger(ConnectedUserConnectionFacadeImpl.class);

    private final ConnectedUserConnectionMembership connectedUserConnectionMembership;
    private final ConnectedUserConnectionReader connectedUserConnectionReader;
    private final ConnectedUserConnectionService connectedUserConnectionService;
    private final ConnectedUserService connectedUserService;
    private final ConnectionDefinitionService connectionDefinitionService;
    private final ConnectionFacade connectionFacade;
    private final ConnectionOwnershipExemption connectionOwnershipExemption;
    private final ConnectionService connectionService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceService integrationInstanceService;
    private final PermissionService permissionService;
    private final TagService tagService;
    private final TriggerSubscriptionManager triggerSubscriptionManager;

    @SuppressFBWarnings("EI")
    public ConnectedUserConnectionFacadeImpl(
        ConnectedUserConnectionMembership connectedUserConnectionMembership,
        ConnectedUserConnectionReader connectedUserConnectionReader,
        ConnectedUserConnectionService connectedUserConnectionService, ConnectedUserService connectedUserService,
        ConnectionDefinitionService connectionDefinitionService, ConnectionFacade connectionFacade,
        ConnectionOwnershipExemption connectionOwnershipExemption,
        ConnectionService connectionService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceService integrationInstanceService, @Lazy PermissionService permissionService,
        TagService tagService, TriggerSubscriptionManager triggerSubscriptionManager) {

        this.connectedUserConnectionMembership = connectedUserConnectionMembership;
        this.connectedUserConnectionReader = connectedUserConnectionReader;
        this.connectedUserConnectionService = connectedUserConnectionService;
        this.connectedUserService = connectedUserService;
        this.connectionDefinitionService = connectionDefinitionService;
        this.connectionFacade = connectionFacade;
        this.connectionOwnershipExemption = connectionOwnershipExemption;
        this.connectionService = connectionService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceService = integrationInstanceService;
        this.permissionService = permissionService;
        this.tagService = tagService;
        this.triggerSubscriptionManager = triggerSubscriptionManager;
    }

    @Override
    @Audited(event = ConnectionAuditEvents.CONNECTION_CREATED, data = {
        @AuditData(key = "connectionId", value = "#result"),
        @AuditData(key = "connectedUserId", value = "#connectedUserId"),
        @AuditData(key = "name", value = "#connectionDTO.name"),
        @AuditData(key = "componentName", value = "#connectionDTO.componentName")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE') " +
        "or (isCurrentConnectedUser(#connectedUserId) and isConnectionDialogAllowed())")
    public long createConnectedUserConnection(long connectedUserId, ConnectionDTO connectionDTO) {
        long connectionId = connectionFacade.create(connectionDTO, PlatformType.EMBEDDED);

        connectedUserConnectionService.create(connectedUserId, connectionId);

        return connectionId;
    }

    @Override
    @Audited(event = ConnectionAuditEvents.CONNECTION_CREATED, data = {
        @AuditData(key = "connectionId", value = "#result"),
        @AuditData(key = "connectedUserId", value = "#connectedUserId"),
        @AuditData(key = "name", value = "#connectionDTO.name"),
        @AuditData(key = "componentName", value = "#connectionDTO.componentName")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public long createConnectedUserConnectionAsAdmin(long connectedUserId, ConnectionDTO connectionDTO) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        String externalId = connectedUser.getExternalId();

        if (externalId.length() > ConnectedUserConstants.MAX_EXTERNAL_ID_LENGTH) {
            throw new IllegalArgumentException(
                "Connected user id=%s has an externalId longer than %d characters and cannot own a connection"
                    .formatted(connectedUserId, ConnectedUserConstants.MAX_EXTERNAL_ID_LENGTH));
        }

        long connectionId = connectionFacade.create(connectionDTO, PlatformType.EMBEDDED);

        connectedUserConnectionService.create(connectedUserId, connectionId, SecurityUtils.getCurrentUserLogin());

        connectionService.reassignOwner(connectionId, externalId);

        return connectionId;
    }

    @Override
    @Audited(event = ConnectionAuditEvents.CONNECTION_DELETED, data = {
        @AuditData(key = "connectionId", value = "#connectionId"),
        @AuditData(key = "connectedUserId", value = "#connectedUserId")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public void deleteConnectedUserConnection(long connectedUserId, long connectionId) {
        requireOwned(connectedUserId, connectionId);

        connectionFacade.checkDeletable(connectionId);

        triggerSubscriptionManager.deleteByConnectionId(connectionId);

        connectionFacade.delete(
            connectionId, () -> connectedUserConnectionService.deleteByConnectionId(connectionId));
    }

    @Override
    @PreAuthorize("isCurrentConnectedUser(#connectedUserId)")
    public List<Tag> getConnectedUserConnectionTags(long connectedUserId) {
        Set<Long> ownedConnectionIds = getOwnedConnectionIds(connectedUserId);

        List<Long> tagIds = connectionService.getConnections(new ArrayList<>(ownedConnectionIds))
            .stream()
            .flatMap(connection -> CollectionUtils.stream(connection.getTagIds()))
            .distinct()
            .toList();

        return tagService.getTags(tagIds);
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public List<ConnectionDTO> getConnectedUserConnections(
        long connectedUserId, @Nullable String componentName, List<Long> connectionIds) {

        return withoutCredentialsUnlessManaged(
            connectedUserId,
            connectedUserConnectionReader.getConnections(connectedUserId, componentName, connectionIds));
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')")
    public List<ConnectionDTO> getConnectedUserConnectionsForAdmin(
        long connectedUserId, @Nullable String componentName, List<Long> connectionIds) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        List<ConnectionDTO> connectionDTOs = connectedUserConnectionReader.getConnections(
            connectedUser, componentName, connectionIds);

        Set<Long> listedConnectionIds = connectionDTOs.stream()
            .map(ConnectionDTO::id)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        Map<Long, ConnectionOrigin> connectionOrigins = getConnectionOrigins(connectedUser, listedConnectionIds);

        return connectionDTOs.stream()
            .map(connectionDTO -> isAdminEntered(connectionOrigins.get(connectionDTO.id()))
                ? connectionDTO
                : ConnectionDTO.builder(connectionDTO)
                    .authorizationParameters(null)
                    .baseUri(null)
                    .connectionParameters(null)
                    .parameters(null)
                    .build())
            .toList();
    }

    @Override
    @PreAuthorize("#externalUserId == authentication.name")
    public List<ConnectionDTO> getConnectedUserConnections(
        String externalUserId, Environment environment, @Nullable String componentName, List<Long> connectionIds) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        return connectedUserConnectionReader.getConnections(connectedUser, componentName, connectionIds);
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public List<ConnectionDTO> getConnections(
        Long connectedUserId, @Nullable String componentName, List<Long> connectionIds) {

        return withoutCredentialsUnlessManaged(
            connectedUserId,
            connectedUserConnectionReader.getConnections(connectedUserId, componentName, connectionIds));
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public Map<Long, ConnectionOrigin> getConnectionOrigins(long connectedUserId, Collection<Long> connectionIds) {
        return getConnectionOrigins(connectedUserService.getConnectedUser(connectedUserId), connectionIds);
    }

    @Override
    @Audited(event = ConnectionAuditEvents.CONNECTION_REAUTHORIZED, data = {
        @AuditData(key = "connectionId", value = "#connectionId"),
        @AuditData(key = "connectedUserId", value = "#connectedUserId")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public void reauthorizeConnectedUserConnection(long connectedUserId, long connectionId, Map<String, ?> parameters) {
        ConnectionDTO connectionDTO = requireOwned(connectedUserId, connectionId);

        connectionFacade.replaceAuthorizationParameters(
            connectionId, withIntegrationCredentials(connectedUserId, connectionDTO, parameters));
    }

    @Override
    @Audited(event = ConnectionAuditEvents.CONNECTION_CREDENTIALS_UPDATED, data = {
        @AuditData(key = "connectionId", value = "#connectionId"),
        @AuditData(key = "connectedUserId", value = "#connectedUserId")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public void updateConnectedUserConnectionCredentials(
        long connectedUserId, long connectionId, Map<String, ?> parameters, int version) {

        Map<Long, ConnectionOrigin> connectionOrigins = getConnectionOrigins(
            connectedUserService.getConnectedUser(connectedUserId), List.of(connectionId));

        if (connectionOrigins.get(connectionId) != ConnectionOrigin.PROVISIONED) {
            throw new NoSuchElementException("Connection id=%s not found".formatted(connectionId));
        }

        ConnectionDTO connectionDTO = requireOwned(connectedUserId, connectionId);

        connectionFacade.updateCredentials(
            connectionId, withIntegrationCredentials(connectedUserId, connectionDTO, parameters), version);
    }

    @Override
    @PreAuthorize("isCurrentConnectedUser(#connectedUserId)")
    public void updateConnectedUserConnectionTags(long connectedUserId, long connectionId, List<Tag> tags) {
        requireOwned(connectedUserId, connectionId);

        connectionFacade.update(connectionId, tags);
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public void updateIntegrationInstanceConnectionCredentials(
        long connectedUserId, long connectionId, Map<String, ?> parameters, int version) {

        requireProvisionedIntegrationInstanceConnection(connectedUserId, connectionId);

        ConnectionDTO connectionDTO = requireOwned(connectedUserId, connectionId);

        connectionFacade.updateCredentials(
            connectionId, withIntegrationCredentials(connectedUserId, connectionDTO, parameters), version);
    }

    @Override
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW') " +
        "or isCurrentConnectedUser(#connectedUserId)")
    public Set<Long> getOwnedConnectionIds(long connectedUserId) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        return connectedUserConnectionMembership.getOwnedConnectionIds(
            connectedUser.getId(), connectedUser.getEnvironment());
    }

    @Override
    @PreAuthorize("#externalUserId == authentication.name")
    public Set<Long> getOwnedConnectionIds(String externalUserId, Environment environment) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        return getOwnedConnectionIds(connectedUser.getId());
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('CONNECTION_VIEW') or isConnectedUser()")
    public Set<Long> getSharedConnectionIds() {
        return connectedUserConnectionService.getSharedConnectionIds();
    }

    private Map<Long, ConnectionOrigin> getConnectionOrigins(
        ConnectedUser connectedUser, Collection<Long> connectionIds) {

        Map<Long, ConnectionOrigin> connectionOrigins = new HashMap<>();

        if (connectionIds.isEmpty()) {
            return connectionOrigins;
        }

        Set<Long> ownedConnectionIds = new HashSet<>(
            connectedUserConnectionService.getConnectionIds(connectedUser.getId()));
        Set<Long> provisionedConnectionIds = new HashSet<>(
            connectedUserConnectionService.getProvisionedConnectionIdsIn(new HashSet<>(connectionIds)));

        for (IntegrationInstance integrationInstance : integrationInstanceService
            .getConnectedUserIntegrationInstances(connectedUser.getId(), connectedUser.getEnvironment())) {

            ownedConnectionIds.add(integrationInstance.getConnectionId());

            if (integrationInstance.getProvisionedBy() != null) {
                provisionedConnectionIds.add(integrationInstance.getConnectionId());
            }
        }

        Set<Long> sharedConnectionIds = connectedUserConnectionService.getSharedConnectionIds();

        for (Long connectionId : connectionIds) {
            if (ownedConnectionIds.contains(connectionId)) {
                connectionOrigins.put(
                    connectionId,
                    provisionedConnectionIds.contains(connectionId)
                        ? ConnectionOrigin.PROVISIONED : ConnectionOrigin.SELF_SERVE);
            } else if (sharedConnectionIds.contains(connectionId)) {
                connectionOrigins.put(connectionId, ConnectionOrigin.INTERNAL);
            }
        }

        return connectionOrigins;
    }

    private static boolean isAdminEntered(@Nullable ConnectionOrigin connectionOrigin) {
        return connectionOrigin == ConnectionOrigin.INTERNAL || connectionOrigin == ConnectionOrigin.PROVISIONED;
    }

    private void requireProvisionedIntegrationInstanceConnection(long connectedUserId, long connectionId) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(connectedUserId, connectedUser.getEnvironment());

        boolean provisioned = integrationInstances.stream()
            .anyMatch(integrationInstance -> integrationInstance.getConnectionId() == connectionId &&
                integrationInstance.getProvisionedBy() != null);

        if (!provisioned) {
            throw new NoSuchElementException("Connection id=%s not found".formatted(connectionId));
        }
    }

    private List<ConnectionDTO> withoutCredentialsUnlessManaged(
        long connectedUserId, List<ConnectionDTO> connectionDTOs) {

        boolean currentConnectedUser = ConnectedUserAuthentications.fetchCurrent()
            .map(connectedUserAuthentication -> connectedUserAuthentication.connectedUserId() == connectedUserId)
            .orElse(false);

        if (currentConnectedUser) {
            return connectionDTOs;
        }

        if (!permissionService.hasResourceScope(connectedUserId, "ConnectedUser", "CONNECTED_USER_MANAGE")) {
            return CollectionUtils.map(connectionDTOs, ConnectionDTO::withoutCredentials);
        }

        return CollectionUtils.map(
            connectionDTOs,
            connectionDTO -> isMemberCreated(connectionDTO) ? connectionDTO : connectionDTO.withoutCredentials());
    }

    private boolean isMemberCreated(ConnectionDTO connectionDTO) {
        return ConnectionSecrets.isCurrentUserCreator(connectionDTO.createdBy()) &&
            !connectionOwnershipExemption.isConnectedUserOwned(
                Objects.requireNonNull(connectionDTO.id(), "connection id"));
    }

    private ConnectionDTO requireOwned(long connectedUserId, long connectionId) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        Set<Long> ownedConnectionIds = connectedUserConnectionMembership.getOwnedConnectionIds(
            connectedUser.getId(), connectedUser.getEnvironment());

        List<ConnectionDTO> ownedConnectionDTOs = connectionFacade.getConnections(
            new ArrayList<>(ownedConnectionIds), PlatformType.EMBEDDED);

        return ownedConnectionDTOs.stream()
            .filter(connectionDTO -> Objects.equals(connectionDTO.id(), connectionId))
            .findFirst()
            .orElseThrow(() -> new NoSuchElementException("Connection id=%s not found".formatted(connectionId)));
    }

    private Map<String, ?> withIntegrationCredentials(
        long connectedUserId, ConnectionDTO connectionDTO, Map<String, ?> parameters) {

        long connectionId = Objects.requireNonNull(connectionDTO.id(), "connection id");

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        Optional<IntegrationInstance> integrationInstanceOptional = integrationInstanceService
            .getConnectedUserIntegrationInstances(connectedUserId, connectedUser.getEnvironment())
            .stream()
            .filter(integrationInstance -> integrationInstance.getConnectionId() == connectionId)
            .findFirst();

        if (integrationInstanceOptional.isEmpty()) {
            if (log.isDebugEnabled()) {
                log.debug(
                    "Connection id={} of connected user id={} is not backed by an integration instance, " +
                        "reauthorizing without the integration configuration credentials",
                    connectionId, connectedUserId);
            }

            return parameters;
        }

        IntegrationInstance integrationInstance = integrationInstanceOptional.get();

        IntegrationInstanceConfiguration integrationInstanceConfiguration = integrationInstanceConfigurationService
            .getIntegrationInstanceConfiguration(integrationInstance.getIntegrationInstanceConfigurationId());

        List<String> authorizationPropertyNames = getAuthorizationPropertyNames(connectionDTO);

        Map<String, ?> connectionParameters = integrationInstanceConfiguration.getConnectionParameters();

        Map<String, Object> mergedParameters = new HashMap<>();

        for (Map.Entry<String, ?> connectionParameterEntry : connectionParameters.entrySet()) {
            if (authorizationPropertyNames.contains(connectionParameterEntry.getKey())) {
                mergedParameters.put(connectionParameterEntry.getKey(), connectionParameterEntry.getValue());
            }
        }

        mergedParameters.putAll(parameters);

        return mergedParameters;
    }

    private List<String> getAuthorizationPropertyNames(ConnectionDTO connectionDTO) {
        ConnectionDefinition connectionDefinition = connectionDefinitionService.getConnectionConnectionDefinition(
            connectionDTO.componentName(), connectionDTO.connectionVersion());

        return connectionDefinition.getAuthorizations()
            .stream()
            .flatMap(authorization -> CollectionUtils.stream(authorization.getProperties()))
            .map(BaseProperty::getName)
            .toList();
    }
}
