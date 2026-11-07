/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.ai.agent.facade.AiAgentFacade;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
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
                mock(AiAgentFacade.class), mock(ToolArtifactRecorder.class)))
                    .extracting(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .containsExactly("openAiAgentTab");
        assertThat(AiHubConfiguration.openAiAgentTabToolCallbacks(null, null)).isEmpty();
    }

    @Test
    void testOpenCodeWorkflowTabIsRegisteredOnlyWhenCodeWorkflowsAreAvailable() {
        assertThat(
            AiHubConfiguration.openCodeWorkflowTabToolCallbacks(
                mock(ProjectCodeWorkflowFacade.class), mock(ToolArtifactRecorder.class)))
                    .extracting(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .containsExactly("openCodeWorkflowTab");
        assertThat(AiHubConfiguration.openCodeWorkflowTabToolCallbacks(null, null)).isEmpty();
    }
}
