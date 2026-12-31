/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.domain;

import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("scim_group_workspace_role")
public class ScimGroupWorkspaceRole {

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("custom_role_id")
    private Long customRoleId;

    @Id
    private Long id;

    @Column("identity_provider_id")
    private Long identityProviderId;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column("position")
    private int position;

    @Column("scim_group_id")
    private Long scimGroupId;

    @Version
    private int version;

    @Column("workspace_id")
    private Long workspaceId;

    @Column("workspace_role")
    private Integer workspaceRole;

    private ScimGroupWorkspaceRole() {
    }

    public ScimGroupWorkspaceRole(
        long identityProviderId, long scimGroupId, long workspaceId, @Nullable WorkspaceRole workspaceRole,
        @Nullable Long customRoleId, int position) {

        this.identityProviderId = identityProviderId;
        this.scimGroupId = scimGroupId;
        this.workspaceId = workspaceId;
        this.position = position;

        assignRole(workspaceRole, customRoleId);
    }

    public final void assignRole(@Nullable WorkspaceRole workspaceRole, @Nullable Long customRoleId) {
        Assert.isTrue(
            (workspaceRole == null) != (customRoleId == null),
            "Exactly one of 'workspaceRole' and 'customRoleId' must be supplied");

        this.workspaceRole = workspaceRole == null ? null : workspaceRole.ordinal();
        this.customRoleId = customRoleId;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public @Nullable Long getCustomRoleId() {
        return customRoleId;
    }

    public Long getId() {
        return id;
    }

    public Long getIdentityProviderId() {
        return identityProviderId;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public int getPosition() {
        return position;
    }

    public Long getScimGroupId() {
        return scimGroupId;
    }

    public int getVersion() {
        return version;
    }

    public Long getWorkspaceId() {
        return workspaceId;
    }

    public @Nullable WorkspaceRole getWorkspaceRole() {
        return workspaceRole == null ? null : WorkspaceRole.values()[workspaceRole];
    }

    public void setPosition(int position) {
        this.position = position;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (object == null || getClass() != object.getClass()) {
            return false;
        }

        ScimGroupWorkspaceRole scimGroupWorkspaceRole = (ScimGroupWorkspaceRole) object;

        return id != null && Objects.equals(id, scimGroupWorkspaceRole.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "ScimGroupWorkspaceRole{" +
            "id=" + id +
            ", identityProviderId=" + identityProviderId +
            ", scimGroupId=" + scimGroupId +
            ", workspaceId=" + workspaceId +
            ", workspaceRole=" + workspaceRole +
            ", customRoleId=" + customRoleId +
            ", position=" + position +
            ", version=" + version +
            '}';
    }
}
