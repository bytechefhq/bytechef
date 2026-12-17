/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.facade;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.embedded.ai.mcp.domain.McpIntegrationComponent;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.domain.IntegrationVersion.Status;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.audit.McpToolAuditEvents;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpServerAccessFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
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
class EmbeddedMcpServerFacadeImpl implements EmbeddedMcpServerFacade {

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService;
    private final IntegrationService integrationService;
    private final McpComponentService mcpComponentService;
    private final McpIntegrationComponentService mcpIntegrationComponentService;
    private final McpIntegrationInstanceRowFacade mcpIntegrationInstanceRowFacade;
    private final McpIntegrationInstanceToolService mcpIntegrationInstanceToolService;
    private final McpServerService mcpServerService;
    private final McpToolService mcpToolService;
    private final PermissionService permissionService;
    private final TagService tagService;
    private final McpServerAccessFacade mcpServerAccessFacade;

    @SuppressFBWarnings("EI")
    public EmbeddedMcpServerFacadeImpl(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationService integrationService, McpComponentService mcpComponentService,
        McpIntegrationComponentService mcpIntegrationComponentService,
        McpIntegrationInstanceRowFacade mcpIntegrationInstanceRowFacade,
        McpIntegrationInstanceToolService mcpIntegrationInstanceToolService, McpServerService mcpServerService,
        McpToolService mcpToolService, @Lazy PermissionService permissionService, TagService tagService,
        McpServerAccessFacade mcpServerAccessFacade) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.integrationInstanceConfigurationService = integrationInstanceConfigurationService;
        this.integrationService = integrationService;
        this.mcpComponentService = mcpComponentService;
        this.mcpIntegrationComponentService = mcpIntegrationComponentService;
        this.mcpIntegrationInstanceRowFacade = mcpIntegrationInstanceRowFacade;
        this.mcpIntegrationInstanceToolService = mcpIntegrationInstanceToolService;
        this.mcpServerService = mcpServerService;
        this.mcpToolService = mcpToolService;
        this.permissionService = permissionService;
        this.tagService = tagService;
        this.mcpServerAccessFacade = mcpServerAccessFacade;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent createEmbeddedMcpComponent(
        McpComponent mcpComponent, long integrationId, List<McpTool> mcpTools) {

        getEmbeddedMcpServer(mcpComponent.getMcpServerId());
        checkIntegrationComponent(integrationId, mcpComponent.getComponentName());
        checkMcpToolsUsableByConnectedUsers(mcpComponent, mcpTools, Set.of());

        McpComponent createdMcpComponent = mcpComponentService.create(mcpComponent, mcpTools);

        mcpIntegrationComponentService.create(createdMcpComponent.getId(), integrationId);

        mcpIntegrationInstanceRowFacade.addMissingRowsForConnectedUsers(createdMcpComponent.getMcpServerId());

        return createdMcpComponent;
    }

    @Override
    @PreAuthorize("hasEmbeddedScopeInEnvironment('MCP_CREATE', #environment)")
    public McpServer createEmbeddedMcpServer(String name, Environment environment, Boolean enabled) {
        return mcpServerService.create(name, PlatformType.EMBEDDED, environment, enabled);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_EDIT')")
    public void deleteEmbeddedMcpComponent(long mcpComponentId) {
        checkEmbeddedMcpComponent(mcpComponentId);

        mcpComponentService.delete(mcpComponentId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_DELETE')")
    public void deleteEmbeddedMcpServer(long mcpServerId) {
        getEmbeddedMcpServer(mcpServerId);

        for (var mcpComponent : mcpComponentService.getMcpServerMcpComponents(mcpServerId)) {
            for (var mcpTool : mcpToolService.getMcpComponentMcpTools(mcpComponent.getId())) {
                mcpIntegrationInstanceToolService.deleteByMcpToolId(mcpTool.getId());
            }
        }

        mcpServerService.delete(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpToolId, 'McpTool', 'MCP_EDIT')")
    public void deleteEmbeddedMcpTool(long mcpToolId) {
        McpTool mcpTool = getEmbeddedMcpTool(mcpToolId);

        mcpToolService.delete(mcpTool);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_VIEW')")
    public @Nullable Long fetchEmbeddedMcpComponentIntegrationId(long mcpComponentId) {
        checkEmbeddedMcpComponent(mcpComponentId);

        return mcpIntegrationComponentService.fetchMcpIntegrationComponent(mcpComponentId)
            .map(McpIntegrationComponent::getIntegrationId)
            .orElse(null);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_VIEW')")
    public List<McpTool> getEmbeddedMcpComponentMcpTools(long mcpComponentId) {
        checkEmbeddedMcpComponent(mcpComponentId);

        return mcpToolService.getMcpComponentMcpTools(mcpComponentId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public List<McpComponent> getEmbeddedMcpServerMcpComponents(long mcpServerId) {
        getEmbeddedMcpServer(mcpServerId);

        return mcpComponentService.getMcpServerMcpComponents(mcpServerId);
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('MCP_VIEW')")
    public List<McpServer> getEmbeddedMcpServers() {
        return mcpServerService.getMcpServers(PlatformType.EMBEDDED)
            .stream()
            .filter(mcpServer -> permissionService.hasEmbeddedScope("MCP_VIEW", mcpServer.getEnvironment()))
            .toList();
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('MCP_VIEW')")
    public List<Tag> getEmbeddedMcpServerTags() {
        List<Long> tagIds = mcpServerService.getMcpServers(PlatformType.EMBEDDED)
            .stream()
            .filter(mcpServer -> permissionService.hasEmbeddedScope("MCP_VIEW", mcpServer.getEnvironment()))
            .flatMap(mcpServer -> CollectionUtils.stream(mcpServer.getTagIds()))
            .distinct()
            .toList();

        if (tagIds.isEmpty()) {
            return List.of();
        }

        return tagService.getTags(tagIds);
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('MCP_VIEW')")
    public List<ComponentDefinition> getMcpComponentDefinitions() {
        List<String> componentNames = getConfiguredPublishedIntegrations()
            .stream()
            .map(Integration::getComponentName)
            .distinct()
            .toList();

        if (componentNames.isEmpty()) {
            return List.of();
        }

        List<ComponentDefinition> componentDefinitions = componentDefinitionService.getComponentDefinitions(
            true, null, null, null, componentNames, PlatformType.EMBEDDED);

        return componentDefinitions.stream()
            .filter(this::hasToolUsableByConnectedUsers)
            .toList();
    }

    @Override
    @PreAuthorize("hasEmbeddedScope('MCP_VIEW')")
    public List<Integration> getMcpComponentIntegrations() {
        return getConfiguredPublishedIntegrations();
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.id, 'McpComponent', 'MCP_EDIT')")
    public McpComponent updateEmbeddedMcpComponent(
        McpComponent mcpComponent, @Nullable Long integrationId, @Nullable Set<String> requiredAuthorities,
        List<McpTool> mcpTools) {

        checkEmbeddedMcpComponent(mcpComponent.getId());
        getEmbeddedMcpServer(mcpComponent.getMcpServerId());

        Optional<McpIntegrationComponent> mcpIntegrationComponentOptional =
            mcpIntegrationComponentService.fetchMcpIntegrationComponent(mcpComponent.getId());

        if (mcpIntegrationComponentOptional.isPresent()) {
            McpIntegrationComponent mcpIntegrationComponent = mcpIntegrationComponentOptional.get();
            long boundIntegrationId = mcpIntegrationComponent.getIntegrationId();

            if (integrationId != null && integrationId.longValue() != boundIntegrationId) {
                if (isIntegrationAvailable(boundIntegrationId)) {
                    throw new IllegalArgumentException(
                        "MCP component %s is already bound to integration %s".formatted(
                            mcpComponent.getId(), boundIntegrationId));
                }

                checkIntegrationComponent(integrationId, mcpComponent.getComponentName());

                mcpIntegrationComponentService.update(mcpComponent.getId(), integrationId);
            } else {
                checkIntegrationComponent(boundIntegrationId, mcpComponent.getComponentName());
            }
        } else if (integrationId != null) {
            checkIntegrationComponent(integrationId, mcpComponent.getComponentName());

            mcpIntegrationComponentService.create(mcpComponent.getId(), integrationId);
        }

        List<McpTool> addedMcpTools = mcpToolService.getMcpComponentMcpTools(mcpComponent.getId());

        Set<String> addedMcpToolNames = addedMcpTools.stream()
            .map(McpTool::getName)
            .collect(Collectors.toSet());

        checkMcpToolsUsableByConnectedUsers(mcpComponent, mcpTools, addedMcpToolNames);

        McpComponent updatedMcpComponent = mcpComponentService.update(mcpComponent, requiredAuthorities, mcpTools);

        mcpIntegrationInstanceRowFacade.addMissingRowsForConnectedUsers(mcpComponent.getMcpServerId());

        return updatedMcpComponent;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpServer updateEmbeddedMcpServer(
        long mcpServerId, String name, Boolean enabled, Boolean enforceToolAuthorization,
        Boolean authenticationRequired) {

        getEmbeddedMcpServer(mcpServerId);

        McpServer mcpServer = mcpServerService.update(mcpServerId, name, enabled);

        if (enforceToolAuthorization != null || authenticationRequired != null) {
            if (enforceToolAuthorization != null) {
                mcpServer.setEnforceToolAuthorization(enforceToolAuthorization);
            }

            if (authenticationRequired != null) {
                mcpServer.setAuthenticationRequired(authenticationRequired);
            }

            mcpServer = mcpServerService.update(mcpServer);
        }

        return mcpServer;
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public McpServer updateEmbeddedMcpServerSecretKey(long mcpServerId) {
        getEmbeddedMcpServer(mcpServerId);

        return mcpServerService.rotateSecretKey(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public List<Tag> updateEmbeddedMcpServerTags(long mcpServerId, List<Tag> tags) {
        getEmbeddedMcpServer(mcpServerId);

        List<Tag> savedTags = CollectionUtils.isEmpty(tags) ? List.of() : tagService.save(tags);

        mcpServerService.updateTags(mcpServerId, CollectionUtils.map(savedTags, Tag::getId));

        return savedTags;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpTool.id, 'McpTool', 'MCP_EDIT') and " +
        "hasPermission(#mcpTool.mcpComponentId, 'McpComponent', 'MCP_EDIT')")
    public McpTool updateEmbeddedMcpTool(McpTool mcpTool) {
        getEmbeddedMcpTool(mcpTool.getId());
        checkEmbeddedMcpComponent(mcpTool.getMcpComponentId());

        return mcpToolService.update(mcpTool);
    }

    @Override
    @Audited(event = McpToolAuditEvents.MCP_TOOL_ENABLED_UPDATED, data = {
        @AuditData(key = "mcpToolId", value = "#mcpToolId"),
        @AuditData(key = "mcpComponentId", value = "#result?.mcpComponentId"),
        @AuditData(key = "name", value = "#result?.name"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasPermission(#mcpToolId, 'McpTool', 'MCP_EDIT')")
    public McpTool updateEmbeddedMcpToolEnabled(long mcpToolId, boolean enabled) {
        getEmbeddedMcpTool(mcpToolId);

        mcpToolService.updateEnabled(mcpToolId, enabled);

        McpTool mcpTool = getEmbeddedMcpTool(mcpToolId);

        if (enabled) {
            McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpTool.getMcpComponentId());

            mcpIntegrationInstanceRowFacade.addMissingRowsForConnectedUsers(mcpComponent.getMcpServerId());
        }

        return mcpTool;
    }

    private void checkIntegrationComponent(long integrationId, String componentName) {
        Integration integration = integrationService.getIntegration(integrationId);

        if (!componentName.equals(integration.getComponentName())) {
            throw new IllegalArgumentException(
                "Integration %s is not built on component %s".formatted(integrationId, componentName));
        }
    }

    private void checkMcpToolsUsableByConnectedUsers(
        McpComponent mcpComponent, List<McpTool> mcpTools, Set<String> addedMcpToolNames) {

        Set<String> toolsProviderNames = getToolsProviderNames(
            mcpComponent.getComponentName(), mcpComponent.getComponentVersion());

        for (McpTool mcpTool : mcpTools) {
            String mcpToolName = mcpTool.getName();

            if (toolsProviderNames.contains(mcpToolName) && !addedMcpToolNames.contains(mcpToolName)) {
                throw new IllegalArgumentException(
                    "Tool %s of component %s returns a set of tools and cannot be used by connected users".formatted(
                        mcpToolName, mcpComponent.getComponentName()));
            }
        }
    }

    private void checkEmbeddedMcpComponent(long mcpComponentId) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpComponentId);

        getEmbeddedMcpServer(mcpComponent.getMcpServerId());
    }

    private List<Integration> getConfiguredPublishedIntegrations() {
        Set<Long> configuredIntegrationIds = Set.copyOf(integrationInstanceConfigurationService.getIntegrationIds());

        return integrationService.getIntegrations(null, List.of(), null, Status.PUBLISHED)
            .stream()
            .filter(integration -> configuredIntegrationIds.contains(integration.getId()))
            .toList();
    }

    private Set<String> getToolsProviderNames(String componentName, int componentVersion) {
        List<ClusterElementDefinition> toolClusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(componentName, componentVersion, TOOLS);

        return toolClusterElementDefinitions.stream()
            .filter(ClusterElementDefinition::isToolsProvider)
            .map(ClusterElementDefinition::getName)
            .collect(Collectors.toSet());
    }

    private boolean hasToolUsableByConnectedUsers(ComponentDefinition componentDefinition) {
        List<ClusterElementDefinition> toolClusterElementDefinitions =
            clusterElementDefinitionService.getClusterElementDefinitions(
                componentDefinition.getName(), componentDefinition.getVersion(), TOOLS);

        return toolClusterElementDefinitions.isEmpty() ||
            toolClusterElementDefinitions.stream()
                .anyMatch(clusterElementDefinition -> !clusterElementDefinition.isToolsProvider());
    }

    private McpServer getEmbeddedMcpServer(long mcpServerId) {
        McpServer mcpServer = mcpServerAccessFacade.getMcpServer(mcpServerId);

        if (mcpServer.getType() != PlatformType.EMBEDDED) {
            throw new IllegalArgumentException("MCP server %s is not an embedded MCP server".formatted(mcpServerId));
        }

        return mcpServer;
    }

    private McpTool getEmbeddedMcpTool(long mcpToolId) {
        McpTool mcpTool = mcpServerAccessFacade.fetchMcpTool(mcpToolId)
            .orElseThrow(() -> new IllegalArgumentException("MCP tool not found: " + mcpToolId));

        checkEmbeddedMcpComponent(mcpTool.getMcpComponentId());

        return mcpTool;
    }

    private boolean isIntegrationAvailable(long integrationId) {
        return getConfiguredPublishedIntegrations()
            .stream()
            .anyMatch(integration -> integration.getId() == integrationId);
    }
}
