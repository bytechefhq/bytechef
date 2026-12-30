/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import com.bytechef.platform.ai.llm.ReasoningEffort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("ai_hub_tool_approval")
public final class AiHubToolApproval {

    public enum Status {
        PENDING, APPROVED, REJECTED, EXPIRED, SUPERSEDED, FAILED
    }

    @Id
    private Long id;

    @Column("chat_id")
    private long chatId;

    @Column("requested_by_user_id")
    private long requestedByUserId;

    @Column("tool_name")
    private String toolName;

    @Column("component_name")
    private @Nullable String componentName;

    @Column("arguments")
    private String arguments;

    @Column("labelled_arguments")
    private @Nullable String labelledArguments;

    @Column
    private int status;

    @Column
    private String mode;

    @Column("llm_provider")
    private @Nullable String llmProvider;

    @Column("llm_model")
    private @Nullable String llmModel;

    @Column("llm_reasoning_effort")
    private @Nullable ReasoningEffort llmReasoningEffort;

    @Column("applied_skill_ids")
    private @Nullable String appliedSkillIds;

    @Column("decided_by_user_id")
    private @Nullable Long decidedByUserId;

    @Column
    private @Nullable String comment;

    @Column("tool_call_id")
    private @Nullable String toolCallId;

    @Column("expires_at")
    private Instant expiresAt;

    @Column("execution_error")
    private @Nullable String executionError;

    @Column("created_by")
    @CreatedBy
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Version
    private int version;

    public AiHubToolApproval() {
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

    public long getRequestedByUserId() {
        return requestedByUserId;
    }

    public void setRequestedByUserId(long requestedByUserId) {
        this.requestedByUserId = requestedByUserId;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public @Nullable String getComponentName() {
        return componentName;
    }

    public void setComponentName(@Nullable String componentName) {
        this.componentName = componentName;
    }

    public String getArguments() {
        return arguments;
    }

    public void setArguments(String arguments) {
        this.arguments = arguments;
    }

    public String getVisibleArguments() {
        return labelledArguments == null ? arguments : labelledArguments;
    }

    public @Nullable String getLabelledArguments() {
        return labelledArguments;
    }

    public void setLabelledArguments(@Nullable String labelledArguments) {
        this.labelledArguments = labelledArguments;
    }

    public Status getStatus() {
        return Status.values()[status];
    }

    public void setStatus(Status status) {
        this.status = status.ordinal();
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public @Nullable String getLlmProvider() {
        return llmProvider;
    }

    public void setLlmProvider(@Nullable String llmProvider) {
        this.llmProvider = llmProvider;
    }

    public @Nullable String getLlmModel() {
        return llmModel;
    }

    public void setLlmModel(@Nullable String llmModel) {
        this.llmModel = llmModel;
    }

    public @Nullable ReasoningEffort getLlmReasoningEffort() {
        return llmReasoningEffort;
    }

    public void setLlmReasoningEffort(@Nullable ReasoningEffort llmReasoningEffort) {
        this.llmReasoningEffort = llmReasoningEffort;
    }

    public List<Long> getAppliedSkillIds() {
        List<Long> skillIds = new ArrayList<>();

        if (appliedSkillIds == null || appliedSkillIds.isBlank()) {
            return skillIds;
        }

        for (String skillId : appliedSkillIds.split(",")) {
            skillIds.add(Long.valueOf(skillId.trim()));
        }

        return skillIds;
    }

    public void setAppliedSkillIds(@Nullable List<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            appliedSkillIds = null;

            return;
        }

        List<String> values = new ArrayList<>();

        for (Long skillId : skillIds) {
            values.add(String.valueOf(skillId));
        }

        appliedSkillIds = String.join(",", values);
    }

    public @Nullable Long getDecidedByUserId() {
        return decidedByUserId;
    }

    public void setDecidedByUserId(@Nullable Long decidedByUserId) {
        this.decidedByUserId = decidedByUserId;
    }

    public @Nullable String getComment() {
        return comment;
    }

    public void setComment(@Nullable String comment) {
        this.comment = comment;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public @Nullable String getToolCallId() {
        return toolCallId;
    }

    public void setToolCallId(@Nullable String toolCallId) {
        this.toolCallId = toolCallId;
    }

    public @Nullable String getExecutionError() {
        return executionError;
    }

    public void setExecutionError(@Nullable String executionError) {
        this.executionError = executionError;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }
}
