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
@Table("app_conversation")
public class AppConversation {

    @Column("agent_key")
    private String agentKey;

    @Column("agent_workflow_uuid")
    private String agentWorkflowUuid;

    @Column("app_instance_id")
    private @Nullable AggregateReference<AppInstance, Long> appInstanceId;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("deletion_start_date")
    private @Nullable Instant deletionStartDate;

    @Id
    private Long id;

    @Column("last_message_date")
    private Instant lastMessageDate;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column("memory_id")
    private String memoryId;

    @Column("memory_key")
    private @Nullable String memoryKey;

    @Column("memory_version")
    private @Nullable Integer memoryVersion;

    @Column("public_id")
    private String publicId;

    @Column("running_message_id")
    private @Nullable Long runningMessageId;

    @Column("user_id")
    private @Nullable Long userId;

    @Version
    private int version;

    public String getAgentKey() {
        return agentKey;
    }

    public void setAgentKey(String agentKey) {
        this.agentKey = agentKey;
    }

    public String getAgentWorkflowUuid() {
        return agentWorkflowUuid;
    }

    public void setAgentWorkflowUuid(String agentWorkflowUuid) {
        this.agentWorkflowUuid = agentWorkflowUuid;
    }

    public @Nullable Long getAppInstanceId() {
        return appInstanceId == null ? null : appInstanceId.getId();
    }

    public void setAppInstanceId(@Nullable Long appInstanceId) {
        this.appInstanceId = appInstanceId == null ? null : AggregateReference.to(appInstanceId);
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public @Nullable Instant getDeletionStartDate() {
        return deletionStartDate;
    }

    public void setDeletionStartDate(@Nullable Instant deletionStartDate) {
        this.deletionStartDate = deletionStartDate;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Instant getLastMessageDate() {
        return lastMessageDate;
    }

    public void setLastMessageDate(Instant lastMessageDate) {
        this.lastMessageDate = lastMessageDate;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public String getMemoryId() {
        return memoryId;
    }

    public void setMemoryId(String memoryId) {
        this.memoryId = memoryId;
    }

    public @Nullable String getMemoryKey() {
        return memoryKey;
    }

    public void setMemoryKey(@Nullable String memoryKey) {
        this.memoryKey = memoryKey;
    }

    public @Nullable Integer getMemoryVersion() {
        return memoryVersion;
    }

    public void setMemoryVersion(@Nullable Integer memoryVersion) {
        this.memoryVersion = memoryVersion;
    }

    public String getPublicId() {
        return publicId;
    }

    public void setPublicId(String publicId) {
        this.publicId = publicId;
    }

    public @Nullable Long getRunningMessageId() {
        return runningMessageId;
    }

    public void setRunningMessageId(@Nullable Long runningMessageId) {
        this.runningMessageId = runningMessageId;
    }

    public @Nullable Long getUserId() {
        return userId;
    }

    public void setUserId(@Nullable Long userId) {
        this.userId = userId;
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

        if (!(object instanceof AppConversation that)) {
            return false;
        }

        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
