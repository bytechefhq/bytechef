/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AiHubToolApprovalRepository extends CrudRepository<AiHubToolApproval, Long> {

    List<AiHubToolApproval> findAllByChatIdOrderByCreatedDateDesc(long chatId);

    Optional<AiHubToolApproval> findFirstByChatIdAndStatus(long chatId, int status);

    List<AiHubToolApproval> findAllByChatIdAndStatus(long chatId, int status);

    List<AiHubToolApproval> findAllByStatusAndExpiresAtBefore(int status, Instant expiresAt);

    @Query("SELECT id FROM ai_hub_chat WHERE id = :chatId FOR UPDATE")
    Optional<Long> findChatIdForUpdate(long chatId);
}
