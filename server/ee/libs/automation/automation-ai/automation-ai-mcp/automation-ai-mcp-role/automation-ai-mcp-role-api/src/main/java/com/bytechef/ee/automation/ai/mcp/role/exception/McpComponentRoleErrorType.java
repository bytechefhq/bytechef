/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.exception;

import com.bytechef.ee.automation.ai.mcp.role.domain.McpComponentRole;
import com.bytechef.exception.AbstractErrorType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class McpComponentRoleErrorType extends AbstractErrorType {

    public static final McpComponentRoleErrorType CUSTOM_ROLE_NOT_FOUND = new McpComponentRoleErrorType(100);
    public static final McpComponentRoleErrorType CUSTOM_ROLE_CANNOT_CONNECT = new McpComponentRoleErrorType(101);
    public static final McpComponentRoleErrorType MCP_SERVER_NOT_SUPPORTED = new McpComponentRoleErrorType(102);

    private McpComponentRoleErrorType(int errorKey) {
        super(McpComponentRole.class, errorKey);
    }
}
