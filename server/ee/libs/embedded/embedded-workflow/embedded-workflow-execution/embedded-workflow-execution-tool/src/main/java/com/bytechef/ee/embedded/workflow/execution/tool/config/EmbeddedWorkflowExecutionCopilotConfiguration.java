/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.tool.config;

import com.agui.core.exception.AGUIException;
import com.agui.core.state.State;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationWorkflowTools;
import com.bytechef.ee.embedded.workflow.execution.tool.EmbeddedWorkflowExecutionAgentType;
import com.bytechef.ee.embedded.workflow.execution.tool.IntegrationWorkflowExecutionTools;
import com.bytechef.ee.embedded.workflow.execution.tool.agent.EmbeddedWorkflowExecutionSpringAIAgent;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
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
public class EmbeddedWorkflowExecutionCopilotConfiguration {

    private final State state = new State();

    @Bean
    EmbeddedWorkflowExecutionSpringAIAgent workflowExecutionEmbeddedAskSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools,
        ReadIntegrationWorkflowTools readIntegrationWorkflowTools, ComponentTools componentTools,
        WorkflowValidatorTools workflowValidatorTools, WorkflowInstructionTools workflowInstructionTools,
        WebSearchToolCallbackProvider webSearchToolCallbackProvider,
        @Value("classpath:prompt_workflow_execution_embedded_ask.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {

        List<Object> tools = List.of(
            integrationWorkflowExecutionTools, readIntegrationWorkflowTools, componentTools, workflowValidatorTools,
            workflowInstructionTools);

        EmbeddedWorkflowExecutionSpringAIAgent springAIAgent = EmbeddedWorkflowExecutionSpringAIAgent.builder()
            .agentId(EmbeddedWorkflowExecutionAgentType.WORKFLOW_EXECUTION_EMBEDDED_ASK.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptResource))
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();

        springAIAgent.setWebSearchToolCallbackProvider(webSearchToolCallbackProvider);

        return springAIAgent;
    }

    @Bean
    EmbeddedWorkflowExecutionSpringAIAgent workflowExecutionEmbeddedBuildSpringAIAgent(
        ChatMemory chatMemory, ChatModel chatModel,
        IntegrationWorkflowExecutionTools integrationWorkflowExecutionTools,
        IntegrationWorkflowTools integrationWorkflowTools, ComponentTools componentTools, TaskTools taskTools,
        WorkflowValidatorTools workflowValidatorTools, WorkflowInstructionTools workflowInstructionTools,
        @Value("classpath:prompt_workflow_execution_embedded_build.txt") Resource promptResource,
        SecurityContextRehydrator securityContextRehydrator,
        ObjectProvider<OverrideChatClientResolver> overrideChatClientResolverProvider) throws AGUIException {

        List<Object> tools = List.of(
            integrationWorkflowExecutionTools, integrationWorkflowTools, componentTools, taskTools,
            workflowValidatorTools, workflowInstructionTools);

        return EmbeddedWorkflowExecutionSpringAIAgent.builder()
            .agentId(EmbeddedWorkflowExecutionAgentType.WORKFLOW_EXECUTION_EMBEDDED_BUILD.key())
            .chatMemory(chatMemory)
            .chatModel(chatModel)
            .systemMessage(getSystemPrompt(promptResource))
            .toolCallbacks(wrapTools(securityContextRehydrator, tools))
            .state(state)
            .overrideChatClientResolver(overrideChatClientResolverProvider.getIfAvailable())
            .build();
    }

    private static List<ToolCallback> wrapTools(
        SecurityContextRehydrator securityContextRehydrator, List<Object> tools) {

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (Object tool : tools) {
            for (ToolCallback toolCallback : ToolCallbacks.from(tool)) {
                toolCallbacks.add(RehydrateContextToolCallback.wrap(toolCallback, securityContextRehydrator));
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
