/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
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
@Table("app_builder_plan")
public class AppBuilderPlan {

    @Column("app_id")
    private AggregateReference<App, Long> appId;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Id
    private Long id;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column("known_workflow_uuids")
    private String knownWorkflowUuids;

    @Column
    private String plan;

    @Column("plan_deployment_done")
    private boolean planDeploymentDone;

    @Column("project_created")
    private boolean projectCreated;

    @Version
    private int version;

    public AppBuilderPlan() {
    }

    public AppBuilderPlan(long appId, String plan, boolean projectCreated, List<String> knownWorkflowUuids) {
        setAppId(appId);
        setKnownWorkflowUuids(knownWorkflowUuids);
        setPlan(plan);
        setProjectCreated(projectCreated);
    }

    public Long getAppId() {
        return appId.getId();
    }

    public void setAppId(Long appId) {
        this.appId = AggregateReference.to(appId);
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

    public void setId(Long id) {
        this.id = id;
    }

    public List<String> getKnownWorkflowUuids() {
        return JsonUtils.readList(knownWorkflowUuids, String.class);
    }

    public void setKnownWorkflowUuids(List<String> knownWorkflowUuids) {
        this.knownWorkflowUuids = JsonUtils.write(knownWorkflowUuids);
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public boolean isPlanDeploymentDone() {
        return planDeploymentDone;
    }

    public void setPlanDeploymentDone(boolean planDeploymentDone) {
        this.planDeploymentDone = planDeploymentDone;
    }

    public boolean isProjectCreated() {
        return projectCreated;
    }

    public void setProjectCreated(boolean projectCreated) {
        this.projectCreated = projectCreated;
    }

    public int getVersion() {
        return version;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppBuilderPlan that)) {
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
        return "AppBuilderPlan{id=" + id + ", appId=" + (appId == null ? null : appId.getId()) + ", projectCreated=" +
            projectCreated + ", planDeploymentDone=" + planDeploymentDone + '}';
    }
}
