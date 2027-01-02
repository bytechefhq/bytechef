/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_accepted_source")
public class AppAcceptedSource {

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

    @Column("previous_sha256")
    private @Nullable String previousSha256;

    @Column
    private String sha256;

    @Column("source_read")
    private boolean sourceRead;

    public AppAcceptedSource() {
    }

    public AppAcceptedSource(long appId, String sha256, @Nullable String previousSha256) {
        this.appId = AggregateReference.to(appId);
        this.previousSha256 = previousSha256;
        this.sha256 = sha256;
    }

    public Long getAppId() {
        return appId.getId();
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

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public @Nullable String getPreviousSha256() {
        return previousSha256;
    }

    public String getSha256() {
        return sha256;
    }

    public boolean isSourceRead() {
        return sourceRead;
    }

    public void setSourceRead(boolean sourceRead) {
        this.sourceRead = sourceRead;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppAcceptedSource that)) {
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
        return "AppAcceptedSource{id=" + id + ", appId=" + (appId == null ? null : appId.getId()) + ", sha256='" +
            sha256 + "', sourceRead=" + sourceRead + '}';
    }
}
