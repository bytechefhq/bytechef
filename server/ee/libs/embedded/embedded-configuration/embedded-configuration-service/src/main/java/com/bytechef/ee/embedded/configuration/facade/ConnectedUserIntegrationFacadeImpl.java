/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationComponent;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.ai.mcp.facade.McpIntegrationInstanceRowFacade;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.audit.IntegrationAuditEvents;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfiguration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceConfigurationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstanceWorkflow;
import com.bytechef.ee.embedded.configuration.domain.IntegrationWorkflow;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserIntegrationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.IntegrationInstanceConfigurationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionIntegrationInstanceWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ProvisionableIntegrationDTO;
import com.bytechef.ee.embedded.configuration.exception.EmbeddedIntegrationNotVisibleException;
import com.bytechef.ee.embedded.configuration.exception.IntegrationInstanceConfigurationErrorType;
import com.bytechef.ee.embedded.configuration.security.EmbeddedPermissionEvaluator;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationServiceImpl;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.ee.embedded.connected.user.constant.ConnectedUserConstants;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.component.domain.Authorization;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.OAuth2AuthorizationParameters;
import com.bytechef.platform.component.domain.PropertyGroup;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.util.OAuth2DiscoveryUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowInput;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.facade.OAuth2ParametersFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.oauth2.exception.OAuth2ErrorType;
import com.bytechef.platform.oauth2.service.OAuth2Service;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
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
public class ConnectedUserIntegrationFacadeImpl implements ConnectedUserIntegrationFacade {

    private static final int MAX_CONNECTION_NAME_LENGTH = 100;

    private static final Logger log = LoggerFactory.getLogger(ConnectedUserIntegrationFacadeImpl.class);

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectedUserService connectedUserService;
    private final ConnectedUserWorkflowWebhookUrlResolver connectedUserWorkflowWebhookUrlResolver;
    private final ConnectionFacade connectionFacade;
    private final ConnectionService connectionService;
    private final EmbeddedPermissionEvaluator embeddedPermissionEvaluator;
    private final IntegrationInstanceConfigurationDTOAssembler integrationInstanceConfigurationDTOAssembler;
    private final IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService;
    private final IntegrationInstanceConnectionCleanup integrationInstanceConnectionCleanup;
    private final IntegrationInstanceDataStorageCleanup integrationInstanceDataStorageCleanup;
    private final IntegrationInstanceJobCleanup integrationInstanceJobCleanup;
    private final IntegrationInstanceFacade integrationInstanceFacade;
    private final IntegrationInstanceService integrationInstanceService;
    private final IntegrationService integrationService;
    private final McpComponentService mcpComponentService;
    private final McpIntegrationComponentService mcpIntegrationComponentService;
    private final McpIntegrationInstanceConfigurationService mcpIntegrationInstanceConfigurationService;
    private final McpIntegrationInstanceConfigurationWorkflowService mcpIntegrationInstanceConfigurationWorkflowService;
    private final McpIntegrationInstanceRowFacade mcpIntegrationInstanceRowFacade;
    private final McpIntegrationInstanceToolService mcpIntegrationInstanceToolService;
    private final McpIntegrationInstanceWorkflowService mcpIntegrationInstanceWorkflowService;
    private final McpServerService mcpServerService;
    private final McpToolService mcpToolService;
    private final OAuth2ParametersFacade oAuth2ParametersFacade;
    private final OAuth2Service oAuth2Service;
    private final IntegrationInstanceWorkflowService integrationInstanceWorkflowService;
    private final IntegrationWorkflowService integrationWorkflowService;
    private final TriggerSubscriptionManager triggerSubscriptionManager;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public ConnectedUserIntegrationFacadeImpl(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, ConnectedUserService connectedUserService,
        ConnectedUserWorkflowWebhookUrlResolver connectedUserWorkflowWebhookUrlResolver,
        ConnectionFacade connectionFacade, ConnectionService connectionService,
        EmbeddedPermissionEvaluator embeddedPermissionEvaluator,
        IntegrationInstanceConfigurationDTOAssembler integrationInstanceConfigurationDTOAssembler,
        IntegrationInstanceConfigurationFacade integrationInstanceConfigurationFacade,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceConnectionCleanup integrationInstanceConnectionCleanup,
        IntegrationInstanceDataStorageCleanup integrationInstanceDataStorageCleanup,
        IntegrationInstanceJobCleanup integrationInstanceJobCleanup,
        IntegrationInstanceFacade integrationInstanceFacade, IntegrationInstanceService integrationInstanceService,
        IntegrationService integrationService, McpComponentService mcpComponentService,
        McpIntegrationComponentService mcpIntegrationComponentService,
        McpIntegrationInstanceConfigurationService mcpIntegrationInstanceConfigurationService,
        McpIntegrationInstanceConfigurationWorkflowService mcpIntegrationInstanceConfigurationWorkflowService,
        McpIntegrationInstanceRowFacade mcpIntegrationInstanceRowFacade,
        McpIntegrationInstanceToolService mcpIntegrationInstanceToolService,
        McpIntegrationInstanceWorkflowService mcpIntegrationInstanceWorkflowService, McpServerService mcpServerService,
        McpToolService mcpToolService, OAuth2ParametersFacade oAuth2ParametersFacade, OAuth2Service oAuth2Service,
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService,
        IntegrationWorkflowService integrationWorkflowService, TriggerSubscriptionManager triggerSubscriptionManager,
        WorkflowService workflowService) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.connectedUserService = connectedUserService;
        this.connectedUserWorkflowWebhookUrlResolver = connectedUserWorkflowWebhookUrlResolver;
        this.connectionFacade = connectionFacade;
        this.connectionService = connectionService;
        this.embeddedPermissionEvaluator = embeddedPermissionEvaluator;
        this.integrationInstanceConfigurationDTOAssembler = integrationInstanceConfigurationDTOAssembler;
        this.integrationInstanceConfigurationFacade = integrationInstanceConfigurationFacade;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationInstanceConfigurationWorkflowService = integrationInstanceConfigurationWorkflowService;
        this.integrationInstanceConnectionCleanup = integrationInstanceConnectionCleanup;
        this.integrationInstanceDataStorageCleanup = integrationInstanceDataStorageCleanup;
        this.integrationInstanceJobCleanup = integrationInstanceJobCleanup;
        this.integrationInstanceFacade = integrationInstanceFacade;
        this.integrationInstanceService = integrationInstanceService;
        this.integrationService = integrationService;
        this.mcpComponentService = mcpComponentService;
        this.mcpIntegrationComponentService = mcpIntegrationComponentService;
        this.mcpIntegrationInstanceConfigurationService = mcpIntegrationInstanceConfigurationService;
        this.mcpIntegrationInstanceConfigurationWorkflowService = mcpIntegrationInstanceConfigurationWorkflowService;
        this.mcpIntegrationInstanceRowFacade = mcpIntegrationInstanceRowFacade;
        this.mcpIntegrationInstanceToolService = mcpIntegrationInstanceToolService;
        this.mcpIntegrationInstanceWorkflowService = mcpIntegrationInstanceWorkflowService;
        this.mcpServerService = mcpServerService;
        this.mcpToolService = mcpToolService;
        this.oAuth2ParametersFacade = oAuth2ParametersFacade;
        this.oAuth2Service = oAuth2Service;
        this.integrationInstanceWorkflowService = integrationInstanceWorkflowService;
        this.integrationWorkflowService = integrationWorkflowService;
        this.triggerSubscriptionManager = triggerSubscriptionManager;
        this.workflowService = workflowService;
    }

    @Override
    public IntegrationInstance createIntegrationInstance(
        String externalUserId, long integrationId, @Nullable String connectionName,
        Map<String, Object> connectionParameters, Environment environment) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        Integration integration = integrationService.getIntegration(integrationId);

        validateIntegrationVisible(integration, connectedUser);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = getSelfServeConfiguration(
            integrationId, environment, connectedUser);

        return createIntegrationInstance(
            connectedUser, integration, integrationInstanceConfiguration, connectionName, connectionParameters);
    }

    private IntegrationInstanceConfiguration getSelfServeConfiguration(
        long integrationId, Environment environment, ConnectedUser connectedUser) {

        return integrationInstanceConfigurationService
            .getEnabledIntegrationInstanceConfigurations(integrationId, environment)
            .stream()
            .filter(
                integrationInstanceConfiguration -> embeddedPermissionEvaluator.evaluate(
                    integrationInstanceConfiguration.getPermissionExpression(), connectedUser))
            .max(IntegrationInstanceConfigurationServiceImpl.SELF_SERVE_ORDER)
            .orElseThrow(() -> new ConfigurationException(
                "No integration instance configuration of integration id=%s is available to the connected user"
                    .formatted(integrationId),
                IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_NOT_FOUND));
    }

    private IntegrationInstance createIntegrationInstance(
        ConnectedUser connectedUser, Integration integration,
        IntegrationInstanceConfiguration integrationInstanceConfiguration, @Nullable String connectionName,
        Map<String, Object> connectionParameters) {

        long connectionId = createConnection(
            connectedUser, integration, integrationInstanceConfiguration, connectionName, connectionParameters);

        IntegrationInstance integrationInstance = integrationInstanceService.create(
            connectedUser.getId(), connectionId, integrationInstanceConfiguration.getId());

        long integrationInstanceId = integrationInstance.getId();

        ConnectedUserAuthentications.fetchCurrentMcpServerId()
            .ifPresentOrElse(
                mcpServerId -> mcpIntegrationInstanceRowFacade.addMissingRowsForIntegrationInstance(
                    integrationInstanceId, mcpServerId),
                () -> mcpIntegrationInstanceRowFacade.addMissingRowsForIntegrationInstance(integrationInstanceId));

        return integrationInstance;
    }

    @Override
    public void deleteIntegrationInstance(String externalUserId, long integrationInstanceId) {
        IntegrationInstance integrationInstance = integrationInstanceService.getIntegrationInstance(
            integrationInstanceId);

        IntegrationInstanceConfiguration integrationInstanceConfiguration = integrationInstanceConfigurationService
            .getIntegrationInstanceConfiguration(integrationInstance.getIntegrationInstanceConfigurationId());

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(
            externalUserId, integrationInstanceConfiguration.getEnvironment());

        if (!Objects.equals(integrationInstance.getConnectedUserId(), connectedUser.getId())) {
            throw new AccessDeniedException(
                "Integration instance " + integrationInstanceId + " is not owned by the connected user");
        }

        triggerSubscriptionManager.disableByIntegrationInstanceId(
            integrationInstanceId, TriggerSubscriptionDisableReason.INTEGRATION_INSTANCE_DELETED);

        if (integrationInstance.isEnabled()) {
            disableIntegrationInstanceWorkflows(integrationInstanceId);
        }

        integrationInstanceJobCleanup.deleteJobs(List.of(integrationInstanceId));

        integrationInstanceDataStorageCleanup.deleteAfterCommit(integrationInstanceId);

        integrationInstanceWorkflowService.deleteByIntegrationInstanceId(integrationInstanceId);

        integrationInstanceService.delete(integrationInstanceId);

        integrationInstanceConnectionCleanup.deleteOrKeepForConnectedUser(
            connectedUser.getId(), integrationInstance.getConnectionId());
    }

    @Override
    @Transactional(readOnly = true)
    public ConnectedUserIntegrationDTO getConnectedUserIntegration(
        String externalUserId, long integrationId, boolean enabled, Environment environment) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO =
            integrationInstanceConfigurationFacade.getIntegrationInstanceConfigurationIntegration(
                integrationId, enabled, environment, connectedUser);

        IntegrationDTO integrationDTO = integrationInstanceConfigurationDTO.integration();

        if (!isIntegrationVisible(integrationDTO, connectedUser)) {
            throw new EmbeddedIntegrationNotVisibleException(integrationId);
        }

        Set<Long> enabledEmbeddedMcpServerIds = getEnabledEmbeddedMcpServerIds();
        Set<Long> enabledEmbeddedMcpToolIds = getEnabledEmbeddedMcpToolIds(enabledEmbeddedMcpServerIds);

        List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows = getMcpWorkflows(
            integrationId, connectedUser, enabledEmbeddedMcpServerIds);

        IntegrationInstanceConfigurationDTO filteredConfiguration =
            filterWorkflows(integrationInstanceConfigurationDTO, connectedUser, mcpWorkflows);

        List<IntegrationInstance> integrationInstances = getIntegrationInstances(
            connectedUser, integrationDTO, environment);

        ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
            integrationDTO.componentName(), integrationDTO.componentVersion());

        ConnectionDefinition connectionDefinition = Objects.requireNonNull(componentDefinition.getConnection());

        Map<Long, IntegrationInstanceConfigurationDTO> integrationInstanceConfigurationsById =
            getInstanceConfigurations(integrationInstances, filteredConfiguration, connectedUser, mcpWorkflows);

        Map<Long, ConnectedUserIntegrationDTO.ConnectionConfig> connectionConfigsById = new HashMap<>();

        for (IntegrationInstanceConfigurationDTO instanceConfiguration : integrationInstanceConfigurationsById
            .values()) {

            ConnectedUserIntegrationDTO.ConnectionConfig connectionConfig = getConnectionConfig(
                integrationDTO, connectionDefinition, instanceConfiguration);

            if (connectionConfig != null) {
                connectionConfigsById.put(instanceConfiguration.id(), connectionConfig);
            }
        }

        Authorization authorization = getAuthorization(
            connectionDefinition, integrationInstanceConfigurationDTO, integrationDTO.componentName());

        List<Connection> connections = connectionService.getConnections(
            integrationInstances.stream()
                .map(IntegrationInstance::getConnectionId)
                .toList());

        List<IntegrationInstanceWorkflow> integrationInstanceWorkflows = integrationInstanceWorkflowService
            .getIntegrationInstanceWorkflows(
                integrationInstances.stream()
                    .map(IntegrationInstance::getId)
                    .toList());

        OAuth2AuthorizationParameters oAuth2AuthorizationParameters = null;

        AuthorizationType authorizationType = authorization == null ? null : authorization.getType();

        if (authorizationType != null && StringUtils.startsWith(authorizationType.name(), "OAUTH2") &&
            !OAuth2DiscoveryUtils.runsDiscovery(
                authorization.isDiscovery(), integrationInstanceConfigurationDTO.connectionParameters())) {

            oAuth2AuthorizationParameters = getOAuth2AuthorizationParameters(
                integrationDTO.componentName(), connectionDefinition.getVersion(), integrationInstanceConfigurationDTO);
        }

        ConnectedUserIntegrationDTO connectedUserIntegrationDTO = new ConnectedUserIntegrationDTO(
            authorization, connections, filteredConfiguration, integrationInstances,
            integrationInstanceWorkflows, integrationInstanceConfigurationsById, connectionConfigsById,
            oAuth2AuthorizationParameters,
            oAuth2Service.getRedirectUri());

        connectedUserIntegrationDTO = connectedUserIntegrationDTO.withMcp(
            getMcpTools(
                Objects.requireNonNull(integrationDTO.id()), integrationDTO.componentName(),
                enabledEmbeddedMcpServerIds),
            mcpWorkflows,
            attachInstanceMcpData(
                connectedUserIntegrationDTO.integrationInstances(), connectedUser, enabledEmbeddedMcpServerIds,
                enabledEmbeddedMcpToolIds));

        return connectedUserIntegrationDTO.withStaticWebhookWorkflowUuids(
            getStaticWebhookWorkflowUuids(filteredConfiguration));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConnectedUserIntegrationDTO> getConnectedUserIntegrations(
        String externalUserId, boolean enabled, Environment environment) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(externalUserId, environment);

        Set<Long> enabledEmbeddedMcpServerIds = getEnabledEmbeddedMcpServerIds();
        Set<Long> enabledEmbeddedMcpToolIds = getEnabledEmbeddedMcpToolIds(enabledEmbeddedMcpServerIds);

        return integrationInstanceConfigurationFacade
            .getIntegrationInstanceConfigurationIntegrations(enabled, environment, connectedUser)
            .stream()
            .filter(integrationInstanceConfigurationDTO -> isIntegrationVisible(
                integrationInstanceConfigurationDTO.integration(), connectedUser))
            .map(integrationInstanceConfigurationDTO -> toConnectedUserIntegrationDTO(
                connectedUser, integrationInstanceConfigurationDTO, environment, enabledEmbeddedMcpServerIds,
                enabledEmbeddedMcpToolIds))
            .toList();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')")
    public List<ProvisionableIntegrationDTO> getProvisionableIntegrations(long connectedUserId) {
        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        Map<Long, List<IntegrationInstanceConfiguration>> integrationInstanceConfigurationsByIntegrationId =
            integrationInstanceConfigurationService
                .getIntegrationInstanceConfigurations(connectedUser.getEnvironment(), true)
                .stream()
                .collect(Collectors.groupingBy(
                    IntegrationInstanceConfiguration::getIntegrationId, LinkedHashMap::new, Collectors.toList()));

        List<ProvisionableIntegrationDTO> provisionableIntegrations = new ArrayList<>();

        for (List<IntegrationInstanceConfiguration> integrationInstanceConfigurations : integrationInstanceConfigurationsByIntegrationId
            .values()) {

            Integration integration = integrationService.getIntegration(
                integrationInstanceConfigurations.getFirst()
                    .getIntegrationId());

            if (!embeddedPermissionEvaluator.evaluate(integration.getPermissionExpression(), connectedUser)) {
                continue;
            }

            toProvisionableIntegrationDTO(connectedUser, integration, integrationInstanceConfigurations)
                .ifPresent(provisionableIntegrations::add);
        }

        return provisionableIntegrations;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @Audited(event = IntegrationAuditEvents.INTEGRATION_INSTANCE_PROVISIONED, data = {
        @AuditData(key = "connectedUserId", value = "#connectedUserId"),
        @AuditData(key = "integrationInstanceConfigurationId", value = "#integrationInstanceConfigurationId"),
        @AuditData(key = "integrationInstanceId", value = "#result")
    })
    @PreAuthorize("hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_MANAGE')")
    public long provisionIntegrationInstance(
        long connectedUserId, long integrationInstanceConfigurationId,
        @Nullable Map<String, Object> connectionParameters,
        @Nullable List<ProvisionIntegrationInstanceWorkflowDTO> workflows, @Nullable String provisionedBy) {

        ConnectedUser connectedUser = connectedUserService.getConnectedUser(connectedUserId);

        String externalId = connectedUser.getExternalId();

        if (externalId.length() > ConnectedUserConstants.MAX_EXTERNAL_ID_LENGTH) {
            throw new IllegalArgumentException(
                "Connected user id=%s has an externalId longer than %d characters and cannot own a connection"
                    .formatted(connectedUserId, ConnectedUserConstants.MAX_EXTERNAL_ID_LENGTH));
        }

        IntegrationInstanceConfiguration integrationInstanceConfiguration = integrationInstanceConfigurationService
            .getIntegrationInstanceConfiguration(integrationInstanceConfigurationId);

        if (integrationInstanceConfiguration.getEnvironment() != connectedUser.getEnvironment()) {
            throw new ConfigurationException(
                "Integration instance configuration id=%s does not exist in environment=%s".formatted(
                    integrationInstanceConfigurationId, connectedUser.getEnvironment()),
                IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_NOT_FOUND);
        }

        if (!integrationInstanceConfiguration.isEnabled()) {
            throw new ConfigurationException(
                "Integration instance configuration id=%s is disabled".formatted(integrationInstanceConfigurationId),
                IntegrationInstanceConfigurationErrorType.INSTANCE_CONFIGURATION_DISABLED);
        }

        Integration integration = integrationService.getIntegration(
            integrationInstanceConfiguration.getIntegrationId());

        validateIntegrationVisible(integration, connectedUser);

        Map<String, Map<String, Object>> inputsByWorkflowId = getProvisionedWorkflowInputs(
            connectedUser, integration, integrationInstanceConfiguration, workflows == null ? List.of() : workflows);

        long connectionId = createConnection(
            connectedUser, integration, integrationInstanceConfiguration, null,
            connectionParameters == null ? Map.of() : connectionParameters);

        IntegrationInstance integrationInstance = null;
        List<String> enableAttemptedWorkflowIds = new ArrayList<>();

        try {
            connectionService.updateCreatedBy(connectionId, connectedUser.getExternalId());

            integrationInstance = integrationInstanceService.create(
                connectedUser.getId(), connectionId, integrationInstanceConfiguration.getId(), provisionedBy);

            long integrationInstanceId = integrationInstance.getId();

            for (Map.Entry<String, Map<String, Object>> entry : inputsByWorkflowId.entrySet()) {
                integrationInstanceFacade.updateIntegrationInstanceWorkflow(
                    integrationInstanceId, entry.getKey(), entry.getValue());

                enableAttemptedWorkflowIds.add(entry.getKey());

                integrationInstanceFacade.enableIntegrationInstanceWorkflow(integrationInstanceId, entry.getKey(),
                    true);
            }

            mcpIntegrationInstanceRowFacade.addMissingRowsForIntegrationInstance(integrationInstanceId);

            return integrationInstanceId;
        } catch (RuntimeException exception) {
            removeProvisionedIntegrationInstance(
                integrationInstance, connectionId, enableAttemptedWorkflowIds, exception);

            throw exception;
        }
    }

    private long createConnection(
        ConnectedUser connectedUser, Integration integration,
        IntegrationInstanceConfiguration integrationInstanceConfiguration, @Nullable String connectionName,
        Map<String, Object> connectionParameters) {

        ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
            integration.getComponentName(), integration.getComponentVersion());

        ConnectionDefinition connectionDefinition = Objects.requireNonNull(componentDefinition.getConnection());

        Map<String, Object> mergedParameters = new HashMap<>(
            integrationInstanceConfiguration.getConnectionParameters());

        mergedParameters.putAll(connectionParameters);

        Environment environment = integrationInstanceConfiguration.getEnvironment();

        String uniqueConnectionName = getConnectionName(
            connectedUser.getId(), integration.getComponentName(),
            StringUtils.isBlank(connectionName)
                ? integrationInstanceConfiguration.getName()
                : StringUtils.truncate(connectionName.trim(), MAX_CONNECTION_NAME_LENGTH),
            environment);

        ConnectionDTO connectionDTO = ConnectionDTO.builder()
            .authorizationType(integrationInstanceConfiguration.getAuthorizationType())
            .componentName(integration.getComponentName())
            .connectionVersion(connectionDefinition.getVersion())
            .environmentId(environment.ordinal())
            .name(uniqueConnectionName)
            .parameters(mergedParameters)
            .tags(List.of())
            .build();

        return connectionFacade.create(connectionDTO, PlatformType.EMBEDDED);
    }

    private Map<String, Map<String, Object>> getProvisionedWorkflowInputs(
        ConnectedUser connectedUser, Integration integration,
        IntegrationInstanceConfiguration integrationInstanceConfiguration,
        List<ProvisionIntegrationInstanceWorkflowDTO> workflows) {

        List<IntegrationWorkflow> integrationWorkflows = integrationWorkflowService.getIntegrationWorkflows(
            integration.getId(), integrationInstanceConfiguration.getIntegrationVersion());

        Set<String> enabledConfigurationWorkflowIds = integrationInstanceConfigurationWorkflowService
            .getIntegrationInstanceConfigurationWorkflows(integrationInstanceConfiguration.getId())
            .stream()
            .filter(IntegrationInstanceConfigurationWorkflow::isEnabled)
            .map(IntegrationInstanceConfigurationWorkflow::getWorkflowId)
            .collect(Collectors.toSet());

        Map<String, Map<String, Object>> inputsByWorkflowId = new LinkedHashMap<>();

        for (ProvisionIntegrationInstanceWorkflowDTO workflow : workflows) {
            IntegrationWorkflow integrationWorkflow = integrationWorkflows.stream()
                .filter(curIntegrationWorkflow -> Objects.equals(
                    curIntegrationWorkflow.getUuidAsString(), workflow.workflowUuid()))
                .filter(curIntegrationWorkflow -> enabledConfigurationWorkflowIds.contains(
                    curIntegrationWorkflow.getWorkflowId()))
                .findFirst()
                .orElseThrow(() -> new ConfigurationException(
                    "Workflow uuid=%s is not an enabled workflow of integration instance configuration id=%s".formatted(
                        workflow.workflowUuid(), integrationInstanceConfiguration.getId()),
                    IntegrationInstanceConfigurationErrorType.WORKFLOW_NOT_IN_CONFIGURATION));

            if (!embeddedPermissionEvaluator.evaluate(integrationWorkflow.getPermissionExpression(), connectedUser)) {
                throw new EmbeddedIntegrationNotVisibleException(integration.getId());
            }

            Map<String, Object> inputs = workflow.inputs();

            inputsByWorkflowId.put(integrationWorkflow.getWorkflowId(), inputs == null ? Map.of() : inputs);
        }

        return inputsByWorkflowId;
    }

    private void removeProvisionedIntegrationInstance(
        @Nullable IntegrationInstance integrationInstance, long connectionId, List<String> enableAttemptedWorkflowIds,
        RuntimeException failure) {

        if (integrationInstance != null) {
            long integrationInstanceId = integrationInstance.getId();

            for (String enableAttemptedWorkflowId : enableAttemptedWorkflowIds) {
                try {
                    integrationInstanceFacade.enableIntegrationInstanceWorkflow(
                        integrationInstanceId, enableAttemptedWorkflowId, false);
                } catch (RuntimeException exception) {
                    failure.addSuppressed(exception);
                }
            }

            try {
                integrationInstanceJobCleanup.deleteJobs(List.of(integrationInstanceId));
            } catch (RuntimeException exception) {
                failure.addSuppressed(exception);
            }

            try {
                integrationInstanceDataStorageCleanup.deleteAfterCommit(integrationInstanceId);

                integrationInstanceWorkflowService.deleteByIntegrationInstanceId(integrationInstanceId);

                integrationInstanceService.delete(integrationInstanceId);
            } catch (RuntimeException exception) {
                failure.addSuppressed(exception);
            }
        }

        try {
            connectionFacade.delete(connectionId);
        } catch (RuntimeException exception) {
            failure.addSuppressed(exception);
        }
    }

    private Optional<ProvisionableIntegrationDTO> toProvisionableIntegrationDTO(
        ConnectedUser connectedUser, Integration integration,
        List<IntegrationInstanceConfiguration> integrationInstanceConfigurations) {

        List<IntegrationInstanceConfiguration> sortedIntegrationInstanceConfigurations =
            integrationInstanceConfigurations.stream()
                .sorted(IntegrationInstanceConfigurationServiceImpl.SELF_SERVE_ORDER)
                .toList();

        Optional<IntegrationInstanceConfiguration> selfServeIntegrationInstanceConfigurationOptional =
            sortedIntegrationInstanceConfigurations.stream()
                .filter(
                    integrationInstanceConfiguration -> embeddedPermissionEvaluator.evaluate(
                        integrationInstanceConfiguration.getPermissionExpression(), connectedUser))
                .max(IntegrationInstanceConfigurationServiceImpl.SELF_SERVE_ORDER);

        List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows;
        ConnectionDefinition connectionDefinition;

        try {
            mcpWorkflows = getMcpWorkflows(integration.getId(), connectedUser, getEnabledEmbeddedMcpServerIds());

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                integration.getComponentName(), integration.getComponentVersion());

            connectionDefinition = componentDefinition.getConnection();
        } catch (RuntimeException exception) {
            log.warn("Skipping provisionable integration id={}, it could not be assembled", integration.getId(),
                exception);

            return Optional.empty();
        }

        IntegrationDTO integrationDTO = null;
        List<ProvisionableIntegrationDTO.ProvisionableIntegrationInstanceConfiguration> provisionableConfigurations =
            new ArrayList<>();

        for (IntegrationInstanceConfiguration integrationInstanceConfiguration : sortedIntegrationInstanceConfigurations) {
            IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO;
            ConnectedUserIntegrationDTO.OAuth2 oAuth2;

            try {
                integrationInstanceConfigurationDTO = filterWorkflows(
                    integrationInstanceConfigurationDTOAssembler.toConnectedUserIntegrationInstanceConfigurationDTO(
                        integrationInstanceConfiguration.getId()),
                    connectedUser, mcpWorkflows);

                oAuth2 = connectionDefinition == null
                    ? null
                    : getOAuth2(
                        integration.getComponentName(), connectionDefinition, integrationInstanceConfigurationDTO);
            } catch (RuntimeException exception) {
                log.warn(
                    "Skipping provisionable integration instance configuration id={}, it could not be assembled",
                    integrationInstanceConfiguration.getId(), exception);

                continue;
            }

            integrationDTO = integrationInstanceConfigurationDTO.integration();

            List<String> sharedConnectionParameterNames = integrationInstanceConfiguration.getConnectionParameters()
                .keySet()
                .stream()
                .sorted()
                .toList();

            provisionableConfigurations.add(
                new ProvisionableIntegrationDTO.ProvisionableIntegrationInstanceConfiguration(
                    integrationInstanceConfigurationDTO,
                    selfServeIntegrationInstanceConfigurationOptional
                        .map(selfServeIntegrationInstanceConfiguration -> Objects.equals(
                            integrationInstanceConfiguration.getId(),
                            selfServeIntegrationInstanceConfiguration.getId()))
                        .orElse(false),
                    sharedConnectionParameterNames,
                    oAuth2 == null ? null : oAuth2.oAuth2AuthorizationParameters(),
                    oAuth2 == null ? null : oAuth2.redirectUri()));
        }

        if (provisionableConfigurations.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
            new ProvisionableIntegrationDTO(
                integrationDTO, integration.getComponentVersion(), provisionableConfigurations,
                getMcpWorkflowUuids(mcpWorkflows, false), getMcpWorkflowUuids(mcpWorkflows, true)));
    }

    private static List<String> getMcpWorkflowUuids(
        List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows, boolean toolOnly) {

        return mcpWorkflows.stream()
            .filter(mcpWorkflow -> mcpWorkflow.toolOnly() == toolOnly)
            .map(ConnectedUserIntegrationDTO.McpWorkflowInfo::workflowUuid)
            .distinct()
            .sorted()
            .toList();
    }

    private String getConnectionName(
        long connectedUserId, String componentName, String name, Environment environment) {

        List<IntegrationInstance> integrationInstances = integrationInstanceService.getIntegrationInstances(
            connectedUserId, componentName, environment);

        if (integrationInstances.isEmpty()) {
            return name;
        }

        Set<String> connectionNames = connectionService.getConnections(
            integrationInstances.stream()
                .map(IntegrationInstance::getConnectionId)
                .toList())
            .stream()
            .map(Connection::getName)
            .collect(Collectors.toSet());

        if (!connectionNames.contains(name)) {
            return name;
        }

        int number = 2;

        while (connectionNames.contains(name + " " + number)) {
            number++;
        }

        return name + " " + number;
    }

    private boolean isIntegrationVisible(IntegrationDTO integrationDTO, ConnectedUser connectedUser) {
        return embeddedPermissionEvaluator.evaluate(integrationDTO.permissionExpression(), connectedUser);
    }

    private void validateIntegrationVisible(Integration integration, ConnectedUser connectedUser) {
        if (!embeddedPermissionEvaluator.evaluate(integration.getPermissionExpression(), connectedUser)) {
            throw new EmbeddedIntegrationNotVisibleException(integration.getId());
        }
    }

    private IntegrationInstanceConfigurationDTO filterWorkflows(
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO, ConnectedUser connectedUser,
        List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows) {

        List<IntegrationInstanceConfigurationWorkflowDTO> workflows =
            integrationInstanceConfigurationDTO.integrationInstanceConfigurationWorkflows();

        if (workflows == null || workflows.isEmpty()) {
            return integrationInstanceConfigurationDTO;
        }

        Set<String> toolOnlyMcpWorkflowUuids = new HashSet<>(getMcpWorkflowUuids(mcpWorkflows, true));

        Map<String, String> permissionExpressionsByUuid = new HashMap<>();

        Integer integrationVersion = integrationInstanceConfigurationDTO.integrationVersion();

        List<IntegrationWorkflow> integrationWorkflows = integrationVersion == null
            ? integrationWorkflowService.getIntegrationWorkflows(integrationInstanceConfigurationDTO.integrationId())
            : integrationWorkflowService.getIntegrationWorkflows(
                integrationInstanceConfigurationDTO.integrationId(), integrationVersion);

        for (IntegrationWorkflow integrationWorkflow : integrationWorkflows) {

            String uuid = integrationWorkflow.getUuidAsString();

            if (uuid != null) {
                permissionExpressionsByUuid.put(uuid, integrationWorkflow.getPermissionExpression());
            }
        }

        List<IntegrationInstanceConfigurationWorkflowDTO> visibleWorkflows = workflows.stream()
            .filter(IntegrationInstanceConfigurationWorkflowDTO::enabled)
            .filter(workflowDTO -> !toolOnlyMcpWorkflowUuids.contains(workflowDTO.workflowUuid()))
            .filter(workflowDTO -> embeddedPermissionEvaluator.evaluate(
                permissionExpressionsByUuid.get(workflowDTO.workflowUuid()), connectedUser))
            .map(this::resolveComponentInputGroups)
            .toList();

        return integrationInstanceConfigurationDTO.toBuilder()
            .integrationInstanceConfigurationWorkflows(visibleWorkflows)
            .build();
    }

    private void disableIntegrationInstanceWorkflows(long integrationInstanceId) {
        List<IntegrationInstanceWorkflow> integrationInstanceWorkflows = integrationInstanceWorkflowService
            .getIntegrationInstanceWorkflows(integrationInstanceId);

        for (IntegrationInstanceWorkflow integrationInstanceWorkflow : integrationInstanceWorkflows) {
            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    integrationInstanceWorkflow.getIntegrationInstanceConfigurationWorkflowId());

            if (integrationInstanceConfigurationWorkflow.isEnabled() && integrationInstanceWorkflow.isEnabled()) {
                integrationInstanceFacade.enableIntegrationInstanceWorkflow(
                    integrationInstanceId, integrationInstanceConfigurationWorkflow.getWorkflowId(), false);
            }
        }
    }

    private IntegrationInstanceConfigurationWorkflowDTO resolveComponentInputGroups(
        IntegrationInstanceConfigurationWorkflowDTO workflowDTO) {

        Workflow workflow = workflowDTO.workflow();

        if (workflow == null) {
            return workflowDTO;
        }

        Map<String, PropertyGroup> componentInputGroups = new HashMap<>();

        for (WorkflowInput workflowInput : WorkflowInput.of(workflow)) {
            WorkflowInput.ComponentInputReference componentReference = workflowInput.getComponentInputReference();

            if (componentReference == null) {
                continue;
            }

            ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
                componentReference.componentName(), componentReference.componentVersion());

            componentDefinition.getInputs()
                .stream()
                .filter(propertyGroup -> Objects.equals(propertyGroup.getName(), componentReference.groupName()))
                .findFirst()
                .ifPresent(propertyGroup -> componentInputGroups.put(workflowInput.getName(), propertyGroup));
        }

        if (componentInputGroups.isEmpty()) {
            return workflowDTO;
        }

        return workflowDTO.withComponentInputGroups(componentInputGroups);
    }

    private ConnectedUserIntegrationDTO toConnectedUserIntegrationDTO(
        ConnectedUser connectedUser, IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO,
        Environment environment, Set<Long> enabledEmbeddedMcpServerIds, Set<Long> enabledEmbeddedMcpToolIds) {

        IntegrationDTO integrationDTO = integrationInstanceConfigurationDTO.integration();

        List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows = getMcpWorkflows(
            integrationDTO.id(), connectedUser, enabledEmbeddedMcpServerIds);

        IntegrationInstanceConfigurationDTO filteredConfiguration =
            filterWorkflows(integrationInstanceConfigurationDTO, connectedUser, mcpWorkflows);

        List<IntegrationInstance> integrationInstances = getIntegrationInstances(
            connectedUser, integrationDTO, environment);

        List<Connection> connections = connectionService.getConnections(
            integrationInstances.stream()
                .map(IntegrationInstance::getConnectionId)
                .toList());

        List<IntegrationInstanceWorkflow> integrationInstanceWorkflows = integrationInstanceWorkflowService
            .getIntegrationInstanceWorkflows(
                integrationInstances.stream()
                    .map(IntegrationInstance::getId)
                    .toList());

        Map<Long, IntegrationInstanceConfigurationDTO> integrationInstanceConfigurationsById =
            getInstanceConfigurations(integrationInstances, filteredConfiguration, connectedUser, mcpWorkflows);

        ConnectedUserIntegrationDTO connectedUserIntegrationDTO = new ConnectedUserIntegrationDTO(
            connections, filteredConfiguration, integrationInstances, integrationInstanceWorkflows,
            integrationInstanceConfigurationsById);

        connectedUserIntegrationDTO = connectedUserIntegrationDTO.withMcp(
            getMcpTools(
                Objects.requireNonNull(integrationDTO.id()), integrationDTO.componentName(),
                enabledEmbeddedMcpServerIds),
            mcpWorkflows,
            attachInstanceMcpData(
                connectedUserIntegrationDTO.integrationInstances(), connectedUser, enabledEmbeddedMcpServerIds,
                enabledEmbeddedMcpToolIds));

        return connectedUserIntegrationDTO.withStaticWebhookWorkflowUuids(
            getStaticWebhookWorkflowUuids(filteredConfiguration));
    }

    private ConnectedUserIntegrationDTO.@Nullable ConnectionConfig getConnectionConfig(
        IntegrationDTO integrationDTO, ConnectionDefinition connectionDefinition,
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO) {

        Authorization authorization = getAuthorization(
            connectionDefinition, integrationInstanceConfigurationDTO, integrationDTO.componentName());

        if (authorization == null) {
            return null;
        }

        ConnectedUserIntegrationDTO.OAuth2 oAuth2 = getOAuth2(
            integrationDTO.componentName(), connectionDefinition, integrationInstanceConfigurationDTO);

        return new ConnectedUserIntegrationDTO.ConnectionConfig(
            authorization.getType(), oAuth2, authorization.getProperties());
    }

    private ConnectedUserIntegrationDTO.@Nullable OAuth2 getOAuth2(
        String componentName, ConnectionDefinition connectionDefinition,
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO) {

        AuthorizationType authorizationType = integrationInstanceConfigurationDTO.authorizationType();

        if (authorizationType == null || !StringUtils.startsWith(authorizationType.name(), "OAUTH2")) {
            return null;
        }

        boolean discovery = connectionDefinition.getAuthorizations()
            .stream()
            .filter(authorization -> authorization.getType() == authorizationType)
            .anyMatch(Authorization::isDiscovery);

        if (OAuth2DiscoveryUtils.runsDiscovery(discovery, integrationInstanceConfigurationDTO.connectionParameters())) {
            return null;
        }

        OAuth2AuthorizationParameters oAuth2AuthorizationParameters = getOAuth2AuthorizationParameters(
            componentName, connectionDefinition.getVersion(), integrationInstanceConfigurationDTO);

        if (oAuth2AuthorizationParameters == null) {
            return null;
        }

        return new ConnectedUserIntegrationDTO.OAuth2(oAuth2AuthorizationParameters, oAuth2Service.getRedirectUri());
    }

    private @Nullable OAuth2AuthorizationParameters getOAuth2AuthorizationParameters(
        String componentName, int connectionVersion,
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO) {

        try {
            return oAuth2ParametersFacade.getOAuth2AuthorizationParameters(
                componentName, connectionVersion, integrationInstanceConfigurationDTO.connectionParameters(),
                integrationInstanceConfigurationDTO.authorizationType());
        } catch (ConfigurationException configurationException) {
            if (configurationException.getEntityClass() != OAuth2ErrorType.class ||
                configurationException.getErrorKey() != OAuth2ErrorType.CLIENT_ID_REQUIRED.getErrorKey()) {

                throw configurationException;
            }

            log.warn(
                "Integration instance configuration id={} has an Authorization URL and Token URL but no Client Id, " +
                    "its OAuth2 sign-in is unavailable until the configuration is fixed",
                integrationInstanceConfigurationDTO.id());

            return null;
        }
    }

    private Map<Long, IntegrationInstanceConfigurationDTO> getInstanceConfigurations(
        List<IntegrationInstance> integrationInstances, IntegrationInstanceConfigurationDTO selfServeConfiguration,
        ConnectedUser connectedUser, List<ConnectedUserIntegrationDTO.McpWorkflowInfo> mcpWorkflows) {

        Map<Long, IntegrationInstanceConfigurationDTO> integrationInstanceConfigurationsById = new HashMap<>();

        integrationInstanceConfigurationsById.put(selfServeConfiguration.id(), selfServeConfiguration);

        for (IntegrationInstance integrationInstance : integrationInstances) {
            Long integrationInstanceConfigurationId = integrationInstance.getIntegrationInstanceConfigurationId();

            if (integrationInstanceConfigurationsById.containsKey(integrationInstanceConfigurationId)) {
                continue;
            }

            IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO =
                integrationInstanceConfigurationDTOAssembler.toConnectedUserIntegrationInstanceConfigurationDTO(
                    integrationInstanceConfigurationId);

            integrationInstanceConfigurationsById.put(
                integrationInstanceConfigurationId,
                filterWorkflows(integrationInstanceConfigurationDTO, connectedUser, mcpWorkflows));
        }

        return integrationInstanceConfigurationsById;
    }

    private List<IntegrationInstance> getIntegrationInstances(
        ConnectedUser connectedUser, IntegrationDTO integrationDTO, Environment environment) {

        Set<Long> integrationInstanceConfigurationIds = integrationInstanceConfigurationService
            .getIntegrationInstanceConfigurations(Objects.requireNonNull(integrationDTO.id()))
            .stream()
            .map(IntegrationInstanceConfiguration::getId)
            .collect(Collectors.toSet());

        return integrationInstanceService
            .getIntegrationInstances(connectedUser.getId(), integrationDTO.componentName(), environment)
            .stream()
            .filter(integrationInstance -> integrationInstanceConfigurationIds.contains(
                integrationInstance.getIntegrationInstanceConfigurationId()))
            .toList();
    }

    private boolean isMcpComponentOfIntegration(long mcpComponentId, long integrationId) {
        return mcpIntegrationComponentService.fetchMcpIntegrationComponent(mcpComponentId)
            .map(McpIntegrationComponent::getIntegrationId)
            .map(boundIntegrationId -> boundIntegrationId == integrationId)
            .orElse(true);
    }

    Set<Long> getEnabledEmbeddedMcpServerIds() {
        return mcpServerService.getEnabledMcpServers(PlatformType.EMBEDDED)
            .stream()
            .map(McpServer::getId)
            .collect(Collectors.toSet());
    }

    Set<Long> getEnabledEmbeddedMcpToolIds(Set<Long> enabledEmbeddedMcpServerIds) {
        return enabledEmbeddedMcpServerIds.stream()
            .flatMap(mcpServerId -> mcpComponentService.getMcpServerMcpComponents(mcpServerId)
                .stream())
            .flatMap(mcpComponent -> mcpToolService.getMcpComponentMcpTools(mcpComponent.getId())
                .stream())
            .filter(McpTool::isEnabled)
            .map(McpTool::getId)
            .collect(Collectors.toSet());
    }

    List<ConnectedUserIntegrationDTO.McpToolInfo> getMcpTools(
        long integrationId, String componentName, Set<Long> enabledEmbeddedMcpServerIds) {

        return mcpComponentService.getMcpComponentsByComponentName(componentName)
            .stream()
            .filter(mcpComponent -> enabledEmbeddedMcpServerIds.contains(mcpComponent.getMcpServerId()))
            .filter(mcpComponent -> isMcpComponentOfIntegration(mcpComponent.getId(), integrationId))
            .flatMap(mcpComponent -> mcpToolService.getMcpComponentMcpTools(mcpComponent.getId())
                .stream()
                .filter(McpTool::isEnabled)
                .map(mcpTool -> {
                    ClusterElementDefinition clusterElementDefinition =
                        clusterElementDefinitionService.getClusterElementDefinition(
                            mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpTool.getName());

                    return new ConnectedUserIntegrationDTO.McpToolInfo(
                        mcpTool.getId(), mcpTool.getName(), clusterElementDefinition.getTitle(),
                        clusterElementDefinition.getDescription());
                }))
            .toList();
    }

    List<ConnectedUserIntegrationDTO.McpInstanceToolInfo> getMcpInstanceTools(
        long integrationInstanceId, Set<Long> enabledEmbeddedMcpToolIds) {

        return mcpIntegrationInstanceToolService.getMcpIntegrationInstanceTools(integrationInstanceId)
            .stream()
            .filter(mcpIntegrationInstanceTool -> enabledEmbeddedMcpToolIds.contains(
                mcpIntegrationInstanceTool.getMcpToolId()))
            .map(mcpIntegrationInstanceTool -> new ConnectedUserIntegrationDTO.McpInstanceToolInfo(
                mcpIntegrationInstanceTool.getMcpToolId(), mcpIntegrationInstanceTool.isEnabled()))
            .toList();
    }

    private List<ConnectedUserIntegrationDTO.McpWorkflowInfo> getMcpWorkflows(
        long integrationId, ConnectedUser connectedUser, Set<Long> enabledEmbeddedMcpServerIds) {

        return mcpIntegrationInstanceConfigurationService
            .getMcpIntegrationInstanceConfigurationsByIntegrationId(integrationId)
            .stream()
            .filter(mcpIntegrationInstanceConfiguration -> enabledEmbeddedMcpServerIds.contains(
                mcpIntegrationInstanceConfiguration.getMcpServerId()))
            .map(McpIntegrationInstanceConfiguration::getId)
            .flatMap(mcpIntegrationInstanceConfigurationId -> mcpIntegrationInstanceConfigurationWorkflowService
                .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                    mcpIntegrationInstanceConfigurationId)
                .stream())
            .map(mcpIntegrationInstanceConfigurationWorkflow -> {
                IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                    integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                        mcpIntegrationInstanceConfigurationWorkflow.getIntegrationInstanceConfigurationWorkflowId());

                String workflowId = integrationInstanceConfigurationWorkflow.getWorkflowId();

                Workflow workflow = workflowService.getWorkflow(workflowId);

                IntegrationWorkflow integrationWorkflow =
                    integrationWorkflowService.getWorkflowIntegrationWorkflow(workflowId);

                return new AbstractMap.SimpleEntry<>(integrationWorkflow, workflow);
            })
            .filter(entry -> entry.getKey()
                .getUuidAsString() != null)
            .filter(entry -> embeddedPermissionEvaluator.evaluate(
                entry.getKey()
                    .getPermissionExpression(),
                connectedUser))
            .map(entry -> {
                IntegrationWorkflow integrationWorkflow = entry.getKey();
                Workflow workflow = entry.getValue();

                List<ConnectedUserIntegrationDTO.WorkflowInputInfo> inputs = WorkflowInput.of(workflow)
                    .stream()
                    .filter(workflowInput -> !workflowInput.isInternalOnly())
                    .map(workflowInput -> new ConnectedUserIntegrationDTO.WorkflowInputInfo(
                        workflowInput.getName(), workflowInput.getLabel(), workflowInput.isRequired(),
                        workflowInput.getType(), workflowInput.isInternalOnly()))
                    .toList();

                return new ConnectedUserIntegrationDTO.McpWorkflowInfo(
                    workflow.getLabel(), workflow.getDescription(), inputs, integrationWorkflow.getUuidAsString(),
                    isToolOnly(workflow));
            })
            .toList();
    }

    private static boolean isToolOnly(Workflow workflow) {
        return WorkflowTrigger.ofEnabled(workflow)
            .stream()
            .allMatch(workflowTrigger -> {
                WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

                return Objects.equals(workflowNodeType.name(), WorkflowConstants.WORKFLOW) &&
                    Objects.equals(workflowNodeType.operation(), WorkflowConstants.NEW_WORKFLOW_CALL);
            });
    }

    List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance> attachInstanceMcpData(
        List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance> integrationInstances,
        ConnectedUser connectedUser, Set<Long> enabledEmbeddedMcpServerIds, Set<Long> enabledEmbeddedMcpToolIds) {

        return integrationInstances.stream()
            .map(integrationInstance -> new ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance(
                integrationInstance.connection(), integrationInstance.integrationInstance(),
                getWorkflowsWithStaticWebhookUrl(integrationInstance),
                getMcpInstanceTools(getIntegrationInstanceId(integrationInstance), enabledEmbeddedMcpToolIds),
                getMcpInstanceWorkflows(
                    integrationInstance.integrationInstance(), connectedUser, enabledEmbeddedMcpServerIds),
                integrationInstance.integrationInstanceConfiguration(), integrationInstance.connectionConfig()))
            .toList();
    }

    private Set<String> getStaticWebhookWorkflowUuids(
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO) {

        return integrationInstanceConfigurationDTO.integrationInstanceConfigurationWorkflows()
            .stream()
            .filter(integrationInstanceConfigurationWorkflowDTO -> connectedUserWorkflowWebhookUrlResolver
                .hasStaticWebhookTrigger(integrationInstanceConfigurationWorkflowDTO.workflow()))
            .map(IntegrationInstanceConfigurationWorkflowDTO::workflowUuid)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    }

    private List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow> getWorkflowsWithStaticWebhookUrl(
        ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance connectedUserIntegrationInstance) {

        long integrationInstanceId = getIntegrationInstanceId(connectedUserIntegrationInstance);

        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO =
            connectedUserIntegrationInstance.integrationInstanceConfiguration();

        return connectedUserIntegrationInstance.workflows()
            .stream()
            .map(connectedUserIntegrationInstanceWorkflow -> {
                IntegrationInstanceWorkflow integrationInstanceWorkflow =
                    connectedUserIntegrationInstanceWorkflow.integrationInstanceWorkflow();

                Workflow workflow = integrationInstanceConfigurationDTO.integrationInstanceConfigurationWorkflows()
                    .stream()
                    .filter(integrationInstanceConfigurationWorkflowDTO -> Objects.equals(
                        integrationInstanceConfigurationWorkflowDTO.id(),
                        integrationInstanceWorkflow.getIntegrationInstanceConfigurationWorkflowId()))
                    .map(IntegrationInstanceConfigurationWorkflowDTO::workflow)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);

                return connectedUserIntegrationInstanceWorkflow.withStaticWebhookUrl(
                    connectedUserWorkflowWebhookUrlResolver.resolveIntegrationInstanceWorkflow(
                        integrationInstanceId, connectedUserIntegrationInstanceWorkflow.workflowUuid(), workflow));
            })
            .toList();
    }

    private static long getIntegrationInstanceId(
        ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstance connectedUserIntegrationInstance) {

        IntegrationInstance integrationInstance = connectedUserIntegrationInstance.integrationInstance();

        return Objects.requireNonNull(integrationInstance.getId());
    }

    private List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow> getMcpInstanceWorkflows(
        IntegrationInstance integrationInstance, ConnectedUser connectedUser, Set<Long> enabledEmbeddedMcpServerIds) {

        long integrationInstanceId = Objects.requireNonNull(integrationInstance.getId());

        Map<Long, Boolean> enabledByIntegrationInstanceConfigurationWorkflowId = new LinkedHashMap<>();

        for (McpIntegrationInstanceConfiguration mcpIntegrationInstanceConfiguration : mcpIntegrationInstanceConfigurationService
            .getMcpIntegrationInstanceConfigurationsByIntegrationInstanceConfigurationId(
                integrationInstance.getIntegrationInstanceConfigurationId())) {

            if (!enabledEmbeddedMcpServerIds.contains(mcpIntegrationInstanceConfiguration.getMcpServerId())) {
                continue;
            }

            for (McpIntegrationInstanceConfigurationWorkflow mcpIntegrationInstanceConfigurationWorkflow : mcpIntegrationInstanceConfigurationWorkflowService
                .getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows(
                    mcpIntegrationInstanceConfiguration.getId())) {

                if (!mcpIntegrationInstanceConfigurationWorkflow.isEnabled()) {
                    continue;
                }

                boolean enabled = mcpIntegrationInstanceWorkflowService
                    .fetchMcpIntegrationInstanceWorkflow(
                        integrationInstanceId, mcpIntegrationInstanceConfigurationWorkflow.getId())
                    .map(McpIntegrationInstanceWorkflow::isEnabled)
                    .orElse(false);

                enabledByIntegrationInstanceConfigurationWorkflowId.merge(
                    mcpIntegrationInstanceConfigurationWorkflow.getIntegrationInstanceConfigurationWorkflowId(),
                    enabled, Boolean::logicalOr);
            }
        }

        List<ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow> mcpInstanceWorkflows =
            new ArrayList<>();

        for (Map.Entry<Long, Boolean> entry : enabledByIntegrationInstanceConfigurationWorkflowId.entrySet()) {
            long integrationInstanceConfigurationWorkflowId = entry.getKey();

            IntegrationInstanceConfigurationWorkflow integrationInstanceConfigurationWorkflow =
                integrationInstanceConfigurationWorkflowService.getIntegrationInstanceConfigurationWorkflow(
                    integrationInstanceConfigurationWorkflowId);

            if (!integrationInstanceConfigurationWorkflow.isEnabled()) {
                continue;
            }

            IntegrationWorkflow integrationWorkflow = integrationWorkflowService.getWorkflowIntegrationWorkflow(
                integrationInstanceConfigurationWorkflow.getWorkflowId());

            if (!embeddedPermissionEvaluator.evaluate(integrationWorkflow.getPermissionExpression(), connectedUser)) {
                continue;
            }

            Map<String, ?> inputs = integrationInstanceWorkflowService
                .fetchIntegrationInstanceWorkflow(integrationInstanceId, integrationInstanceConfigurationWorkflowId)
                .<Map<String, ?>>map(IntegrationInstanceWorkflow::getInputs)
                .orElse(Map.of());

            IntegrationInstanceWorkflow mcpInstanceWorkflow = new IntegrationInstanceWorkflow(
                integrationInstanceConfigurationWorkflowId, inputs, entry.getValue());

            mcpInstanceWorkflow.setIntegrationInstanceId(integrationInstanceId);

            mcpInstanceWorkflows.add(
                new ConnectedUserIntegrationDTO.ConnectedUserIntegrationInstanceWorkflow(
                    mcpInstanceWorkflow, integrationWorkflow.getUuidAsString()));
        }

        return mcpInstanceWorkflows;
    }

    private static @Nullable Authorization getAuthorization(
        ConnectionDefinition connectionDefinition,
        IntegrationInstanceConfigurationDTO integrationInstanceConfigurationDTO, String componentName) {

        AuthorizationType authorizationType = integrationInstanceConfigurationDTO.authorizationType();

        if (authorizationType == null) {
            return null;
        }

        return connectionDefinition.getAuthorizations()
            .stream()
            .filter(curAuthorization -> curAuthorization.getType() == authorizationType)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                ("Integration instance configuration id=%s has authorization type %s, which the %s connection " +
                    "does not define").formatted(
                        integrationInstanceConfigurationDTO.id(), authorizationType, componentName)));
    }
}
