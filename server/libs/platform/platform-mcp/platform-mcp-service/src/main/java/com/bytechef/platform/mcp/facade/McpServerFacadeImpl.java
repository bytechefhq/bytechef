/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.mcp.facade;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.dto.McpServerCatalogEntryDTO;
import com.bytechef.platform.configuration.service.McpServerCatalogService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpToolNameResolver.ResolvedToolName;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.mcp.web.McpServerTypeDefinition;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class McpServerFacadeImpl implements McpServerFacade {

    private static final String MCP_CLIENT_COMPONENT_NAME = "mcpClient";
    private static final String MCP_CLIENT_URL = "url";

    private final ComponentDefinitionService componentDefinitionService;
    private final ConnectionService connectionService;
    private final McpComponentService mcpComponentService;
    private final ObjectProvider<McpServerCatalogService> mcpServerCatalogServiceProvider;
    private final McpServerService mcpServerService;
    private final ObjectProvider<McpServerTypeDefinition> mcpServerTypeDefinitionsProvider;
    private final ObjectProvider<McpToolNameResolver> mcpToolNameResolverProvider;
    private final TagService tagService;
    private final McpToolService mcpToolService;

    @SuppressFBWarnings("EI")
    public McpServerFacadeImpl(
        ComponentDefinitionService componentDefinitionService, ConnectionService connectionService,
        McpComponentService mcpComponentService,
        ObjectProvider<McpServerCatalogService> mcpServerCatalogServiceProvider, McpServerService mcpServerService,
        ObjectProvider<McpServerTypeDefinition> mcpServerTypeDefinitionsProvider,
        ObjectProvider<McpToolNameResolver> mcpToolNameResolverProvider, McpToolService mcpToolService,
        TagService tagService) {

        this.componentDefinitionService = componentDefinitionService;
        this.connectionService = connectionService;
        this.mcpComponentService = mcpComponentService;
        this.mcpServerCatalogServiceProvider = mcpServerCatalogServiceProvider;
        this.mcpServerService = mcpServerService;
        this.mcpServerTypeDefinitionsProvider = mcpServerTypeDefinitionsProvider;
        this.mcpToolNameResolverProvider = mcpToolNameResolverProvider;
        this.tagService = tagService;
        this.mcpToolService = mcpToolService;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent create(McpComponent mcpComponent, List<McpTool> mcpTools) {
        checkMcpServerSharedAdministration(mcpComponent.getMcpServerId());

        validateToolNamesNotUsedOnMcpServer(mcpComponent, mcpTools);

        return mcpComponentService.create(mcpComponent, mcpTools);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpTool.mcpComponentId, 'McpComponent', 'MCP_EDIT')")
    public McpTool createMcpTool(McpTool mcpTool) {
        checkMcpComponentSharedAdministration(mcpTool.getMcpComponentId());

        return mcpToolService.create(mcpTool);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent createMcpComponent(McpComponent mcpComponent) {
        checkMcpServerSharedAdministration(mcpComponent.getMcpServerId());

        return mcpComponentService.create(mcpComponent);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_EDIT')")
    public void deleteMcpComponent(long mcpComponentId) {
        checkMcpComponentSharedAdministration(mcpComponentId);

        mcpComponentService.delete(mcpComponentId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_DELETE')")
    public void deleteMcpServer(long mcpServerId) {
        checkMcpServerSharedAdministration(mcpServerId);

        mcpServerService.delete(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_VIEW')")
    public McpComponent getMcpComponent(long mcpComponentId) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpComponentId);

        checkMcpServerSharedAdministration(mcpComponent.getMcpServerId());

        return mcpComponent;
    }

    @Override
    public Map<Long, McpServerCatalogEntryDTO> getMcpComponentCatalogEntries(List<McpComponent> mcpComponents) {
        List<McpComponent> mcpClientMcpComponents = mcpComponents.stream()
            .filter(mcpComponent -> Objects.equals(mcpComponent.getComponentName(), MCP_CLIENT_COMPONENT_NAME))
            .filter(mcpComponent -> mcpComponent.getConnectionId() != null)
            .toList();

        McpServerCatalogService mcpServerCatalogService = mcpServerCatalogServiceProvider.getIfAvailable();

        if (mcpClientMcpComponents.isEmpty() || mcpServerCatalogService == null) {
            return Map.of();
        }

        List<McpServerCatalogEntryDTO> mcpServerCatalogEntries = mcpServerCatalogService.getMcpServerCatalog();

        if (mcpServerCatalogEntries.isEmpty()) {
            return Map.of();
        }

        List<Long> connectionIds = mcpClientMcpComponents.stream()
            .map(McpComponent::getConnectionId)
            .distinct()
            .toList();

        List<Connection> connections = connectionService.getConnections(connectionIds);

        Map<Long, Connection> connectionsById = connections.stream()
            .collect(Collectors.toMap(Connection::getId, Function.identity(), (first, second) -> first));

        Map<Long, McpServerCatalogEntryDTO> mcpComponentCatalogEntries = new HashMap<>();

        for (McpComponent mcpComponent : mcpClientMcpComponents) {
            Connection connection = connectionsById.get(mcpComponent.getConnectionId());

            if (connection == null || !(connection.getParameter(MCP_CLIENT_URL) instanceof String url)) {
                continue;
            }

            mcpServerCatalogEntries.stream()
                .filter(mcpServerCatalogEntry -> McpServerCatalogUrlMatcher.matches(mcpServerCatalogEntry, url))
                .findFirst()
                .ifPresent(mcpServerCatalogEntry -> mcpComponentCatalogEntries.put(
                    mcpComponent.getId(), mcpServerCatalogEntry));
        }

        return mcpComponentCatalogEntries;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponentId, 'McpComponent', 'MCP_VIEW')")
    public List<McpTool> getMcpComponentMcpTools(long mcpComponentId) {
        checkMcpComponentSharedAdministration(mcpComponentId);

        return mcpToolService.getMcpComponentMcpTools(mcpComponentId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public List<McpComponent> getMcpServerMcpComponents(long mcpServerId) {
        checkMcpServerSharedAdministration(mcpServerId);

        return mcpComponentService.getMcpServerMcpComponents(mcpServerId);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<McpComponent> getMcpComponents() {
        Set<Long> sharedAdministrationMcpServerIds = getSharedAdministrationMcpServerIds();

        return mcpComponentService.getMcpComponents()
            .stream()
            .filter(mcpComponent -> sharedAdministrationMcpServerIds.contains(mcpComponent.getMcpServerId()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public McpServer getMcpServer(long mcpServerId) {
        McpServer mcpServer = mcpServerService.getMcpServer(mcpServerId);

        checkSharedAdministration(mcpServer.getType());

        return mcpServer;
    }

    @Override
    public Map<McpServer, List<McpComponent>> getMcpServerMcpComponents(List<McpServer> mcpServers) {
        List<Long> mcpServerIds = mcpServers.stream()
            .map(McpServer::getId)
            .toList();

        List<McpComponent> allMcpComponents = mcpServerIds.stream()
            .flatMap(serverId -> CollectionUtils.stream(mcpComponentService.getMcpServerMcpComponents(serverId)))
            .toList();

        return mcpServers.stream()
            .collect(
                Collectors.toMap(
                    mcpServer -> mcpServer,
                    mcpServer -> allMcpComponents.stream()
                        .filter(component -> Objects.equals(component.getMcpServerId(), mcpServer.getId()))
                        .toList()));
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public String getMcpServerSecretKey(long mcpServerId) {
        return mcpServerService.getMcpServerSecretKey(mcpServerId);
    }

    @Override
    public Map<McpServer, List<Tag>> getMcpServerTags(List<McpServer> mcpServers) {
        var tagIds = mcpServers.stream()
            .flatMap(mcpServer -> CollectionUtils.stream(mcpServer.getTagIds()))
            .toList();

        List<Tag> tags = tagService.getTags(tagIds);

        return mcpServers.stream()
            .collect(
                Collectors.toMap(
                    mcpServer -> mcpServer,
                    mcpServer -> tags.stream()
                        .filter(tag -> {
                            List<Long> curTagIds = mcpServer.getTagIds();

                            return curTagIds.contains(tag.getId());
                        })
                        .toList()));
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<McpTool> getMcpTools() {
        Set<Long> sharedAdministrationMcpComponentIds = getMcpComponents().stream()
            .map(McpComponent::getId)
            .collect(Collectors.toSet());

        return mcpToolService.getMcpTools()
            .stream()
            .filter(mcpTool -> sharedAdministrationMcpComponentIds.contains(mcpTool.getMcpComponentId()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#mcpToolId, 'McpTool', 'MCP_VIEW')")
    public Optional<McpTool> fetchMcpTool(long mcpToolId) {
        Optional<McpTool> mcpToolOptional = mcpToolService.fetchMcpTool(mcpToolId);

        mcpToolOptional.ifPresent(mcpTool -> checkMcpComponentSharedAdministration(mcpTool.getMcpComponentId()));

        return mcpToolOptional;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpServer rotateMcpServerSecretKey(long mcpServerId) {
        checkMcpServerSharedAdministration(mcpServerId);

        return mcpServerService.rotateSecretKey(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.id, 'McpComponent', 'MCP_EDIT')")
    public McpComponent update(
        McpComponent mcpComponent, @Nullable Set<String> requiredAuthorities, List<McpTool> mcpTools) {
        McpComponent currentMcpComponent = mcpComponentService.getMcpComponent(
            Objects.requireNonNull(mcpComponent.getId()));

        checkMcpServerSharedAdministration(currentMcpComponent.getMcpServerId());

        McpComponent changedMcpComponent = new McpComponent(
            currentMcpComponent.getComponentName(), currentMcpComponent.getComponentVersion(),
            currentMcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        changedMcpComponent.setId(currentMcpComponent.getId());

        validateToolNamesNotUsedOnMcpServer(changedMcpComponent, mcpTools);

        return mcpComponentService.update(mcpComponent, requiredAuthorities, mcpTools);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpTool.id, 'McpTool', 'MCP_EDIT')")
    public void deleteMcpTool(McpTool mcpTool) {
        checkMcpComponentSharedAdministration(mcpTool.getMcpComponentId());

        mcpToolService.delete(mcpTool);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpServer', 'MCP_EDIT')")
    public McpServer updateMcpServer(
        long id, @Nullable String name, @Nullable Boolean enabled, @Nullable Boolean enforceToolAuthorization,
        @Nullable Boolean authenticationRequired) {

        checkMcpServerSharedAdministration(id);

        McpServer mcpServer = mcpServerService.getMcpServer(id);

        if (enforceToolAuthorization != null && enforceToolAuthorization != mcpServer.isEnforceToolAuthorization()) {
            throw new IllegalArgumentException(
                "Use updateMcpServerToolAuthorization to change enforceToolAuthorization");
        }

        return mcpServerService.update(id, name, enabled, null, authenticationRequired);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpServer', 'WORKSPACE_MEMBER_MANAGE')")
    public McpServer updateMcpServerToolAuthorization(long id, boolean enforceToolAuthorization) {
        checkMcpServerSharedAdministration(id);

        return mcpServerService.update(id, null, null, enforceToolAuthorization, null);
    }

    @Override
    @PreAuthorize("hasPermission(#id, 'McpServer', 'MCP_EDIT')")
    public List<Tag> updateMcpServerTags(long id, List<Tag> tags) {
        checkMcpServerSharedAdministration(id);

        List<Tag> validatedTags = checkTags(tags);

        mcpServerService.updateTags(id, CollectionUtils.map(validatedTags, Tag::getId));

        return validatedTags;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpTool.id, 'McpTool', 'MCP_EDIT')")
    public McpTool updateMcpTool(McpTool mcpTool) {
        long mcpToolId = Objects.requireNonNull(mcpTool.getId());

        Optional<McpTool> currentMcpToolOptional = mcpToolService.fetchMcpTool(mcpToolId);

        McpTool currentMcpTool = currentMcpToolOptional.orElseThrow(
            () -> new IllegalArgumentException("MCP tool not found: " + mcpToolId));

        checkMcpComponentSharedAdministration(currentMcpTool.getMcpComponentId());
        checkMcpComponentSharedAdministration(mcpTool.getMcpComponentId());

        return mcpToolService.update(mcpTool);
    }

    private void checkMcpComponentSharedAdministration(long mcpComponentId) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpComponentId);

        checkMcpServerSharedAdministration(mcpComponent.getMcpServerId());
    }

    private void checkMcpServerSharedAdministration(long mcpServerId) {
        McpServer mcpServer = mcpServerService.getMcpServer(mcpServerId);

        checkSharedAdministration(mcpServer.getType());
    }

    private void checkSharedAdministration(PlatformType type) {
        boolean sharedAdministration = mcpServerTypeDefinitionsProvider.stream()
            .anyMatch(mcpServerTypeDefinition -> mcpServerTypeDefinition.getType() == type &&
                mcpServerTypeDefinition.isSharedAdministration());

        if (!sharedAdministration) {
            throw new AccessDeniedException(
                "MCP servers of type " + type + " can only be administered through their own MCP server operations");
        }
    }

    private String getMcpComponentLabel(McpComponent mcpComponent) {
        Optional<ComponentDefinition> componentDefinitionOptional = componentDefinitionService.fetchComponentDefinition(
            mcpComponent.getComponentName(), mcpComponent.getComponentVersion());

        String title = componentDefinitionOptional
            .map(ComponentDefinition::getTitle)
            .orElse(mcpComponent.getComponentName());

        Long connectionId = mcpComponent.getConnectionId();

        if (connectionId == null) {
            return title;
        }

        Connection connection = connectionService.getConnection(connectionId);

        return title + " (" + connection.getName() + ")";
    }

    private void validateToolNamesNotUsedOnMcpServer(McpComponent mcpComponent, List<McpTool> mcpTools) {
        McpToolNameResolver mcpToolNameResolver = mcpToolNameResolverProvider.getIfAvailable();

        if (mcpToolNameResolver == null) {
            return;
        }

        List<ResolvedToolName> resolvedToolNames = mcpToolNameResolver.resolveToolNames(mcpComponent, mcpTools);

        if (resolvedToolNames.isEmpty()) {
            return;
        }

        Set<String> submittedToolNames = new HashSet<>();

        for (ResolvedToolName resolvedToolName : resolvedToolNames) {
            if (!submittedToolNames.add(resolvedToolName.name())) {
                throw new IllegalArgumentException(
                    resolvedToolName.name() + " is used by more than one tool of this entry. " +
                        getToolNameAdvice(resolvedToolName));
            }
        }

        for (McpComponent otherMcpComponent : mcpComponentService.getMcpServerMcpComponents(
            mcpComponent.getMcpServerId())) {

            if (Objects.equals(otherMcpComponent.getId(), mcpComponent.getId())) {
                continue;
            }

            List<McpTool> otherMcpTools = mcpToolService.getMcpComponentMcpTools(otherMcpComponent.getId());

            List<ResolvedToolName> otherResolvedToolNames = mcpToolNameResolver.resolveToolNames(
                otherMcpComponent, otherMcpTools);

            Set<String> otherToolNames = otherResolvedToolNames.stream()
                .map(ResolvedToolName::name)
                .collect(Collectors.toSet());

            for (ResolvedToolName resolvedToolName : resolvedToolNames) {
                if (otherToolNames.contains(resolvedToolName.name())) {
                    throw new IllegalArgumentException(
                        resolvedToolName.name() + " is already used by " + getMcpComponentLabel(otherMcpComponent) +
                            ". " + getToolNameAdvice(resolvedToolName));
                }
            }
        }
    }

    private static String getToolNameAdvice(ResolvedToolName resolvedToolName) {
        return resolvedToolName.renamable() ? "Give this tool a Tool Name." : "Exclude this tool.";
    }

    private List<Tag> checkTags(List<Tag> tags) {
        return CollectionUtils.isEmpty(tags) ? Collections.emptyList() : tagService.save(tags);
    }

    private Set<Long> getSharedAdministrationMcpServerIds() {
        return mcpServerTypeDefinitionsProvider.stream()
            .filter(McpServerTypeDefinition::isSharedAdministration)
            .flatMap(mcpServerTypeDefinition -> CollectionUtils.stream(
                mcpServerService.getMcpServers(mcpServerTypeDefinition.getType())))
            .map(McpServer::getId)
            .collect(Collectors.toSet());
    }
}
