/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.domain;

import com.bytechef.platform.configuration.domain.Environment;
import java.time.Instant;
import java.util.Objects;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * An outside login (OAuth 2 authorization server) whose access tokens the account's embedded MCP servers accept in one
 * environment. Unlike an identity provider, it never signs anyone in to ByteChef itself.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("trusted_login")
public class TrustedLogin {

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column
    private int environment;

    /**
     * The access token claim that carries the external user id of the connected user.
     */
    @Column("external_user_id_claim")
    private String externalUserIdClaim;

    @Id
    private Long id;

    /**
     * Compared exactly with the {@code iss} claim of a token.
     */
    @Column("issuer_uri")
    private String issuerUri;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column
    private String name;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (!(o instanceof TrustedLogin that)) {
            return false;
        }

        return Objects.equals(id, that.id);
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

    public Environment getEnvironment() {
        return Environment.values()[environment];
    }

    public String getExternalUserIdClaim() {
        return externalUserIdClaim;
    }

    public Long getId() {
        return id;
    }

    public String getIssuerUri() {
        return issuerUri;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public String getName() {
        return name;
    }

    public void setEnvironment(Environment environment) {
        if (environment != null) {
            this.environment = environment.ordinal();
        }
    }

    public void setExternalUserIdClaim(String externalUserIdClaim) {
        this.externalUserIdClaim = externalUserIdClaim;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return "TrustedLogin{" +
            "id=" + id +
            ", name='" + name + '\'' +
            ", environment=" + environment +
            ", issuerUri='" + issuerUri + '\'' +
            ", externalUserIdClaim='" + externalUserIdClaim + '\'' +
            ", createdBy='" + createdBy + '\'' +
            ", createdDate=" + createdDate +
            '}';
    }
}
