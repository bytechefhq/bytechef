/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.audit;

import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class McpComponentRoleAuditMapper implements AuditMapper {

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("mcpComponentId", String.valueOf(auditInvocation.requireArgument("mcpComponentId")));

        if (auditInvocation.result() instanceof RequiredRolesChangeDTO requiredRolesChange) {
            data.put("previousRoles", describe(requiredRolesChange.previousRoles()));
            data.put("roles", describe(requiredRolesChange.currentRoles()));
        }

        return data;
    }

    private static String describe(List<RequiredRoleDTO> requiredRoles) {
        return requiredRoles.stream()
            .map(McpComponentRoleAuditMapper::describe)
            .collect(Collectors.joining(","));
    }

    private static String describe(RequiredRoleDTO requiredRole) {
        WorkspaceRole workspaceRole = requiredRole.workspaceRole();

        return workspaceRole == null ? "CUSTOM_ROLE:" + requiredRole.customRoleId() : workspaceRole.name();
    }
}
