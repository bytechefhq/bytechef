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
@Table("app_conversation_message")
public class AppConversationMessage {

    @Column("client_message_id")
    private @Nullable String clientMessageId;

    @Column("conversation_id")
    private AggregateReference<AppConversation, Long> conversationId;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("end_reason")
    private @Nullable Integer endReason;

    @Column("finished_date")
    private @Nullable Instant finishedDate;

    @Column("heartbeat_date")
    private @Nullable Instant heartbeatDate;

    @Id
    private Long id;

    @Column("job_id")
    private @Nullable Long jobId;

    @Column("last_waited_date")
    private @Nullable Instant lastWaitedDate;

    @Column("paused_text_length")
    private @Nullable Integer pausedTextLength;

    @Column("public_id")
    private String publicId;

    @Column
    private int role;

    @Column
    private int state;

    @Column
    private String text;

    public @Nullable String getClientMessageId() {
        return clientMessageId;
    }

    public void setClientMessageId(@Nullable String clientMessageId) {
        this.clientMessageId = clientMessageId;
    }

    public Long getConversationId() {
        return conversationId.getId();
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = AggregateReference.to(conversationId);
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public @Nullable AppConversationEndReason getEndReason() {
        return endReason == null ? null : AppConversationEndReason.values()[endReason];
    }

    public void setEndReason(@Nullable AppConversationEndReason endReason) {
        this.endReason = endReason == null ? null : endReason.ordinal();
    }

    public @Nullable Instant getFinishedDate() {
        return finishedDate;
    }

    public void setFinishedDate(@Nullable Instant finishedDate) {
        this.finishedDate = finishedDate;
    }

    public @Nullable Instant getHeartbeatDate() {
        return heartbeatDate;
    }

    public void setHeartbeatDate(@Nullable Instant heartbeatDate) {
        this.heartbeatDate = heartbeatDate;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public @Nullable Long getJobId() {
        return jobId;
    }

    public void setJobId(@Nullable Long jobId) {
        this.jobId = jobId;
    }

    public @Nullable Instant getLastWaitedDate() {
        return lastWaitedDate;
    }

    public void setLastWaitedDate(@Nullable Instant lastWaitedDate) {
        this.lastWaitedDate = lastWaitedDate;
    }

    public @Nullable Integer getPausedTextLength() {
        return pausedTextLength;
    }

    public void setPausedTextLength(@Nullable Integer pausedTextLength) {
        this.pausedTextLength = pausedTextLength;
    }

    public String getPublicId() {
        return publicId;
    }

    public void setPublicId(String publicId) {
        this.publicId = publicId;
    }

    public AppConversationMessageRole getRole() {
        return AppConversationMessageRole.values()[role];
    }

    public void setRole(AppConversationMessageRole role) {
        this.role = role.ordinal();
    }

    public AppConversationMessageState getState() {
        return AppConversationMessageState.values()[state];
    }

    public void setState(AppConversationMessageState state) {
        this.state = state.ordinal();
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppConversationMessage that)) {
            return false;
        }

        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
