/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.dto;

import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record McpRequiredRoleDTO(
    @Nullable WorkspaceRole builtInRole, @Nullable Long customRoleId, String name, boolean connectable) {
}
