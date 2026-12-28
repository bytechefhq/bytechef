/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.facade;

import com.bytechef.ee.automation.ai.mcp.role.dto.McpComponentRequiredRolesDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface McpComponentRoleFacade {

    List<McpComponentRequiredRolesDTO> getMcpServerRequiredRoles(long mcpServerId);

    McpComponentRequiredRolesDTO updateRequiredRoles(long mcpComponentId, List<RequiredRoleDTO> requiredRoles);
}
