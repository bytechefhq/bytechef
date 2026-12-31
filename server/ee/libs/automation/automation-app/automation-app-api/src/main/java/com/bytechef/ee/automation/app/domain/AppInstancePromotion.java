/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.data.jdbc.wrapper.MapWrapper;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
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
 * One promotion of an app version into a target app instance from a source app instance of the same lineage. At most
 * one promotion per target is open, that is {@link AppInstancePromotionStatus#DEPLOYING} or
 * {@link AppInstancePromotionStatus#BINDINGS_ONLY}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_instance_promotion")
public class AppInstancePromotion {

    @Column("app_deployment_id")
    private @Nullable Long appDeploymentId;

    @Column("app_version_id")
    private AggregateReference<AppVersion, Long> appVersionId;

    @Column
    private @Nullable MapWrapper changes;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column
    private boolean dismissed;

    @Id
    private Long id;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column
    private @Nullable String reason;

    @Column("source_app_instance_id")
    private @Nullable AggregateReference<AppInstance, Long> sourceAppInstanceId;

    @Column
    private int status;

    @Column("target_app_instance_id")
    private AggregateReference<AppInstance, Long> targetAppInstanceId;

    @Version
    private int version;

    public AppInstancePromotion() {
    }

    public @Nullable Long getAppDeploymentId() {
        return appDeploymentId;
    }

    public void setAppDeploymentId(@Nullable Long appDeploymentId) {
        this.appDeploymentId = appDeploymentId;
    }

    public Long getAppVersionId() {
        return appVersionId.getId();
    }

    public void setAppVersionId(Long appVersionId) {
        this.appVersionId = AggregateReference.to(appVersionId);
    }

    public Map<String, ?> getChanges() {
        return changes == null ? Map.of() : changes.getMap();
    }

    public void setChanges(@Nullable Map<String, ?> changes) {
        this.changes = changes == null ? null : new MapWrapper(changes);
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public boolean isDismissed() {
        return dismissed;
    }

    public void setDismissed(boolean dismissed) {
        this.dismissed = dismissed;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public void setLastModifiedDate(Instant lastModifiedDate) {
        this.lastModifiedDate = lastModifiedDate;
    }

    public @Nullable String getReason() {
        return reason;
    }

    public void setReason(@Nullable String reason) {
        this.reason = reason;
    }

    public @Nullable Long getSourceAppInstanceId() {
        return sourceAppInstanceId == null ? null : sourceAppInstanceId.getId();
    }

    public void setSourceAppInstanceId(@Nullable Long sourceAppInstanceId) {
        this.sourceAppInstanceId = sourceAppInstanceId == null ? null : AggregateReference.to(sourceAppInstanceId);
    }

    public AppInstancePromotionStatus getStatus() {
        return AppInstancePromotionStatus.values()[status];
    }

    public void setStatus(AppInstancePromotionStatus status) {
        this.status = status.ordinal();
    }

    public Long getTargetAppInstanceId() {
        return targetAppInstanceId.getId();
    }

    public void setTargetAppInstanceId(Long targetAppInstanceId) {
        this.targetAppInstanceId = AggregateReference.to(targetAppInstanceId);
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppInstancePromotion that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AppInstancePromotion{id=" + id + ", targetAppInstanceId="
            + (targetAppInstanceId == null ? null : targetAppInstanceId.getId()) + ", sourceAppInstanceId="
            + getSourceAppInstanceId() + ", appVersionId=" + (appVersionId == null ? null : appVersionId.getId())
            + ", status=" + status + '}';
    }
}
