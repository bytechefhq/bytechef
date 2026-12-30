/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.domain;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_event_request")
public class AppEventRequest {

    @Column("app_event_id")
    private long appEventId;

    @Column("connected_user_id")
    private long connectedUserId;

    @Column("created_date")
    @CreatedDate
    private @Nullable Instant createdDate;

    @Id
    private @Nullable Long id;

    @Column("idempotency_key")
    private @Nullable String idempotencyKey;

    @Column("last_used_date")
    private @Nullable Instant lastUsedDate;

    // The SHA-256 hash in hex of the payload's JSON with sorted object keys
    @Column("payload_hash")
    private @Nullable String payloadHash;

    private AppEventRequest() {
    }

    public AppEventRequest(long connectedUserId, long appEventId, String idempotencyKey, String payloadHash) {
        this.appEventId = appEventId;
        this.connectedUserId = connectedUserId;
        this.idempotencyKey = idempotencyKey;
        this.lastUsedDate = Instant.now();
        this.payloadHash = payloadHash;
    }

    @Override
    public boolean equals(@Nullable Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppEventRequest appEventRequest)) {
            return false;
        }

        return id != null && Objects.equals(id, appEventRequest.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public long getAppEventId() {
        return appEventId;
    }

    public long getConnectedUserId() {
        return connectedUserId;
    }

    public @Nullable Instant getCreatedDate() {
        return createdDate;
    }

    public @Nullable Long getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return Objects.requireNonNull(idempotencyKey);
    }

    public Instant getLastUsedDate() {
        return Objects.requireNonNull(lastUsedDate);
    }

    public String getPayloadHash() {
        return Objects.requireNonNull(payloadHash);
    }

    @Override
    public String toString() {
        return "AppEventRequest{" +
            "id=" + id +
            ", connectedUserId=" + connectedUserId +
            ", appEventId=" + appEventId +
            ", idempotencyKey='" + idempotencyKey + '\'' +
            ", payloadHash='" + payloadHash + '\'' +
            ", createdDate=" + createdDate +
            ", lastUsedDate=" + lastUsedDate +
            '}';
    }
}
