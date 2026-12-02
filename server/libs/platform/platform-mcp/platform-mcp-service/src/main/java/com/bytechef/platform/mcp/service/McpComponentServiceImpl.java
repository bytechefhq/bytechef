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

package com.bytechef.platform.mcp.service;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.mcp.audit.McpComponentAuditEvents;
import com.bytechef.platform.mcp.audit.McpComponentAuditMapper;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.repository.McpComponentRepository;
import com.bytechef.platform.mcp.repository.McpToolRepository;
import com.bytechef.platform.mcp.security.McpServerConnectionAccessResolver;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.NonPlatformUserAuthentication;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of the {@link McpComponentService} interface.
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
public class McpComponentServiceImpl implements McpComponentService {

    private final McpComponentRepository mcpComponentRepository;
    private final ObjectProvider<McpServerConnectionAccessResolver> mcpServerConnectionAccessResolvers;
    private final List<McpComponentConnectionUsageChecker> mcpComponentConnectionUsageCheckers;
    private final McpToolRepository mcpToolRepository;

    @SuppressFBWarnings("EI")
    public McpComponentServiceImpl(
        McpComponentRepository mcpComponentRepository,
        ObjectProvider<McpServerConnectionAccessResolver> mcpServerConnectionAccessResolvers,
        List<McpComponentConnectionUsageChecker> mcpComponentConnectionUsageCheckers,
        McpToolRepository mcpToolRepository) {

        this.mcpComponentRepository = mcpComponentRepository;
        this.mcpServerConnectionAccessResolvers = mcpServerConnectionAccessResolvers;
        this.mcpComponentConnectionUsageCheckers = mcpComponentConnectionUsageCheckers;
        this.mcpToolRepository = mcpToolRepository;
    }

    @Override
    @Audited(event = McpComponentAuditEvents.MCP_COMPONENT_CREATED, mapper = McpComponentAuditMapper.class, data = {
        @AuditData(key = "mcpComponentId", value = "#result?.id"),
        @AuditData(key = "mcpServerId", value = "#mcpComponent.mcpServerId"),
        @AuditData(key = "componentName", value = "#mcpComponent.componentName"),
        @AuditData(key = "componentVersion", value = "#mcpComponent.componentVersion")
    })
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent create(McpComponent mcpComponent) {
        checkConnectionAccess(mcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        validateNotOnServer(mcpComponent);
        checkConnectionUsage(mcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        return saveNew(mcpComponent);
    }

    @Override
    @Audited(event = McpComponentAuditEvents.MCP_COMPONENT_CREATED, mapper = McpComponentAuditMapper.class, data = {
        @AuditData(key = "mcpComponentId", value = "#result?.id"),
        @AuditData(key = "mcpServerId", value = "#mcpComponent.mcpServerId"),
        @AuditData(key = "componentName", value = "#mcpComponent.componentName"),
        @AuditData(key = "componentVersion", value = "#mcpComponent.componentVersion")
    })
    @PreAuthorize("hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')")
    public McpComponent create(McpComponent mcpComponent, List<McpTool> mcpTools) {
        checkConnectionAccess(mcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        validateNotOnServer(mcpComponent);
        checkConnectionUsage(mcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        McpComponent savedMcpComponent = saveNew(mcpComponent);

        for (McpTool mcpTool : mcpTools) {
            mcpToolRepository.save(new McpTool(mcpTool.getName(), mcpTool.getParameters(), savedMcpComponent.getId()));
        }

        return savedMcpComponent;
    }

    @Override
    @Audited(event = McpComponentAuditEvents.MCP_COMPONENT_UPDATED, mapper = McpComponentAuditMapper.class, data = {
        @AuditData(key = "mcpComponentId", value = "#mcpComponent.id"),
        @AuditData(key = "mcpServerId", value = "#result?.mcpServerId"),
        @AuditData(key = "componentName", value = "#result?.componentName"),
        @AuditData(key = "componentVersion", value = "#result?.componentVersion")
    })
    @PreAuthorize("hasPermission(#mcpComponent.id, 'McpComponent', 'MCP_EDIT')")
    public McpComponent update(
        McpComponent mcpComponent, @Nullable Set<String> requiredAuthorities, List<McpTool> mcpTools) {

        McpComponent currentMcpComponent = OptionalUtils.get(mcpComponentRepository.findById(mcpComponent.getId()));

        Long connectionId = mcpComponent.getConnectionId();

        if (!Objects.equals(connectionId, currentMcpComponent.getConnectionId())) {
            checkConnectionAccess(currentMcpComponent.getMcpServerId(), connectionId);
        }

        validateConnectionNotUsedBySibling(currentMcpComponent, connectionId);
        checkConnectionUsage(currentMcpComponent.getMcpServerId(), mcpComponent.getConnectionId());

        currentMcpComponent.setConnectionId(mcpComponent.getConnectionId());
        currentMcpComponent.setVersion(mcpComponent.getVersion());

        if (requiredAuthorities != null) {
            currentMcpComponent.setRequiredAuthorities(requiredAuthorities);
        }

        McpComponent updatedMcpComponent = mcpComponentRepository.save(currentMcpComponent);

        Map<String, Boolean> enabledByToolName = new HashMap<>();

        for (McpTool currentMcpTool : mcpToolRepository.findAllByMcpComponentId(updatedMcpComponent.getId())) {
            enabledByToolName.put(currentMcpTool.getName(), currentMcpTool.isEnabled());

            mcpToolRepository.delete(currentMcpTool);
        }

        for (McpTool mcpTool : mcpTools) {
            McpTool newMcpTool = new McpTool(mcpTool.getName(), mcpTool.getParameters(), updatedMcpComponent.getId());

            newMcpTool.setEnabled(enabledByToolName.getOrDefault(mcpTool.getName(), true));

            mcpToolRepository.save(newMcpTool);
        }

        return updatedMcpComponent;
    }

    @Override
    @Audited(event = McpComponentAuditEvents.MCP_COMPONENT_DELETED, mapper = McpComponentAuditMapper.class, data = {
        @AuditData(key = "mcpComponentId", value = "#mcpComponentId")
    })
    public void delete(long mcpComponentId) {
        McpComponent mcpComponent = OptionalUtils.get(mcpComponentRepository.findById(mcpComponentId));

        mcpToolRepository.deleteAll(mcpToolRepository.findAllByMcpComponentId(mcpComponent.getId()));

        mcpComponentRepository.delete(mcpComponent);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<McpComponent> fetchMcpComponent(long mcpComponentId) {
        return mcpComponentRepository.findById(mcpComponentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> fetchMcpComponentMcpServerId(long mcpComponentId) {
        return mcpComponentRepository.findById(mcpComponentId)
            .map(McpComponent::getMcpServerId);
    }

    @Override
    public McpComponent getMcpComponent(long mcpComponentId) {
        return OptionalUtils.get(mcpComponentRepository.findById(mcpComponentId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<McpComponent> getMcpComponentsByComponentName(String componentName) {
        return mcpComponentRepository.findAllByComponentName(componentName);
    }

    @Override
    @PreAuthorize("isTenantAdmin()")
    public List<McpComponent> getMcpComponents() {
        if (NonPlatformUserAuthentication.isCurrent()) {
            throw new AccessDeniedException("A connected user may not list every MCP component");
        }

        return mcpComponentRepository.findAll();
    }

    @Override
    public List<McpComponent> getMcpServerMcpComponents(long mcpServerId) {
        return mcpComponentRepository.findAllByMcpServerId(mcpServerId);
    }

    private void checkConnectionAccess(long mcpServerId, @Nullable Long connectionId) {
        if (connectionId == null || SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN)) {
            return;
        }

        boolean granted = mcpServerConnectionAccessResolvers.orderedStream()
            .anyMatch(resolver -> resolver.isMcpServerConnection(mcpServerId, connectionId));

        if (!granted) {
            throw new AccessDeniedException(
                "Connection %d cannot be used by MCP server %d".formatted(connectionId, mcpServerId));
        }
    }

    private void checkConnectionUsage(Long mcpServerId, Long connectionId) {
        if (connectionId == null) {
            return;
        }

        for (McpComponentConnectionUsageChecker mcpComponentConnectionUsageChecker : mcpComponentConnectionUsageCheckers) {

            mcpComponentConnectionUsageChecker.checkConnectionUsage(
                Objects.requireNonNull(mcpServerId, "mcpServerId"), connectionId);
        }
    }

    private static String getAlreadyOnServerMessage(McpComponent mcpComponent) {
        if (mcpComponent.getConnectionId() != null) {
            return ("Component %s version %d is already added to this MCP server with this connection. Pick another " +
                "connection.").formatted(mcpComponent.getComponentName(), mcpComponent.getComponentVersion());
        }

        return "Component %s version %d is already added to this MCP server. Edit its tools instead.".formatted(
            mcpComponent.getComponentName(), mcpComponent.getComponentVersion());
    }

    private McpComponent saveNew(McpComponent mcpComponent) {
        try {
            return mcpComponentRepository.save(mcpComponent);
        } catch (DuplicateKeyException duplicateKeyException) {
            throw new IllegalArgumentException(getAlreadyOnServerMessage(mcpComponent), duplicateKeyException);
        }
    }

    private void validateConnectionNotUsedBySibling(McpComponent currentMcpComponent, @Nullable Long connectionId) {
        List<McpComponent> siblingMcpComponents =
            mcpComponentRepository.findAllByComponentNameAndComponentVersionAndMcpServerId(
                currentMcpComponent.getComponentName(), currentMcpComponent.getComponentVersion(),
                currentMcpComponent.getMcpServerId());

        for (McpComponent siblingMcpComponent : siblingMcpComponents) {
            if (!Objects.equals(siblingMcpComponent.getId(), currentMcpComponent.getId()) &&
                Objects.equals(siblingMcpComponent.getConnectionId(), connectionId)) {

                McpComponent attemptedMcpComponent = new McpComponent(
                    currentMcpComponent.getComponentName(), currentMcpComponent.getComponentVersion(),
                    currentMcpComponent.getMcpServerId(), connectionId);

                throw new IllegalArgumentException(getAlreadyOnServerMessage(attemptedMcpComponent));
            }
        }
    }

    private void validateNotOnServer(McpComponent mcpComponent) {
        Long connectionId = mcpComponent.getConnectionId();

        boolean exists = connectionId == null
            ? mcpComponentRepository.existsByComponentNameAndComponentVersionAndMcpServerIdAndConnectionIdIsNull(
                mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpComponent.getMcpServerId())
            : mcpComponentRepository.existsByComponentNameAndComponentVersionAndMcpServerIdAndConnectionId(
                mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpComponent.getMcpServerId(),
                connectionId);

        if (exists) {
            throw new IllegalArgumentException(getAlreadyOnServerMessage(mcpComponent));
        }
    }
}
