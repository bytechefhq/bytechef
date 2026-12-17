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
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.mcp.web.McpServerTypeDefinition;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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

    private final McpComponentService mcpComponentService;
    private final McpServerService mcpServerService;
    private final ObjectProvider<McpServerTypeDefinition> mcpServerTypeDefinitionsProvider;
    private final TagService tagService;
    private final McpToolService mcpToolService;
    private final McpServerAccessFacade mcpServerAccessFacade;

    @SuppressFBWarnings("EI")
    public McpServerFacadeImpl(
        McpComponentService mcpComponentService, McpServerService mcpServerService,
        ObjectProvider<McpServerTypeDefinition> mcpServerTypeDefinitionsProvider, McpToolService mcpToolService,
        TagService tagService, McpServerAccessFacade mcpServerAccessFacade) {

        this.mcpComponentService = mcpComponentService;
        this.mcpServerService = mcpServerService;
        this.mcpServerTypeDefinitionsProvider = mcpServerTypeDefinitionsProvider;
        this.tagService = tagService;
        this.mcpToolService = mcpToolService;
        this.mcpServerAccessFacade = mcpServerAccessFacade;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent create(McpComponent mcpComponent, List<McpTool> mcpTools) {
        checkMcpServerSharedAdministration(mcpComponent.getMcpServerId());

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
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public String getEditableMcpServerSecretKey(long mcpServerId) {
        return mcpServerService.getEditableMcpServerSecretKey(mcpServerId);
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')")
    public McpServer getMcpServer(long mcpServerId) {
        McpServer mcpServer = mcpServerService.getMcpServer(mcpServerId);

        checkSharedAdministration(mcpServer.getType());

        return mcpServer;
    }

    @Override
    @PreAuthorize("hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')")
    public String getMcpServerSecretKey(long mcpServerId) {
        return mcpServerService.getMcpServerSecretKey(mcpServerId);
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
        checkMcpComponentSharedAdministration(Objects.requireNonNull(mcpComponent.getId()));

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

        return mcpServerService.update(id, name, enabled, enforceToolAuthorization, authenticationRequired);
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
    @PreAuthorize("hasPermission(#mcpTool.id, 'McpTool', 'MCP_EDIT') and " +
        "hasPermission(#mcpTool.mcpComponentId, 'McpComponent', 'MCP_EDIT')")
    public McpTool updateMcpTool(McpTool mcpTool) {
        long mcpToolId = Objects.requireNonNull(mcpTool.getId());

        Optional<McpTool> currentMcpToolOptional = mcpServerAccessFacade.fetchMcpTool(mcpToolId);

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
        McpServer mcpServer = mcpServerAccessFacade.getMcpServer(mcpServerId);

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
