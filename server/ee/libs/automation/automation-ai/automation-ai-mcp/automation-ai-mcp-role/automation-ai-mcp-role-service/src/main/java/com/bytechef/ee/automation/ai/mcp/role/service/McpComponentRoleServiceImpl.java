/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.service;

import com.bytechef.ee.automation.ai.mcp.role.audit.McpComponentRoleAuditEvents;
import com.bytechef.ee.automation.ai.mcp.role.audit.McpComponentRoleAuditMapper;
import com.bytechef.ee.automation.ai.mcp.role.domain.McpComponentRole;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import com.bytechef.ee.automation.ai.mcp.role.repository.McpComponentRoleRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
public class McpComponentRoleServiceImpl implements McpComponentRoleService {

    private final McpComponentRoleRepository mcpComponentRoleRepository;

    @SuppressFBWarnings("EI")
    public McpComponentRoleServiceImpl(McpComponentRoleRepository mcpComponentRoleRepository) {
        this.mcpComponentRoleRepository = mcpComponentRoleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public long countByCustomRoleId(long customRoleId) {
        return mcpComponentRoleRepository.countByCustomRoleId(customRoleId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<RequiredRoleDTO>> getRequiredRoles(Collection<Long> mcpComponentIds) {
        if (mcpComponentIds.isEmpty()) {
            return Map.of();
        }

        return mcpComponentRoleRepository.findAllByMcpComponentIdInOrderById(mcpComponentIds)
            .stream()
            .collect(
                Collectors.groupingBy(
                    McpComponentRole::getMcpComponentId, LinkedHashMap::new,
                    Collectors.mapping(McpComponentRole::getRequiredRole, Collectors.toList())));
    }

    @Audited(
        event = McpComponentRoleAuditEvents.MCP_COMPONENT_REQUIRED_ROLES_UPDATED,
        mapper = McpComponentRoleAuditMapper.class)
    @Override
    public RequiredRolesChangeDTO updateRequiredRoles(long mcpComponentId, List<RequiredRoleDTO> requiredRoles) {
        mcpComponentRoleRepository.lockMcpComponent(mcpComponentId);

        List<RequiredRoleDTO> previousRoles = mcpComponentRoleRepository
            .findAllByMcpComponentIdInOrderById(List.of(mcpComponentId))
            .stream()
            .map(McpComponentRole::getRequiredRole)
            .toList();
        List<RequiredRoleDTO> currentRoles = requiredRoles.stream()
            .distinct()
            .toList();

        mcpComponentRoleRepository.deleteAllByMcpComponentId(mcpComponentId);

        mcpComponentRoleRepository.saveAll(
            currentRoles.stream()
                .map(requiredRole -> new McpComponentRole(mcpComponentId, requiredRole))
                .toList());

        return new RequiredRolesChangeDTO(mcpComponentId, previousRoles, currentRoles);
    }
}
