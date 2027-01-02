/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.file.storage.domain.FileEntry;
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
@Table("app_conversation_file")
public class AppConversationFile {

    @Column("app_instance_id")
    private @Nullable AggregateReference<AppInstance, Long> appInstanceId;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column
    private int environment;

    @Column
    private FileEntry file;

    @Id
    private Long id;

    @Column("message_id")
    private @Nullable AggregateReference<AppConversationMessage, Long> messageId;

    @Column
    private String name;

    @Column("public_id")
    private String publicId;

    @Column("run_file")
    private @Nullable FileEntry runFile;

    @Column
    private long size;

    @Column
    private int type;

    @Column("user_id")
    private @Nullable Long userId;

    @Column("workspace_id")
    private long workspaceId;

    public @Nullable Long getAppInstanceId() {
        return appInstanceId == null ? null : appInstanceId.getId();
    }

    public void setAppInstanceId(@Nullable Long appInstanceId) {
        this.appInstanceId = appInstanceId == null ? null : AggregateReference.to(appInstanceId);
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public int getEnvironment() {
        return environment;
    }

    public void setEnvironment(int environment) {
        this.environment = environment;
    }

    public FileEntry getFile() {
        return file;
    }

    public void setFile(FileEntry file) {
        this.file = file;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public @Nullable Long getMessageId() {
        return messageId == null ? null : messageId.getId();
    }

    public void setMessageId(@Nullable Long messageId) {
        this.messageId = messageId == null ? null : AggregateReference.to(messageId);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPublicId() {
        return publicId;
    }

    public void setPublicId(String publicId) {
        this.publicId = publicId;
    }

    public @Nullable FileEntry getRunFile() {
        return runFile;
    }

    public void setRunFile(@Nullable FileEntry runFile) {
        this.runFile = runFile;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    public AppConversationFileType getType() {
        return AppConversationFileType.values()[type];
    }

    public void setType(AppConversationFileType type) {
        this.type = type.ordinal();
    }

    public @Nullable Long getUserId() {
        return userId;
    }

    public void setUserId(@Nullable Long userId) {
        this.userId = userId;
    }

    public long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(long workspaceId) {
        this.workspaceId = workspaceId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppConversationFile that)) {
            return false;
        }

        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
