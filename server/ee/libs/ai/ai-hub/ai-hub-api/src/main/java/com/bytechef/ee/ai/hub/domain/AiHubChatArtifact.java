/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("ai_hub_chat_artifact")
public class AiHubChatArtifact {

    @Id
    private Long id;

    @Column("chat_id")
    private long chatId;

    @Column("artifact_type")
    private int type;

    @Column("action")
    private int action;

    @Column("artifact_id")
    private String artifactId;

    @Column("artifact_name")
    private String artifactName;

    @Column("metadata_json")
    private String metadataJson;

    @Column("created_at")
    private LocalDateTime createdAt;

    public AiHubChatArtifact() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getChatId() {
        return chatId;
    }

    public void setChatId(long chatId) {
        this.chatId = chatId;
    }

    public AiHubChatArtifactType getType() {
        return AiHubChatArtifactType.values()[type];
    }

    public void setType(AiHubChatArtifactType type) {
        this.type = type.ordinal();
    }

    public AiHubChatArtifactAction getAction() {
        return AiHubChatArtifactAction.values()[action];
    }

    public void setAction(AiHubChatArtifactAction action) {
        this.action = action.ordinal();
    }

    public String getArtifactId() {
        return artifactId;
    }

    public void setArtifactId(String artifactId) {
        this.artifactId = artifactId;
    }

    public String getArtifactName() {
        return artifactName;
    }

    public void setArtifactName(String artifactName) {
        this.artifactName = artifactName;
    }

    public String getMetadataJson() {
        return metadataJson;
    }

    public void setMetadataJson(String metadataJson) {
        this.metadataJson = metadataJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object other) {
        if (other == null || getClass() != other.getClass()) {
            return false;
        }

        AiHubChatArtifact that = (AiHubChatArtifact) other;

        if (id == null) {
            return this == that;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AiHubChatArtifact{" +
            "id=" + id +
            ", chatId=" + chatId +
            ", type=" + getType() +
            ", action=" + getAction() +
            ", artifactId='" + artifactId + '\'' +
            ", artifactName='" + artifactName + '\'' +
            ", createdAt=" + createdAt +
            '}';
    }
}
