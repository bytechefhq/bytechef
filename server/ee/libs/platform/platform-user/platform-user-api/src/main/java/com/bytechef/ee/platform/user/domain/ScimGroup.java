/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.domain;

import java.time.Instant;
import java.util.Locale;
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

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("scim_group")
public class ScimGroup {

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @CreatedDate
    @Column("created_date")
    private Instant createdDate;

    @Column("display_name")
    private String displayName;

    @Column("display_name_key")
    private String displayNameKey;

    @Column("external_id")
    private @Nullable String externalId;

    @Id
    private Long id;

    @Column("identity_provider_id")
    private long identityProviderId;

    @LastModifiedBy
    @Column("last_modified_by")
    private String lastModifiedBy;

    @LastModifiedDate
    @Column("last_modified_date")
    private Instant lastModifiedDate;

    @Version
    private int version;

    public static String toDisplayNameKey(String displayName) {
        return displayName.toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof ScimGroup scimGroup)) {
            return false;
        }

        return id != null && Objects.equals(id, scimGroup.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDisplayNameKey() {
        return displayNameKey;
    }

    public @Nullable String getExternalId() {
        return externalId;
    }

    public Long getId() {
        return id;
    }

    public long getIdentityProviderId() {
        return identityProviderId;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public int getVersion() {
        return version;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
        this.displayNameKey = toDisplayNameKey(displayName);
    }

    public void setExternalId(@Nullable String externalId) {
        this.externalId = externalId;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setIdentityProviderId(long identityProviderId) {
        this.identityProviderId = identityProviderId;
    }

    @Override
    public String toString() {
        return "ScimGroup{" +
            "id=" + id +
            ", identityProviderId=" + identityProviderId +
            ", displayName='" + displayName + '\'' +
            ", externalId='" + externalId + '\'' +
            ", version=" + version +
            '}';
    }
}
