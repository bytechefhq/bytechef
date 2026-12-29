/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalService {

    List<AiHubToolApproval> closePending(long chatId);

    AiHubToolApproval createPending(AiHubToolApproval aiHubToolApproval);

    Optional<AiHubToolApproval> expirePending(long approvalId);

    List<AiHubToolApproval> getExpiredPendingApprovals();

    boolean hasPending(long chatId);

    List<AiHubToolApproval> list(long chatId);

    AiHubToolApproval get(long approvalId);

    AiHubToolApproval save(AiHubToolApproval aiHubToolApproval);

    void recordToolCallId(long chatId, long approvalId, String toolCallId);
}
