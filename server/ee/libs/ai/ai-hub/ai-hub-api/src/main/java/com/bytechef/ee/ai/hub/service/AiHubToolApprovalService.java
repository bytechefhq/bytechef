/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalService {

    AiHubToolApproval createPending(AiHubToolApproval aiHubToolApproval);

    List<AiHubToolApproval> list(long chatId);

    AiHubToolApproval get(long approvalId);

    AiHubToolApproval save(AiHubToolApproval aiHubToolApproval);

    int supersedePending(long chatId);

    void recordToolCallId(long chatId, long approvalId, String toolCallId);
}
