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
public record RequiredRoleDTO(@Nullable WorkspaceRole workspaceRole, @Nullable Long customRoleId) {

    public RequiredRoleDTO {
        if ((workspaceRole == null) == (customRoleId == null)) {
            throw new IllegalArgumentException("Exactly one of workspaceRole and customRoleId must be set");
        }
    }

    public static RequiredRoleDTO of(WorkspaceRole workspaceRole) {
        return new RequiredRoleDTO(workspaceRole, null);
    }

    public static RequiredRoleDTO ofCustomRole(long customRoleId) {
        return new RequiredRoleDTO(null, customRoleId);
    }
}
