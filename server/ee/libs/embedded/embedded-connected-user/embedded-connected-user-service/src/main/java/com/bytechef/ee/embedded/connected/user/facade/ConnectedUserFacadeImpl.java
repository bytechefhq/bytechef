/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.facade;

import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationInstanceFacade;
import com.bytechef.ee.embedded.configuration.facade.TriggerSubscriptionFacade;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserConnectionService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.audit.ConnectedUserAuditEvents;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.dto.ConnectedUserDTO;
import com.bytechef.ee.embedded.connected.user.dto.ConnectedUserImportResultDTO;
import com.bytechef.ee.embedded.connected.user.dto.ConnectedUserImportResultDTO.RejectedRow;
import com.bytechef.ee.embedded.connected.user.facade.ConnectedUserCsvParser.ParsedConnectedUsers;
import com.bytechef.ee.embedded.connected.user.facade.ConnectedUserCsvParser.ParsedRow;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserServiceImpl;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ConnectedUserFacadeImpl implements ConnectedUserFacade {

    private final ConnectedUserConnectionService connectedUserConnectionService;
    private final ConnectedUserProjectFacade connectedUserProjectFacade;
    private final ConnectedUserService connectedUserService;
    private final ConnectionFacade connectionFacade;
    private final ConnectionService connectionService;
    private final EnvironmentService environmentService;
    private final IntegrationInstanceFacade integrationInstanceFacade;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationService integrationService;
    private final TriggerSubscriptionFacade triggerSubscriptionFacade;

    @SuppressFBWarnings("EI")
    public ConnectedUserFacadeImpl(
        ConnectedUserConnectionService connectedUserConnectionService,
        ConnectedUserProjectFacade connectedUserProjectFacade, ConnectedUserService connectedUserService,
        ConnectionFacade connectionFacade, ConnectionService connectionService, EnvironmentService environmentService,
        IntegrationInstanceFacade integrationInstanceFacade,
        IntegrationInstanceService integrationInstanceService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationService integrationService, TriggerSubscriptionFacade triggerSubscriptionFacade) {

        this.connectedUserConnectionService = connectedUserConnectionService;
        this.connectedUserProjectFacade = connectedUserProjectFacade;
        this.connectedUserService = connectedUserService;
        this.connectionFacade = connectionFacade;
        this.connectionService = connectionService;
        this.environmentService = environmentService;
        this.integrationInstanceFacade = integrationInstanceFacade;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationService = integrationService;
        this.triggerSubscriptionFacade = triggerSubscriptionFacade;
    }

    @Override
    @Audited(event = ConnectedUserAuditEvents.CONNECTED_USER_CREATED, data = {
        @AuditData(key = "connectedUserId", value = "#result?.id"),
        @AuditData(key = "externalId", value = "#externalId"),
        @AuditData(key = "environment", value = "#environment")
    })
    @PreAuthorize("hasEmbeddedScopeInEnvironment('CONNECTED_USER_MANAGE', #environment)")
    public ConnectedUserDTO createConnectedUser(
        String externalId, Environment environment, @Nullable String name, @Nullable String email,
        @Nullable Map<String, String> metadata) {

        ConnectedUser connectedUser = connectedUserService.createConnectedUser(
            externalId, environment, name, email, metadata);

        return getConnectedUserDTO(connectedUser.getId());
    }

    @Override
    @Audited(event = ConnectedUserAuditEvents.CONNECTED_USERS_IMPORTED, data = {
        @AuditData(key = "environment", value = "#environment"),
        @AuditData(key = "createdCount", value = "#result?.createdCount"),
        @AuditData(key = "skippedCount", value = "#result?.skippedCount"),
        @AuditData(key = "rejectedCount", value = "#result?.rejectedCount")
    })
    @PreAuthorize("hasEmbeddedScopeInEnvironment('CONNECTED_USER_MANAGE', #environment)")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ConnectedUserImportResultDTO importConnectedUsers(Environment environment, InputStream csvInputStream) {
        ParsedConnectedUsers parsedConnectedUsers = ConnectedUserCsvParser.parse(csvInputStream);

        int createdCount = 0;
        List<String> skippedExternalIds = new ArrayList<>();
        List<RejectedRow> rejectedRows = new ArrayList<>();
        Set<String> seenExternalIds = new HashSet<>();

        for (ParsedRow parsedRow : parsedConnectedUsers.rows()) {
            if (parsedRow.rejectionReason() != null) {
                rejectedRows.add(new RejectedRow(parsedRow.rowNumber(), parsedRow.rejectionReason()));

                continue;
            }

            String externalId = parsedRow.externalId();

            try {
                ConnectedUserServiceImpl.validateExternalId(externalId);
            } catch (IllegalArgumentException illegalArgumentException) {
                rejectedRows.add(new RejectedRow(parsedRow.rowNumber(), illegalArgumentException.getMessage()));

                continue;
            }

            if (seenExternalIds.contains(externalId) ||
                connectedUserService.fetchConnectedUser(externalId, environment)
                    .isPresent()) {

                skippedExternalIds.add(externalId);

                continue;
            }

            try {
                connectedUserService.createConnectedUser(
                    externalId, environment, parsedRow.name(), parsedRow.email(), parsedRow.metadata());

                seenExternalIds.add(externalId);

                createdCount++;
            } catch (IllegalArgumentException illegalArgumentException) {
                Optional<ConnectedUser> concurrentlyCreatedConnectedUser = connectedUserService.fetchConnectedUser(
                    externalId, environment);

                if (concurrentlyCreatedConnectedUser.isPresent()) {
                    skippedExternalIds.add(externalId);
                } else {
                    rejectedRows.add(new RejectedRow(parsedRow.rowNumber(), illegalArgumentException.getMessage()));
                }
            }
        }

        return new ConnectedUserImportResultDTO(createdCount, skippedExternalIds, rejectedRows);
    }

    @Override
    @Audited(event = ConnectedUserAuditEvents.CONNECTED_USER_UPDATED, data = {
        @AuditData(key = "connectedUserId", value = "#id"),
        @AuditData(key = "externalId", value = "#result?.externalId")
    })
    @PreAuthorize("hasPermission(#id, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public ConnectedUserDTO updateConnectedUser(
        long id, @Nullable String name, @Nullable String email, @Nullable Map<String, String> metadata, int version) {

        ConnectedUser connectedUser = connectedUserService.updateConnectedUser(id, name, email, metadata, version);

        return getConnectedUserDTO(connectedUser.getId());
    }

    @Override
    @Audited(event = ConnectedUserAuditEvents.CONNECTED_USER_DELETED, data = {
        @AuditData(key = "connectedUserId", value = "#id")
    })
    @PreAuthorize("hasPermission(#id, 'ConnectedUser', 'CONNECTED_USER_DELETE')")
    public void deleteConnectedUser(long id) {
        Set<Long> connectionIds = new LinkedHashSet<>(connectedUserConnectionService.getConnectionIds(id));

        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(id);

        for (IntegrationInstance integrationInstance : integrationInstances) {
            connectionIds.add(integrationInstance.getConnectionId());
        }

        for (long connectionId : connectionIds) {
            connectionFacade.checkDeletable(connectionId);
        }

        triggerSubscriptionFacade.deleteConnectedUserTriggerSubscriptions(id);

        for (IntegrationInstance integrationInstance : integrationInstances) {
            integrationInstanceFacade.deleteIntegrationInstance(integrationInstance.getId());
        }

        AutomationAuthorizationContext
            .runSkippingChecks(() -> connectedUserProjectFacade.deleteConnectedUserProjects(id));

        for (long connectionId : connectedUserConnectionService.getConnectionIds(id)) {
            connectionFacade.delete(
                connectionId, () -> connectedUserConnectionService.deleteByConnectionId(connectionId));
        }

        connectedUserService.deleteConnectedUser(id);
    }

    @Override
    @Audited(event = ConnectedUserAuditEvents.CONNECTED_USER_ENABLED_UPDATED, data = {
        @AuditData(key = "connectedUserId", value = "#id"),
        @AuditData(key = "enabled", value = "#enable")
    })
    @PreAuthorize("hasPermission(#id, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public void enableConnectedUser(long id, boolean enable) {
        if (!enable) {
            triggerSubscriptionFacade.disableConnectedUserTriggerSubscriptions(
                id, TriggerSubscriptionDisableReason.CONNECTED_USER_DISABLED);
        }

        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(id);

        for (IntegrationInstance integrationInstance : integrationInstances) {
            if (integrationInstance.isEnabled()) {
                integrationInstanceFacade.enableIntegrationInstanceWorkflowTriggers(
                    integrationInstance.getId(), enable);
            }
        }

        connectedUserService.enableConnectedUser(id, enable);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#id, 'ConnectedUser', 'CONNECTED_USER_VIEW')")
    public ConnectedUserDTO getConnectedUserDTO(long id) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(id);

        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(id);

        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations =
            integrationInstanceConfigurationService.getIntegrationInstanceConfigurations(
                CollectionUtils.map(integrationInstances, IntegrationInstance::getIntegrationInstanceConfigurationId));

        List<Integration> integrations = integrationService.getIntegrations(
            CollectionUtils.map(integrationInstanceConfigurations, IntegrationInstanceConfiguration::getIntegrationId));

        return createConnectedUserDTO(
            connectedUser, integrationInstances, integrationInstanceConfigurations, integrations);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasPermission(#id, 'ConnectedUser', 'CONNECTED_USER_VIEW')")
    public ConnectedUser getConnectedUser(long id) {
        return connectedUserService.getConnectedUser(id);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)")
    public Page<ConnectedUserDTO> getConnectedUserDTOs(
        Long environmentId, String search, CredentialStatus credentialStatus, LocalDate createDateFrom,
        LocalDate createDateTo, Long integrationId, int pageNumber) {

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        Page<ConnectedUser> connectedUsers = connectedUserService.getConnectedUsers(
            environment, search, credentialStatus, createDateFrom, createDateTo, integrationId, pageNumber);

        Stream<ConnectedUser> stream = connectedUsers.stream();

        List<IntegrationInstance> integrationInstances = integrationInstanceService
            .getConnectedUserIntegrationInstances(CollectionUtils.map(stream.toList(), ConnectedUser::getId));

        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations =
            integrationInstanceConfigurationService.getIntegrationInstanceConfigurations(
                CollectionUtils.map(integrationInstances, IntegrationInstance::getIntegrationInstanceConfigurationId));

        List<Integration> integrations = integrationService.getIntegrations(
            CollectionUtils.map(integrationInstanceConfigurations, IntegrationInstanceConfiguration::getIntegrationId));

        return connectedUsers.map(connectedUser -> createConnectedUserDTO(
            connectedUser,
            CollectionUtils.filter(
                integrationInstances,
                integrationInstance -> Objects.equals(
                    integrationInstance.getConnectedUserId(), connectedUser.getId())),
            integrationInstanceConfigurations, integrations));
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)")
    public Page<ConnectedUser> getConnectedUsers(
        Long environmentId, String name, LocalDate createDateFrom, LocalDate createDateTo, Long integrationId,
        int pageNumber) {

        Environment environment = environmentId == null ? null : environmentService.getEnvironment(environmentId);

        return connectedUserService.getConnectedUsers(
            environment, name, null, createDateFrom, createDateTo, integrationId, pageNumber);
    }

    private ConnectedUserDTO createConnectedUserDTO(
        ConnectedUser connectedUser, List<IntegrationInstance> integrationInstances,
        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations, List<Integration> integrations) {

        return new ConnectedUserDTO(
            connectedUser,
            CollectionUtils.map(
                integrationInstances,
                integrationInstance -> {
                    Optional<Connection> connectionOptional = connectionService.fetchConnection(
                        integrationInstance.getConnectionId());
                    IntegrationInstanceConfiguration integrationInstanceConfiguration =
                        getIntegrationInstanceConfiguration(
                            integrationInstance, integrationInstanceConfigurations);

                    return new ConnectedUserDTO.IntegrationInstance(
                        getComponentName(integrationInstance, integrationInstanceConfigurations, integrations),
                        connectionOptional.map(Connection::getCredentialStatus)
                            .orElse(Connection.CredentialStatus.INVALID),
                        integrationInstance.isEnabled(),
                        Validate.notNull(integrationInstance.getId(), "id"),
                        integrationInstanceConfiguration.getIntegrationId(), integrationInstanceConfiguration.getId(),
                        integrationInstanceConfiguration.getIntegrationVersion(),
                        integrationInstance.getConnectionId(), integrationInstance.getProvisionedBy() != null,
                        integrationInstance.getProvisionedBy());
                }));
    }

    private String getComponentName(
        IntegrationInstance integrationInstance,
        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations, List<Integration> integrations) {

        return CollectionUtils.getFirstFilter(
            integrations,
            integration -> {
                IntegrationInstanceConfiguration integrationInstanceConfiguration =
                    getIntegrationInstanceConfiguration(
                        integrationInstance, integrationInstanceConfigurations);

                return Objects.equals(integrationInstanceConfiguration.getIntegrationId(), integration.getId());
            },
            Integration::getComponentName);
    }

    private static IntegrationInstanceConfiguration getIntegrationInstanceConfiguration(
        IntegrationInstance integrationInstance,
        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations) {

        return CollectionUtils.getFirst(
            integrationInstanceConfigurations,
            curIntegrationInstanceConfiguration -> Objects.equals(
                curIntegrationInstanceConfiguration.getId(),
                integrationInstance.getIntegrationInstanceConfigurationId()));
    }
}
