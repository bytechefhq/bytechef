/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.WorkflowOutlineRenderer;
import com.bytechef.automation.configuration.tool.agent.WorkflowEditorSpringAIAgent;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAgentType;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadEmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.agent.EmbeddedCodeWorkflowSpringAIAgent;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnCopilot
public class EmbeddedCopilotConfiguration {

    private final State state = new State();
    private final WorkflowInstructionTools workflowInstructionTools;
    private final WorkflowValidatorTools workflowValidatorTools;
    private final String codeWorkflowEmbeddedAskSystemPrompt;
    private final String codeWorkflowEmbeddedAutomationAskSystemPrompt;
    private final String codeWorkflowEmbeddedAutomationBuildSystemPrompt;
    private final String codeWorkflowEmbeddedBuildSystemPrompt;
    private final String workflowEditorEmbeddedAskSystemPrompt;
    private final String workflowEditorEmbeddedBuildSystemPrompt;

    @SuppressFBWarnings({
        "EI", "CT_CONSTRUCTOR_THROW"
    })
    public EmbeddedCopilotConfiguration(
        @Value("classpath:prompt_workflow_editor_embedded_ask.txt") Resource promptWorkflowEditorEmbeddedAskResource,
        @Value("classpath:prompt_workflow_editor_embedded_build.txt") Resource promptWorkflowEditorEmbeddedBuildResource,
        @Value("classpath:prompt_code_workflow_embedded_ask.txt") Resource promptCodeWorkflowEmbeddedAskResource,
        @Value("classpath:prompt_code_workflow_embedded_build.txt") Resource promptCodeWorkflowEmbeddedBuildResource,
        @Value("classpath:prompt_code_workflow_embedded_automation_ask.txt") //
        Resource promptCodeWorkflowEmbeddedAutomationAskResource,
        @Value("classpath:prompt_code_workflow_embedded_automation_build.txt") //
        Resource promptCodeWorkflowEmbeddedAutomationBuildResource,
        WorkflowInstructionTools workflowInstructionTools, WorkflowValidatorTools workflowValidatorTools) {

        this.workflowInstructionTools = workflowInstructionTools;
        this.workflowValidatorTools = workflowValidatorTools;

        this.codeWorkflowEmbeddedAskSystemPrompt = getSystemPrompt(promptCodeWorkflowEmbeddedAskResource);
        this.codeWorkflowEmbeddedBuildSystemPrompt = getSystemPrompt(promptCodeWorkflowEmbeddedBuildResource);
        this.codeWorkflowEmbeddedAutomationAskSystemPrompt = getSystemPrompt(
            promptCodeWorkflowEmbeddedAutomationAskResource);
        this.codeWorkflowEmbeddedAutomationBuildSystemPrompt = getSystemPrompt(
            promptCodeWorkflowEmbeddedAutomationBuildResource);
        this.workflowEditorEmbeddedAskSystemPrompt = getSystemPrompt(promptWorkflowEditorEmbeddedAskResource);
        this.workflowEditorEmbeddedBuildSystemPrompt = getSystemPrompt(promptWorkflowEditorEmbeddedBuildResource);
    }

    @Bean
    WorkflowEditorSpringAIAgent workflowEditorEmbeddedAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadIntegrationTools readIntegrationTools,
        ReadIntegrationWorkflowTools readIntegrationWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        WebSearchToolCallbacks webSearchToolCallbackProvider,
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        @Qualifier("questionAnswerAdvisor") Advisor questionAnswerAdvisor, PermissionService permissionService,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider) throws AGUIException {

        List<Object> tools = new ArrayList<>(
            List.of(
                readIntegrationTools, readIntegrationWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        WorkflowEditorSpringAIAgent springAIAgent = WorkflowEditorSpringAIAgent.builder(
            workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator,
            new WorkflowOutlineRenderer(persistedWorkflowCheckerProvider, false))
            .agentId(EmbeddedAgentType.WORKFLOW_EDITOR_EMBEDDED_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(workflowEditorEmbeddedAskSystemPrompt)
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .advisor(questionAnswerAdvisor)
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();

        springAIAgent.setWebSearchToolCallbackProvider(webSearchToolCallbackProvider);

        return springAIAgent;
    }

    @Bean
    WorkflowEditorSpringAIAgent workflowEditorEmbeddedBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, IntegrationTools integrationTools,
        IntegrationWorkflowTools integrationWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        PermissionService permissionService, SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider) throws AGUIException {

        List<Object> tools = new ArrayList<>(
            List.of(
                integrationTools, integrationWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools));

        return WorkflowEditorSpringAIAgent.builder(
            workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator,
            new WorkflowOutlineRenderer(persistedWorkflowCheckerProvider, false))
            .agentId(EmbeddedAgentType.WORKFLOW_EDITOR_EMBEDDED_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(workflowEditorEmbeddedBuildSystemPrompt)
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    EmbeddedCodeWorkflowSpringAIAgent codeWorkflowEmbeddedAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, ReadIntegrationCodeWorkflowTools readIntegrationCodeWorkflowTools,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return EmbeddedCodeWorkflowSpringAIAgent.builder()
            .agentId(EmbeddedAgentType.CODE_WORKFLOW_EMBEDDED_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(codeWorkflowEmbeddedAskSystemPrompt)
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, List.of(readIntegrationCodeWorkflowTools)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    EmbeddedCodeWorkflowSpringAIAgent codeWorkflowEmbeddedBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel, IntegrationCodeWorkflowTools integrationCodeWorkflowTools,
        ReadIntegrationCodeWorkflowTools readIntegrationCodeWorkflowTools,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return EmbeddedCodeWorkflowSpringAIAgent.builder()
            .agentId(EmbeddedAgentType.CODE_WORKFLOW_EMBEDDED_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(codeWorkflowEmbeddedBuildSystemPrompt)
            .state(state)
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(integrationCodeWorkflowTools, readIntegrationCodeWorkflowTools)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    EmbeddedCodeWorkflowSpringAIAgent codeWorkflowEmbeddedAutomationAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        ReadEmbeddedAutomationCodeWorkflowTools readEmbeddedAutomationCodeWorkflowTools,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return EmbeddedCodeWorkflowSpringAIAgent.builder()
            .agentId(EmbeddedAgentType.CODE_WORKFLOW_EMBEDDED_AUTOMATION_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(codeWorkflowEmbeddedAutomationAskSystemPrompt)
            .state(state)
            .toolCallbacks(wrapTools(securityContextRehydrator, List.of(readEmbeddedAutomationCodeWorkflowTools)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    EmbeddedCodeWorkflowSpringAIAgent codeWorkflowEmbeddedAutomationBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        EmbeddedAutomationCodeWorkflowTools embeddedAutomationCodeWorkflowTools,
        ReadEmbeddedAutomationCodeWorkflowTools readEmbeddedAutomationCodeWorkflowTools,
        SecurityContextRehydrator securityContextRehydrator,
        OverrideChatClientResolver overrideChatClientResolver) throws AGUIException {

        return EmbeddedCodeWorkflowSpringAIAgent.builder()
            .agentId(EmbeddedAgentType.CODE_WORKFLOW_EMBEDDED_AUTOMATION_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(codeWorkflowEmbeddedAutomationBuildSystemPrompt)
            .state(state)
            .toolCallbacks(
                wrapTools(
                    securityContextRehydrator,
                    List.of(embeddedAutomationCodeWorkflowTools, readEmbeddedAutomationCodeWorkflowTools)))
            .overrideChatClientResolver(overrideChatClientResolver)
            .build();
    }

    @Bean
    ChatClient workflowEditorEmbeddedBuildSubAgentChatClient(
        ChatModel chatModel, IntegrationTools integrationTools, IntegrationWorkflowTools integrationWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools) {

        return buildWorkflowEditorEmbeddedBuildSubAgentChatClient(
            chatModel, integrationTools, integrationWorkflowTools, componentTools, taskTools);
    }

    @Bean
    AgentToolChatClientFactory workflowEditorEmbeddedBuildSubAgentChatClientFactory(
        @Qualifier("workflowEditorEmbeddedBuildSubAgentChatClient") //
        ChatClient workflowEditorEmbeddedBuildSubAgentChatClient,
        IntegrationTools integrationTools, IntegrationWorkflowTools integrationWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools) {

        return candidateChatModel -> candidateChatModel == null
            ? workflowEditorEmbeddedBuildSubAgentChatClient
            : buildWorkflowEditorEmbeddedBuildSubAgentChatClient(
                candidateChatModel, integrationTools, integrationWorkflowTools, componentTools, taskTools);
    }

    private ChatClient buildWorkflowEditorEmbeddedBuildSubAgentChatClient(
        ChatModel chatModel, IntegrationTools integrationTools, IntegrationWorkflowTools integrationWorkflowTools,
        ComponentTools componentTools, TaskTools taskTools) {

        return ToolCallBudget.chatClientBuilder(chatModel)
            .defaultSystem(workflowEditorEmbeddedBuildSystemPrompt)
            .defaultTools(
                integrationTools, integrationWorkflowTools, componentTools, taskTools, workflowValidatorTools,
                workflowInstructionTools)
            .build();
    }

    private static List<ToolCallback> wrapTools(
        SecurityContextRehydrator securityContextRehydrator, List<Object> tools) {

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (Object tool : tools) {
            if (tool instanceof ToolCallback toolCallback) {
                toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
            } else {
                for (ToolCallback toolCallback : ToolCallbacks.from(tool)) {
                    toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
                }
            }
        }

        return toolCallbacks;
    }

    private static String getSystemPrompt(Resource systemPromptResource) {
        try (InputStream inputStream = systemPromptResource.getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                "Failed to read system prompt resource: " + systemPromptResource.getDescription(), exception);
        }
    }
}
