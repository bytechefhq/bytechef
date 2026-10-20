/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.security;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatKind;
import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.platform.security.web.expression.MethodSecurityExpressionContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubTurnSecurity implements MethodSecurityExpressionContributor {

    static final String WORKFLOW_VIEW_SCOPE = "WORKFLOW_VIEW";

    private final AiHubChatService aiHubChatService;

    @SuppressFBWarnings("EI")
    public AiHubTurnSecurity(AiHubChatService aiHubChatService) {
        this.aiHubChatService = aiHubChatService;
    }

    public String aiHubTurnScope(String threadId, String defaultScope) {
        boolean workflowChat = aiHubChatService.findByThreadId(threadId)
            .map(AiHubChat::getKind)
            .filter(AiHubChatKind::isWebhookBridged)
            .isPresent();

        return workflowChat ? WORKFLOW_VIEW_SCOPE : defaultScope;
    }
}
