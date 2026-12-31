/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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
@Table("app_conversation_request")
public class AppConversationRequest {

    @Column("closed_date")
    private @Nullable Instant closedDate;

    @Column
    private String content;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column
    private int decider;

    @Column("expires_date")
    private @Nullable Instant expiresDate;

    @Column
    private String fingerprint;

    @Id
    private Long id;

    @Column
    private int kind;

    @Column("message_id")
    private AggregateReference<AppConversationMessage, Long> messageId;

    @Column("public_id")
    private String publicId;

    @Column
    private int state;

    public AppConversationRequest() {
    }

    public AppConversationRequest(
        long messageId, AppConversationRequestKind kind, AppConversationRequestDecider decider,
        AppConversationRequestContent content, String fingerprint, @Nullable Instant expiresDate) {

        this.content = JsonUtils.write(content);
        this.decider = decider.ordinal();
        this.expiresDate = expiresDate;
        this.fingerprint = fingerprint;
        this.kind = kind.ordinal();
        this.messageId = AggregateReference.to(messageId);
        this.publicId = String.valueOf(UUID.randomUUID());
        this.state = AppConversationRequestState.OPEN.ordinal();
    }

    public @Nullable Instant getClosedDate() {
        return closedDate;
    }

    public AppConversationRequestContent getContent() {
        return JsonUtils.read(content, AppConversationRequestContent.class);
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public AppConversationRequestDecider getDecider() {
        return AppConversationRequestDecider.values()[decider];
    }

    public @Nullable Instant getExpiresDate() {
        return expiresDate;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public Long getId() {
        return id;
    }

    public AppConversationRequestKind getKind() {
        return AppConversationRequestKind.values()[kind];
    }

    public Long getMessageId() {
        return messageId.getId();
    }

    public String getPublicId() {
        return publicId;
    }

    public AppConversationRequestState getState() {
        return AppConversationRequestState.values()[state];
    }

    public boolean isOpen() {
        return getState() == AppConversationRequestState.OPEN;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppConversationRequest appConversationRequest)) {
            return false;
        }

        return id != null && Objects.equals(id, appConversationRequest.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AppConversationRequest{" +
            "id=" + id +
            ", publicId='" + publicId + '\'' +
            ", messageId=" + messageId +
            ", kind=" + kind +
            ", state=" + state +
            ", decider=" + decider +
            ", createdDate=" + createdDate +
            ", closedDate=" + closedDate +
            ", expiresDate=" + expiresDate +
            '}';
    }
}
