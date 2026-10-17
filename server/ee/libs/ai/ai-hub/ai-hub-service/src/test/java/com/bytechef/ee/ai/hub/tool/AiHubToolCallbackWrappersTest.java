/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.service.AiHubChatService;
import com.bytechef.ee.ai.hub.service.AiHubToolApprovalService;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubToolCallbackWrappersTest {

    private final ToolCallback callback = callback();
    private final AiHubApprovalGate aiHubApprovalGate = new AiHubApprovalGate(
        mock(AiHubToolApprovalPolicy.class), mock(AiHubToolApprovalService.class), mock(AiHubChatService.class));

    @Test
    void testRehydrationIsTheOutermostLayer() {
        ToolCallback wrapped = AiHubToolCallbackWrappers.wrap(
            callback, mock(SecurityContextRehydrator.class), aiHubApprovalGate);

        assertThat(wrapped).isInstanceOf(RehydrateContextToolCallback.class);
    }

    @Test
    void testRewrappingDoesNotNestTheGate() {
        ToolCallback gated = aiHubApprovalGate.wrap(callback);

        assertThat(aiHubApprovalGate.wrap(gated)).isSameAs(gated);
    }

    private static ToolCallback callback() {
        ToolCallback callback = mock(ToolCallback.class);
        ToolDefinition toolDefinition = mock(ToolDefinition.class);

        when(toolDefinition.name()).thenReturn("deleteProject");
        when(callback.getToolDefinition()).thenReturn(toolDefinition);

        return callback;
    }
}
