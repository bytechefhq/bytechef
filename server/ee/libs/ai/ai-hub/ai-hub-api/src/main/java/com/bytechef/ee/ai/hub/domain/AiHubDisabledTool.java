/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("ai_hub_disabled_tool")
public final class AiHubDisabledTool {

    @Id
    private Long id;

    @Column("user_id")
    private long userId;

    @Column("workspace_id")
    private long workspaceId;

    @Column("thread_id")
    private @Nullable String threadId;

    @Column("component_name")
    private String componentName;

    @Column("tool_name")
    private @Nullable String toolName;

    public AiHubDisabledTool() {
    }

    public AiHubDisabledTool(
        long userId, long workspaceId, @Nullable String threadId, String componentName, @Nullable String toolName) {

        this.userId = userId;
        this.workspaceId = workspaceId;
        this.threadId = threadId;
        this.componentName = componentName;
        this.toolName = toolName;
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public long getWorkspaceId() {
        return workspaceId;
    }

    public @Nullable String getThreadId() {
        return threadId;
    }

    public String getComponentName() {
        return componentName;
    }

    public @Nullable String getToolName() {
        return toolName;
    }
}
