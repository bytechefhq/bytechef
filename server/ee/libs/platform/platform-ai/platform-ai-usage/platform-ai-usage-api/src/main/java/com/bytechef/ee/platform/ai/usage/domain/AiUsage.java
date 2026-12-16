/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.domain;

import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("ai_usage")
public class AiUsage {

    @Id
    private Long id;

    @Column("agent_id")
    private String agentId;

    @Column("cache_read_tokens")
    private Long cacheReadTokens;

    @Column("cache_write_tokens")
    private Long cacheWriteTokens;

    @Column("component_name")
    private String componentName;

    @Column("conversation_id")
    private String conversationId;

    @Column("created_date")
    private Instant createdDate;

    @Column("duration_ms")
    private long durationMs;

    @Column("environment")
    private Integer environment;

    @Column("estimated_cost_usd")
    private BigDecimal estimatedCostUsd;

    @Column("input_tokens")
    private Long inputTokens;

    @Column("job_id")
    private Long jobId;

    @Column("model")
    private String model;

    @Column("output_tokens")
    private Long outputTokens;

    @Column("platform_type")
    private Integer platformType;

    @Column("project_id")
    private Long projectId;

    @Column("provider")
    private String provider;

    @Column("source")
    private int source;

    @Column("task_execution_id")
    private Long taskExecutionId;

    @Column("user_id")
    private Long userId;

    @Column("workflow_id")
    private String workflowId;

    @Column("workflow_uuid")
    private String workflowUuid;

    @Column("workspace_id")
    private Long workspaceId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public @Nullable String getAgentId() {
        return agentId;
    }

    public void setAgentId(@Nullable String agentId) {
        this.agentId = agentId;
    }

    public @Nullable Long getCacheReadTokens() {
        return cacheReadTokens;
    }

    public void setCacheReadTokens(@Nullable Long cacheReadTokens) {
        this.cacheReadTokens = cacheReadTokens;
    }

    public @Nullable Long getCacheWriteTokens() {
        return cacheWriteTokens;
    }

    public void setCacheWriteTokens(@Nullable Long cacheWriteTokens) {
        this.cacheWriteTokens = cacheWriteTokens;
    }

    public @Nullable String getComponentName() {
        return componentName;
    }

    public void setComponentName(@Nullable String componentName) {
        this.componentName = componentName;
    }

    public @Nullable String getConversationId() {
        return conversationId;
    }

    public void setConversationId(@Nullable String conversationId) {
        this.conversationId = conversationId;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public @Nullable Integer getEnvironment() {
        return environment;
    }

    public void setEnvironment(@Nullable Integer environment) {
        this.environment = environment;
    }

    public @Nullable BigDecimal getEstimatedCostUsd() {
        return estimatedCostUsd;
    }

    public void setEstimatedCostUsd(@Nullable BigDecimal estimatedCostUsd) {
        this.estimatedCostUsd = estimatedCostUsd;
    }

    public @Nullable Long getInputTokens() {
        return inputTokens;
    }

    public void setInputTokens(@Nullable Long inputTokens) {
        this.inputTokens = inputTokens;
    }

    public @Nullable Long getJobId() {
        return jobId;
    }

    public void setJobId(@Nullable Long jobId) {
        this.jobId = jobId;
    }

    public @Nullable String getModel() {
        return model;
    }

    public void setModel(@Nullable String model) {
        this.model = model;
    }

    public @Nullable Long getOutputTokens() {
        return outputTokens;
    }

    public void setOutputTokens(@Nullable Long outputTokens) {
        this.outputTokens = outputTokens;
    }

    public @Nullable PlatformType getPlatformType() {
        return platformType == null ? null : PlatformType.values()[platformType];
    }

    public void setPlatformType(@Nullable PlatformType platformType) {
        this.platformType = platformType == null ? null : platformType.ordinal();
    }

    public @Nullable Long getProjectId() {
        return projectId;
    }

    public void setProjectId(@Nullable Long projectId) {
        this.projectId = projectId;
    }

    public @Nullable String getProvider() {
        return provider;
    }

    public void setProvider(@Nullable String provider) {
        this.provider = provider;
    }

    public AiUsageSource getSource() {
        return AiUsageSource.values()[source];
    }

    public void setSource(AiUsageSource source) {
        this.source = source.ordinal();
    }

    public @Nullable Long getTaskExecutionId() {
        return taskExecutionId;
    }

    public void setTaskExecutionId(@Nullable Long taskExecutionId) {
        this.taskExecutionId = taskExecutionId;
    }

    public @Nullable Long getUserId() {
        return userId;
    }

    public void setUserId(@Nullable Long userId) {
        this.userId = userId;
    }

    public @Nullable String getWorkflowId() {
        return workflowId;
    }

    public void setWorkflowId(@Nullable String workflowId) {
        this.workflowId = workflowId;
    }

    public @Nullable String getWorkflowUuid() {
        return workflowUuid;
    }

    public void setWorkflowUuid(@Nullable String workflowUuid) {
        this.workflowUuid = workflowUuid;
    }

    public @Nullable Long getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(@Nullable Long workspaceId) {
        this.workspaceId = workspaceId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AiUsage aiUsage)) {
            return false;
        }

        return id != null && Objects.equals(id, aiUsage.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "AiUsage{" +
            "id=" + id +
            ", source=" + getSource() +
            ", workspaceId=" + workspaceId +
            ", provider='" + provider + '\'' +
            ", model='" + model + '\'' +
            ", estimatedCostUsd=" + estimatedCostUsd +
            '}';
    }
}
