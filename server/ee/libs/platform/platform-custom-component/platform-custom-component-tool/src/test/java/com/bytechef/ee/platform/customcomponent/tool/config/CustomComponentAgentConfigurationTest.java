/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentAgentType;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentTools;
import com.bytechef.ee.platform.customcomponent.tool.ReadCustomComponentTools;
import com.bytechef.ee.platform.customcomponent.tool.agent.CustomComponentSpringAIAgent;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentAgentConfigurationTest {

    private static final Resource PROMPT_RESOURCE = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

    private final CustomComponentAgentConfiguration customComponentAgentConfiguration =
        new CustomComponentAgentConfiguration(PROMPT_RESOURCE, PROMPT_RESOURCE);
    private final CustomComponentFacade customComponentFacade = mock(CustomComponentFacade.class);

    @Test
    void testCustomComponentAgentsUseTheOverrideChatClientResolver() throws AGUIException {
        OverrideChatClientResolver overrideChatClientResolver = mock(OverrideChatClientResolver.class);

        CustomComponentSpringAIAgent askAgent = customComponentAgentConfiguration.customComponentAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), new ReadCustomComponentTools(customComponentFacade),
            mock(SecurityContextRehydrator.class), overrideChatClientResolver);

        CustomComponentSpringAIAgent buildAgent = customComponentAgentConfiguration.customComponentBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), new CustomComponentTools(customComponentFacade),
            new ReadCustomComponentTools(customComponentFacade), mock(SecurityContextRehydrator.class),
            overrideChatClientResolver);

        assertThat(askAgent.getAgentId()).isEqualTo(CustomComponentAgentType.CUSTOM_COMPONENT_ASK.key());
        assertThat(buildAgent.getAgentId()).isEqualTo(CustomComponentAgentType.CUSTOM_COMPONENT_BUILD.key());
        assertThat(ReflectionTestUtils.getField(askAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
        assertThat(ReflectionTestUtils.getField(buildAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
    }
}
