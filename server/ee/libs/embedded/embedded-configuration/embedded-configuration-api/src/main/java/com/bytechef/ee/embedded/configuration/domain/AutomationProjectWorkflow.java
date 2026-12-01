/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.domain;

import com.bytechef.automation.configuration.domain.Project;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("automation_project_workflow")
public class AutomationProjectWorkflow {

    @Id
    private Long id;

    @Column("multiple_copies_allowed")
    private boolean multipleCopiesAllowed;

    @Column("permission_expression")
    private String permissionExpression;

    @Column("project_id")
    private AggregateReference<Project, Long> projectId;

    @Column("references_allowed")
    private boolean referencesAllowed = true;

    @Column("workflow_uuid")
    private UUID workflowUuid;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Version
    private int version;

    public AutomationProjectWorkflow() {
    }

    public AutomationProjectWorkflow(long projectId, UUID workflowUuid) {
        this.projectId = AggregateReference.to(projectId);
        this.workflowUuid = workflowUuid;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (!(o instanceof AutomationProjectWorkflow that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public Long getId() {
        return id;
    }

    public String getPermissionExpression() {
        return permissionExpression;
    }

    public Long getProjectId() {
        return projectId.getId();
    }

    public int getVersion() {
        return version;
    }

    public UUID getWorkflowUuid() {
        return workflowUuid;
    }

    public boolean isMultipleCopiesAllowed() {
        return multipleCopiesAllowed;
    }

    public boolean isReferencesAllowed() {
        return referencesAllowed;
    }

    public void setMultipleCopiesAllowed(boolean multipleCopiesAllowed) {
        this.multipleCopiesAllowed = multipleCopiesAllowed;
    }

    public void setPermissionExpression(String permissionExpression) {
        this.permissionExpression = permissionExpression;
    }

    public void setReferencesAllowed(boolean referencesAllowed) {
        this.referencesAllowed = referencesAllowed;
    }

    @Override
    public String toString() {
        return "AutomationProjectWorkflow{" +
            "id=" + id +
            ", projectId=" + projectId +
            ", workflowUuid=" + workflowUuid +
            ", permissionExpression='" + permissionExpression + '\'' +
            ", multipleCopiesAllowed=" + multipleCopiesAllowed +
            ", referencesAllowed=" + referencesAllowed +
            ", createdBy='" + createdBy + '\'' +
            ", createdDate=" + createdDate +
            ", lastModifiedBy='" + lastModifiedBy + '\'' +
            ", lastModifiedDate=" + lastModifiedDate +
            ", version=" + version +
            '}';
    }
}
