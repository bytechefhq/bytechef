/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_needs_proposal")
public class AppNeedsProposal {

    @Column("app_id")
    private AggregateReference<App, Long> appId;

    @Column
    private String choices;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Id
    private Long id;

    @Column("needs_hash")
    private String needsHash;

    @Column
    private String plan;

    @Column("workflow_project_deployment_id")
    private @Nullable Long workflowProjectDeploymentId;

    public AppNeedsProposal() {
    }

    public AppNeedsProposal(
        long appId, String needsHash, String plan, AppNeedChoices choices,
        @Nullable Long workflowProjectDeploymentId) {

        this.appId = AggregateReference.to(appId);
        this.choices = JsonUtils.write(choices);
        this.needsHash = needsHash;
        this.plan = plan;
        this.workflowProjectDeploymentId = workflowProjectDeploymentId;
    }

    public Long getAppId() {
        return appId.getId();
    }

    public AppNeedChoices getChoices() {
        return JsonUtils.read(choices, AppNeedChoices.class);
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public Long getId() {
        return id;
    }

    public String getNeedsHash() {
        return needsHash;
    }

    public String getPlan() {
        return plan;
    }

    public @Nullable Long getWorkflowProjectDeploymentId() {
        return workflowProjectDeploymentId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppNeedsProposal that)) {
            return false;
        }

        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AppNeedsProposal{id=" + id + ", appId=" + (appId == null ? null : appId.getId()) + ", createdDate=" +
            createdDate + '}';
    }
}
