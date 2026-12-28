/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.service;

import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRolesChangeDTO;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface McpComponentRoleService {

    long countByCustomRoleId(long customRoleId);

    Map<Long, List<RequiredRoleDTO>> getRequiredRoles(Collection<Long> mcpComponentIds);

    RequiredRolesChangeDTO updateRequiredRoles(long mcpComponentId, List<RequiredRoleDTO> requiredRoles);
}
