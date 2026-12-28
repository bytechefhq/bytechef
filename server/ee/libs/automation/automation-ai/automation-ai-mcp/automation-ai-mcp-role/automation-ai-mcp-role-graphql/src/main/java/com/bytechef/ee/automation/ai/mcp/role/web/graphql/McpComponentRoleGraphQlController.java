/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.web.graphql;

import com.bytechef.ee.automation.ai.mcp.role.dto.McpComponentRequiredRolesDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.facade.McpComponentRoleFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
public class McpComponentRoleGraphQlController {

    private final McpComponentRoleFacade mcpComponentRoleFacade;

    @SuppressFBWarnings("EI")
    public McpComponentRoleGraphQlController(McpComponentRoleFacade mcpComponentRoleFacade) {
        this.mcpComponentRoleFacade = mcpComponentRoleFacade;
    }

    @QueryMapping
    public List<McpComponentRequiredRolesDTO> mcpComponentRequiredRoles(@Argument long mcpServerId) {
        return mcpComponentRoleFacade.getMcpServerRequiredRoles(mcpServerId);
    }

    @MutationMapping
    public McpComponentRequiredRolesDTO updateMcpComponentRequiredRoles(
        @Argument long mcpComponentId, @Argument List<McpRequiredRoleInput> roles) {

        List<RequiredRoleDTO> requiredRoles = roles.stream()
            .map(role -> new RequiredRoleDTO(role.builtInRole(), role.customRoleId()))
            .toList();

        return mcpComponentRoleFacade.updateRequiredRoles(mcpComponentId, requiredRoles);
    }

    public record McpRequiredRoleInput(@Nullable WorkspaceRole builtInRole, @Nullable Long customRoleId) {
    }
}
