/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.configuration.tool.ProjectWorkflowAgentToolCallback;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAgentType;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
class EmbeddedAgentToolContributorConfiguration {

    static final AgentType AGENT_TYPE = EmbeddedAgentType.BUILD_EMBEDDED_INTEGRATION_WORKFLOW;

    static final String TOOL_NAME = AGENT_TYPE.key();

    static final String DESCRIPTION =
        """
            Delegate a user request about whole embedded INTEGRATION workflows to the specialised Embedded
            Workflow Editor subagent. Use this for requests that design, edit, debug, or explain an
            integration's workflows (orchestration of tasks, triggers, conditions, loops). It also manages
            the integrations themselves (list/create/update/delete/publish). Returns the updated workflow JSON plus a
            change rationale. This is the embedded counterpart of buildWorkflow (which targets
            automation projects). To edit an existing integration's workflow, include its workflowId in
            the request; to create a new integration, describe it in the request instead.""";

    static final String BUILD_EMBEDDED_INTEGRATION_WORKFLOW_INSTRUCTIONS = """
        Author integration workflows yourself with createIntegrationWorkflow, updateIntegrationWorkflow and the \
        component, task and workflow instruction tools. Call buildEmbeddedIntegrationWorkflow only when the user \
        asks for it or the build is too large for your context: it hands a plain-language instruction to a \
        server-side AI model and needs an AI provider enabled; if it reports none, author the integration workflow \
        yourself.""";

    @Bean
    AgentToolContributor embeddedAgentToolContributor(
        @Qualifier("workflowEditorEmbeddedBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowEditorEmbeddedBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                TOOL_NAME, AGENT_TYPE, Set.of(AgentToolScope.MANAGEMENT_MCP),
                variant -> variant == AgentToolVariant.BUILD
                    ? workflowEditorEmbeddedBuildFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new ProjectWorkflowAgentToolCallback(
                    chatClientFactory, chatModelResolver, TOOL_NAME, DESCRIPTION, AGENT_TYPE))
                        .withoutWorkspaceScope()
                        .withInstructions(toolNames -> toolNames.contains("updateIntegrationWorkflow")
                            ? BUILD_EMBEDDED_INTEGRATION_WORKFLOW_INSTRUCTIONS : null));

        return () -> definitions;
    }
}
