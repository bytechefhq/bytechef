/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.domain;

import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("mcp_component_role")
public final class McpComponentRole {

    @Column("custom_role_id")
    private @Nullable Long customRoleId;

    @Id
    private @Nullable Long id;

    @Column("mcp_component_id")
    private long mcpComponentId;

    @Column("workspace_role")
    private @Nullable Integer workspaceRole;

    private McpComponentRole() {
    }

    public McpComponentRole(long mcpComponentId, RequiredRoleDTO requiredRole) {
        WorkspaceRole requiredWorkspaceRole = requiredRole.workspaceRole();

        this.customRoleId = requiredRole.customRoleId();
        this.mcpComponentId = mcpComponentId;
        this.workspaceRole = requiredWorkspaceRole == null ? null : requiredWorkspaceRole.ordinal();
    }

    public @Nullable Long getId() {
        return id;
    }

    public long getMcpComponentId() {
        return mcpComponentId;
    }

    public RequiredRoleDTO getRequiredRole() {
        return new RequiredRoleDTO(
            workspaceRole == null ? null : WorkspaceRole.values()[workspaceRole], customRoleId);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof McpComponentRole mcpComponentRole)) {
            return false;
        }

        return id != null && Objects.equals(id, mcpComponentRole.id);
    }

    @Override
    public int hashCode() {
        return McpComponentRole.class.hashCode();
    }

    @Override
    public String toString() {
        return "McpComponentRole{" +
            "id=" + id +
            ", mcpComponentId=" + mcpComponentId +
            ", workspaceRole=" + workspaceRole +
            ", customRoleId=" + customRoleId +
            '}';
    }
}
