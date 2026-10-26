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
}
