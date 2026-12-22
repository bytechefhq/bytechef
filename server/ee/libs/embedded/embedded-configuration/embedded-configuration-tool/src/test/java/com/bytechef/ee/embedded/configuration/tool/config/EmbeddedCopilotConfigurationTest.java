/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.tool.agent.WorkflowEditorSpringAIAgent;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadEmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.agent.EmbeddedCodeWorkflowSpringAIAgent;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedCopilotConfigurationTest {

    private static final Resource PROMPT_RESOURCE = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

    private final EmbeddedCopilotConfiguration embeddedCopilotConfiguration = new EmbeddedCopilotConfiguration(
        PROMPT_RESOURCE, PROMPT_RESOURCE, PROMPT_RESOURCE, PROMPT_RESOURCE, PROMPT_RESOURCE, PROMPT_RESOURCE,
        mock(WorkflowInstructionTools.class), mock(WorkflowValidatorTools.class));
    private final IntegrationTools integrationTools = new IntegrationTools(mock(IntegrationFacade.class));
    private final IntegrationWorkflowTools integrationWorkflowTools =
        new IntegrationWorkflowTools(
            mock(IntegrationWorkflowFacade.class), mock(ObjectProvider.class), mock(ObjectProvider.class),
            mock(ObjectProvider.class));

    @Test
    void testCodeWorkflowEmbeddedAgentsAreRegisteredUnderTheirAgentIds() throws AGUIException {
        IntegrationCodeWorkflowFacade integrationCodeWorkflowFacade = mock(IntegrationCodeWorkflowFacade.class);

        EmbeddedCodeWorkflowSpringAIAgent askAgent = embeddedCopilotConfiguration.codeWorkflowEmbeddedAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class),
            new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade), mock(SecurityContextRehydrator.class),
            mock(OverrideChatClientResolver.class));

        EmbeddedCodeWorkflowSpringAIAgent buildAgent =
            embeddedCopilotConfiguration.codeWorkflowEmbeddedBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class),
                new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade),
                new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade),
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class));

        assertThat(askAgent.getAgentId()).isEqualTo("code_workflow_embedded_ask");
        assertThat(buildAgent.getAgentId()).isEqualTo("code_workflow_embedded_build");
    }

    @Test
    void testCodeWorkflowEmbeddedAutomationAgentsAreRegisteredUnderTheirAgentIds() throws AGUIException {
        AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade =
            mock(AutomationProjectCodeWorkflowFacade.class);
        ReadEmbeddedAutomationCodeWorkflowTools readEmbeddedAutomationCodeWorkflowTools =
            new ReadEmbeddedAutomationCodeWorkflowTools(
                automationProjectCodeWorkflowFacade, mock(AutomationProjectFacade.class));

        EmbeddedCodeWorkflowSpringAIAgent askAgent =
            embeddedCopilotConfiguration.codeWorkflowEmbeddedAutomationAskSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), readEmbeddedAutomationCodeWorkflowTools,
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class));

        EmbeddedCodeWorkflowSpringAIAgent buildAgent =
            embeddedCopilotConfiguration.codeWorkflowEmbeddedAutomationBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class),
                new EmbeddedAutomationCodeWorkflowTools(automationProjectCodeWorkflowFacade),
                readEmbeddedAutomationCodeWorkflowTools, mock(SecurityContextRehydrator.class),
                mock(OverrideChatClientResolver.class));

        assertThat(askAgent.getAgentId()).isEqualTo("code_workflow_embedded_automation_ask");
        assertThat(toolNames(askAgent)).containsExactlyInAnyOrder(
            "getEmbeddedAutomationCodeWorkflowSource", "listEmbeddedAutomationCodeWorkflows");
        assertThat(buildAgent.getAgentId()).isEqualTo("code_workflow_embedded_automation_build");
        assertThat(toolNames(buildAgent)).containsExactlyInAnyOrder(
            "createEmbeddedAutomationCodeWorkflow", "updateEmbeddedAutomationCodeWorkflowSource",
            "getEmbeddedAutomationCodeWorkflowSource", "listEmbeddedAutomationCodeWorkflows");
    }

    @Test
    void testCodeWorkflowEmbeddedAgentsUseTheOverrideChatClientResolver() throws AGUIException {
        IntegrationCodeWorkflowFacade integrationCodeWorkflowFacade = mock(IntegrationCodeWorkflowFacade.class);
        OverrideChatClientResolver overrideChatClientResolver = mock(OverrideChatClientResolver.class);

        EmbeddedCodeWorkflowSpringAIAgent askAgent = embeddedCopilotConfiguration.codeWorkflowEmbeddedAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class),
            new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade), mock(SecurityContextRehydrator.class),
            overrideChatClientResolver);

        EmbeddedCodeWorkflowSpringAIAgent buildAgent =
            embeddedCopilotConfiguration.codeWorkflowEmbeddedBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class),
                new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade),
                new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade),
                mock(SecurityContextRehydrator.class), overrideChatClientResolver);

        assertThat(ReflectionTestUtils.getField(askAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
        assertThat(ReflectionTestUtils.getField(buildAgent, "overrideChatClientResolver"))
            .isSameAs(overrideChatClientResolver);
    }

    @Test
    void testWorkflowEditorEmbeddedAskAgentIsRegisteredUnderTheAskAgentId() throws AGUIException {
        WorkflowEditorSpringAIAgent workflowEditorSpringAIAgent =
            embeddedCopilotConfiguration.workflowEditorEmbeddedAskSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), new ReadIntegrationTools(integrationTools),
                new ReadIntegrationWorkflowTools(integrationWorkflowTools), mock(ComponentTools.class),
                mock(TaskTools.class), mock(WebSearchToolCallbacks.class), mock(WorkflowService.class),
                mock(WorkflowNodeOutputFacade.class), mock(Advisor.class), mock(PermissionService.class),
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class),
                mock(ObjectProvider.class));

        assertThat(workflowEditorSpringAIAgent.getAgentId()).isEqualTo("workflow_editor_embedded_ask");
    }

    @Test
    void testWorkflowEditorEmbeddedAskAgentExposesNoWriteTools() throws AGUIException {
        WorkflowEditorSpringAIAgent workflowEditorSpringAIAgent =
            embeddedCopilotConfiguration.workflowEditorEmbeddedAskSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), new ReadIntegrationTools(integrationTools),
                new ReadIntegrationWorkflowTools(integrationWorkflowTools), mock(ComponentTools.class),
                mock(TaskTools.class), mock(WebSearchToolCallbacks.class), mock(WorkflowService.class),
                mock(WorkflowNodeOutputFacade.class), mock(Advisor.class), mock(PermissionService.class),
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class),
                mock(ObjectProvider.class));

        assertThat(toolNames(workflowEditorSpringAIAgent))
            .contains("getIntegration", "getWorkflow")
            .noneMatch(EmbeddedCopilotConfigurationTest::isWriteToolName);
    }

    @Test
    void testWorkflowEditorEmbeddedBuildAgentExposesTheWriteTools() throws AGUIException {
        WorkflowEditorSpringAIAgent workflowEditorSpringAIAgent =
            embeddedCopilotConfiguration.workflowEditorEmbeddedBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), integrationTools, integrationWorkflowTools,
                mock(ComponentTools.class), mock(TaskTools.class), mock(WorkflowService.class),
                mock(WorkflowNodeOutputFacade.class), mock(PermissionService.class),
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class),
                mock(ObjectProvider.class));

        assertThat(toolNames(workflowEditorSpringAIAgent))
            .contains("createIntegration", "updateWorkflow", "deleteIntegration", "publishIntegration");
    }

    @Test
    void testWorkflowEditorEmbeddedBuildAgentIsRegisteredUnderTheBuildAgentId() throws AGUIException {
        WorkflowEditorSpringAIAgent workflowEditorSpringAIAgent =
            embeddedCopilotConfiguration.workflowEditorEmbeddedBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), integrationTools, integrationWorkflowTools,
                mock(ComponentTools.class), mock(TaskTools.class), mock(WorkflowService.class),
                mock(WorkflowNodeOutputFacade.class), mock(PermissionService.class),
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class),
                mock(ObjectProvider.class));

        assertThat(workflowEditorSpringAIAgent.getAgentId()).isEqualTo("workflow_editor_embedded_build");
    }

    @Test
    void testWorkflowEditorEmbeddedAgentsGetAnOutlineInsteadOfTheDefinition() throws AGUIException {
        WorkflowService workflowService = mock(WorkflowService.class);
        Workflow workflow = new Workflow(
            "wf-1",
            "{\"label\":\"Sync\",\"tasks\":[{\"name\":\"logger_1\",\"type\":\"logger/v1/info\"," +
                "\"parameters\":{\"text\":\"secret text\"}}]}",
            Workflow.Format.JSON);

        workflow.setVersion(3);

        when(workflowService.getWorkflow("wf-1")).thenReturn(workflow);

        PermissionService permissionService = mock(PermissionService.class);

        when(permissionService.hasWorkflowScope("wf-1", "WORKFLOW_VIEW")).thenReturn(true);

        WorkflowEditorSpringAIAgent askAgent = embeddedCopilotConfiguration.workflowEditorEmbeddedAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), new ReadIntegrationTools(integrationTools),
            new ReadIntegrationWorkflowTools(integrationWorkflowTools), mock(ComponentTools.class),
            mock(TaskTools.class), mock(WebSearchToolCallbacks.class), workflowService,
            mock(WorkflowNodeOutputFacade.class), mock(Advisor.class), permissionService,
            mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class), mock(ObjectProvider.class));

        WorkflowEditorSpringAIAgent buildAgent =
            embeddedCopilotConfiguration.workflowEditorEmbeddedBuildSpringAIAgent(
                mock(ChatMemory.class), mock(ChatModel.class), integrationTools, integrationWorkflowTools,
                mock(ComponentTools.class), mock(TaskTools.class), workflowService,
                mock(WorkflowNodeOutputFacade.class), permissionService,
                mock(SecurityContextRehydrator.class), mock(OverrideChatClientResolver.class),
                mock(ObjectProvider.class));

        assertThat(List.of(askAgent, buildAgent)).allSatisfy(agent -> {
            State state = new State();

            state.set("workflowId", "wf-1");
            state.set(CopilotConstants.STATE_AUTHENTICATION, mock(Authentication.class));

            SystemMessage systemMessage = ReflectionTestUtils.invokeMethod(
                agent, "createSystemMessage", state, new ArrayList<Context>());

            assertThat(systemMessage).isNotNull();
            assertThat(systemMessage.getContent())
                .contains("Current Workflow Outline", "version 3 | label \"Sync\"", "logger_1  logger/v1/info")
                .doesNotContain("Current Workflow Definition", "secret text", "checkWorkflow");
        });
    }

    @Test
    void testBuildSubAgentChatClientFactoryReturnsTheDefaultChatClientWithoutACandidateModel() {
        ChatClient defaultChatClient = mock(ChatClient.class);

        AgentToolChatClientFactory chatClientFactory =
            embeddedCopilotConfiguration.workflowEditorEmbeddedBuildSubAgentChatClientFactory(
                defaultChatClient, integrationTools, integrationWorkflowTools, mock(ComponentTools.class),
                mock(TaskTools.class));

        assertThat(chatClientFactory.get(null)).isSameAs(defaultChatClient);
    }

    @Test
    void testBuildSubAgentChatClientFactoryRebuildsTheChatClientForACandidateModel() {
        ChatClient defaultChatClient = mock(ChatClient.class);

        AgentToolChatClientFactory chatClientFactory =
            embeddedCopilotConfiguration.workflowEditorEmbeddedBuildSubAgentChatClientFactory(
                defaultChatClient, integrationTools, integrationWorkflowTools, mock(ComponentTools.class),
                mock(TaskTools.class));

        ChatClient candidateChatClient = chatClientFactory.get(mock(ChatModel.class));

        assertThat(candidateChatClient).isNotNull()
            .isNotSameAs(defaultChatClient);
    }

    private static boolean isWriteToolName(String toolName) {
        return toolName.startsWith("create") || toolName.startsWith("update") || toolName.startsWith("delete") ||
            toolName.startsWith("publish");
    }

    @SuppressWarnings("unchecked")
    private static List<String> toolNames(Object springAIAgent) {
        List<ToolCallback> toolCallbacks =
            (List<ToolCallback>) ReflectionTestUtils.getField(springAIAgent, "toolCallbacks");

        assertThat(toolCallbacks).isNotNull();

        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
