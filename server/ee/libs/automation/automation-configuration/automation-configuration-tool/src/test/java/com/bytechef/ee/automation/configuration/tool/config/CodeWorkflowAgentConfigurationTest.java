/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowAgentType;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowTools;
import com.bytechef.ee.automation.configuration.tool.ReadCodeWorkflowTools;
import com.bytechef.ee.automation.configuration.tool.agent.CodeWorkflowSpringAIAgent;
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
class CodeWorkflowAgentConfigurationTest {

    private static final Resource PROMPT_RESOURCE = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

    private final CodeWorkflowAgentConfiguration codeWorkflowAgentConfiguration =
        new CodeWorkflowAgentConfiguration(PROMPT_RESOURCE, PROMPT_RESOURCE);
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade = mock(ProjectCodeWorkflowFacade.class);
    private final ReadCodeWorkflowTools readCodeWorkflowTools = new ReadCodeWorkflowTools(
        projectCodeWorkflowFacade, mock(ProjectCodeWorkflowInfoSupplier.class), mock(WorkspaceFacade.class));

    @Test
    void testCodeWorkflowAgentsUseTheOverrideChatClientResolver() throws AGUIException {
        OverrideChatClientResolver overrideChatClientResolver = mock(OverrideChatClientResolver.class);

        CodeWorkflowSpringAIAgent askAgent = codeWorkflowAgentConfiguration.codeWorkflowAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), readCodeWorkflowTools,
            mock(SecurityContextRehydrator.class), overrideChatClientResolver);

        CodeWorkflowSpringAIAgent buildAgent = codeWorkflowAgentConfiguration.codeWorkflowBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class),
            new CodeWorkflowTools(projectCodeWorkflowFacade, mock(WorkspaceFacade.class)), readCodeWorkflowTools,
            mock(SecurityContextRehydrator.class), overrideChatClientResolver);

        assertThat(askAgent.getAgentId()).isEqualTo(CodeWorkflowAgentType.CODE_WORKFLOW_ASK.key());
        assertThat(buildAgent.getAgentId()).isEqualTo(CodeWorkflowAgentType.CODE_WORKFLOW_BUILD.key());
        assertThat(ReflectionTestUtils.getField(askAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
        assertThat(ReflectionTestUtils.getField(buildAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
    }
}
