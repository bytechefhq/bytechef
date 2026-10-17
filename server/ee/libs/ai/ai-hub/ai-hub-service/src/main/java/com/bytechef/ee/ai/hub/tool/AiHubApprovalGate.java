/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubApprovalGate {

    private final AiHubToolApprovalPolicy aiHubToolApprovalPolicy;
    private final AiHubToolApprovalService aiHubToolApprovalService;
    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI")
    public AiHubApprovalGate(
        AiHubToolApprovalPolicy aiHubToolApprovalPolicy, AiHubToolApprovalService aiHubToolApprovalService,
        AiHubChatService aiHubChatService) {

        this.aiHubToolApprovalPolicy = aiHubToolApprovalPolicy;
        this.aiHubToolApprovalService = aiHubToolApprovalService;
        this.aiHubChatService = aiHubChatService;
    }

    public void recordToolCallId(String threadId, long approvalId, String toolCallId) {
        Optional<AiHubChat> chatOptional = aiHubChatService.findByThreadId(threadId);

        chatOptional.ifPresent(chat -> aiHubToolApprovalService.recordToolCallId(chat.getId(), approvalId, toolCallId));
    }

    public ToolCallback wrap(ToolCallback callback) {
        if (callback instanceof AiHubApprovalGateToolCallback) {
            return callback;
        }

        return new AiHubApprovalGateToolCallback(callback, aiHubToolApprovalPolicy, aiHubToolApprovalService,
            aiHubChatService);
    }
}
