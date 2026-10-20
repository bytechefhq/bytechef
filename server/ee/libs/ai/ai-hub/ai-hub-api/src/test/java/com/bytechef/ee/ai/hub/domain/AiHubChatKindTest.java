/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatKindTest {

    @Test
    void testOnlyWorkflowChatIsWebhookBridged() {
        assertThat(AiHubChatKind.WORKFLOW_CHAT.isWebhookBridged()).isTrue();
        assertThat(AiHubChatKind.STANDARD.isWebhookBridged()).isFalse();
    }

    @Test
    void testNewChatIsStandard() {
        assertThat(new AiHubChat(7L).getKind()).isEqualTo(AiHubChatKind.STANDARD);
    }

    @Test
    void testWorkflowColumnsRoundTrip() {
        AiHubChat aiHubChat = new AiHubChat(7L);

        aiHubChat.setKind(AiHubChatKind.WORKFLOW_CHAT);
        aiHubChat.setWorkflowExecutionId("tenant:uuid");

        assertThat(aiHubChat.getKind()).isEqualTo(AiHubChatKind.WORKFLOW_CHAT);
        assertThat(aiHubChat.getWorkflowExecutionId()).isEqualTo("tenant:uuid");
    }
}
