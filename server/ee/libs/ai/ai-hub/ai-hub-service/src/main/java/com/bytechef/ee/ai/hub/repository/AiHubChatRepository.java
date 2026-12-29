/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import com.bytechef.ee.ai.hub.domain.AiHubChat;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatRepository extends CrudRepository<AiHubChat, Long> {

    @Query("""
        SELECT cct.* FROM ai_hub_chat cct
        WHERE cct.workspace_id = :workspaceId
          AND cct.user_id = :userId
          AND cct.environment = :environment
          AND cct.status = :status
        ORDER BY cct.updated_at DESC
        LIMIT :limit
        """)
    List<AiHubChat> findByWorkspaceIdAndUserIdAndEnvironmentAndStatusOrderByUpdatedAtDesc(
        long workspaceId, long userId, int environment, int status, int limit);

    @Query("""
        SELECT cct.* FROM ai_hub_chat cct
        WHERE cct.workspace_id = :workspaceId
          AND cct.user_id = :userId
          AND cct.environment = :environment
          AND cct.kind IN (:kinds)
          AND cct.status = :status
        LIMIT :limit
        """)
    List<AiHubChat> findByWorkspaceIdAndUserIdAndEnvironmentAndKindInAndStatus(
        long workspaceId, long userId, int environment, Collection<Integer> kinds, int status, int limit);

    @Query("""
        SELECT cct.* FROM ai_hub_chat cct
        WHERE cct.workspace_id = :workspaceId
          AND cct.visibility = :visibility
          AND cct.status = :status
          AND cct.environment = :environment
          AND cct.user_id <> :userId
        ORDER BY cct.updated_at DESC
        LIMIT :limit
        """)
    List<AiHubChat> findOthersByWorkspaceIdAndVisibility(
        long workspaceId, int visibility, long userId, int environment, int status, int limit);

    @Query("""
        SELECT cct.* FROM ai_hub_chat cct
        WHERE cct.id IN (:ids)
          AND cct.workspace_id = :workspaceId
          AND cct.status = :status
          AND cct.environment = :environment
          AND cct.user_id <> :userId
        ORDER BY cct.updated_at DESC
        LIMIT :limit
        """)
    List<AiHubChat> findOthersByWorkspaceIdAndIdIn(
        long workspaceId, Collection<Long> ids, long userId, int environment, int status, int limit);

    @Query("SELECT cct.id FROM ai_hub_chat cct WHERE cct.id IN (:ids) AND cct.workspace_id = :workspaceId")
    List<Long> findIdsByWorkspaceIdAndIdIn(long workspaceId, Collection<Long> ids);

    @Query("SELECT cct.id FROM ai_hub_chat cct WHERE cct.workspace_id = :workspaceId AND cct.user_id = :userId")
    List<Long> findIdsByWorkspaceIdAndUserId(long workspaceId, long userId);

    Optional<AiHubChat> findByThreadIdAndUserId(String threadId, long userId);

    Optional<AiHubChat> findByThreadId(String threadId);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET title = :title, auto_titled = false, updated_at = :updatedAt
        WHERE id = :id AND status <> :deletedStatus
        """)
    int updateTitleUnlessDeleted(long id, String title, int deletedStatus, LocalDateTime updatedAt);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET last_preview = :lastPreview, updated_at = :updatedAt
        WHERE id = :id AND status <> :deletedStatus
        """)
    int updateLastPreviewUnlessDeleted(long id, String lastPreview, int deletedStatus, LocalDateTime updatedAt);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET updated_at = :updatedAt
        WHERE id = :id AND status <> :deletedStatus
        """)
    int updateUpdatedAtUnlessDeleted(long id, int deletedStatus, LocalDateTime updatedAt);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET status = :status, updated_at = :updatedAt
        WHERE id = :id AND status <> :deletedStatus
        """)
    int updateStatusUnlessDeleted(long id, int status, int deletedStatus, LocalDateTime updatedAt);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET visibility = :visibility, participation = :participation
        WHERE id = :id AND status <> :deletedStatus
        """)
    int updateSharingUnlessDeleted(long id, int visibility, int participation, int deletedStatus);

    @Modifying
    @Query("""
        UPDATE ai_hub_chat SET visibility = :visibility, participation = :participation
        WHERE workspace_id = :workspaceId AND user_id = :userId
        """)
    int updateSharingByWorkspaceIdAndUserId(long workspaceId, long userId, int visibility, int participation);
}
