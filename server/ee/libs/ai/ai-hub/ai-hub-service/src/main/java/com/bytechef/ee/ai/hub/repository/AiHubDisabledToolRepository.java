/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AiHubDisabledToolRepository extends CrudRepository<AiHubDisabledTool, Long> {

    @Query("""
        SELECT * FROM ai_hub_disabled_tool
        WHERE user_id = :userId AND workspace_id = :workspaceId AND (thread_id IS NULL OR thread_id = :threadId)
        """)
    List<AiHubDisabledTool> findAllByUserIdAndWorkspaceId(
        @Param("userId") long userId, @Param("workspaceId") long workspaceId,
        @Param("threadId") @Nullable String threadId);

    @Modifying
    @Query("""
        INSERT INTO ai_hub_disabled_tool (user_id, workspace_id, thread_id, component_name, tool_name)
        VALUES (:userId, :workspaceId, :threadId, :componentName, :toolName)
        ON CONFLICT DO NOTHING
        """)
    void insertIfAbsent(
        @Param("userId") long userId, @Param("workspaceId") long workspaceId,
        @Param("threadId") @Nullable String threadId, @Param("componentName") String componentName,
        @Param("toolName") @Nullable String toolName);

    @Modifying
    @Query("""
        DELETE FROM ai_hub_disabled_tool
        WHERE user_id = :userId AND workspace_id = :workspaceId AND component_name = :componentName
        AND thread_id IS NOT DISTINCT FROM :threadId AND tool_name IS NOT DISTINCT FROM :toolName
        """)
    void deleteByTool(
        @Param("userId") long userId, @Param("workspaceId") long workspaceId,
        @Param("threadId") @Nullable String threadId, @Param("componentName") String componentName,
        @Param("toolName") @Nullable String toolName);

    @Modifying
    @Query("DELETE FROM ai_hub_disabled_tool WHERE thread_id = :threadId")
    void deleteByThreadId(@Param("threadId") String threadId);
}
