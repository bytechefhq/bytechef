/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.tool.AiHubChatArtifactRecorder;
import com.bytechef.ee.ai.hub.tool.AiHubWorkspaceResources;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubConfigurationOpenAiAgentTabTest {

    @Test
    void testOpenAiAgentTabIsRegisteredOnlyWhenAiAgentsAreAvailable() {
        assertThat(
            AiHubConfiguration.openAiAgentTabToolCallbacks(
                workspaceResources(true, false), mock(AiHubChatArtifactRecorder.class)))
                    .extracting(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .containsExactly("openAiAgentTab");
        assertThat(AiHubConfiguration.openAiAgentTabToolCallbacks(workspaceResources(false, false), null)).isEmpty();
    }

    @Test
    void testOpenCodeWorkflowTabIsRegisteredOnlyWhenCodeWorkflowsAreAvailable() {
        assertThat(
            AiHubConfiguration.openCodeWorkflowTabToolCallbacks(
                workspaceResources(false, true), mock(AiHubChatArtifactRecorder.class)))
                    .extracting(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .containsExactly("openCodeWorkflowTab");
        assertThat(AiHubConfiguration.openCodeWorkflowTabToolCallbacks(workspaceResources(false, false), null))
            .isEmpty();
    }

    private static AiHubWorkspaceResources workspaceResources(boolean hasAiAgents, boolean hasCodeWorkflows) {
        AiHubWorkspaceResources workspaceResources = mock(AiHubWorkspaceResources.class);

        when(workspaceResources.hasAiAgents()).thenReturn(hasAiAgents);
        when(workspaceResources.hasCodeWorkflows()).thenReturn(hasCodeWorkflows);

        return workspaceResources;
    }
}
