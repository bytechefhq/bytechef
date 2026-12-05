/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.configuration.tool.ConverterAgentToolCallback.TargetWorkflowManager;
import com.bytechef.automation.configuration.tool.model.ProjectWorkflowInfo;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowAgentToolContributorConfiguration {

    static final String IMPORT_WORKFLOW_INSTRUCTIONS =
        """
            To import an external workflow (n8n, Make, Zapier, Workato): createProject (if needed) → \
            importWorkflow with the source definition and the projectId for a new workflow or the workflowId for \
            an existing one.""";

    private static final String BUILD_WORKFLOW_INSTRUCTIONS = """
        Author workflows yourself with the component, task and workflow instruction tools. Call buildWorkflow only \
        when the user asks for it or the build is too large for your context: it hands a plain-language instruction \
        to a server-side AI model, takes the projectId for a new workflow (createProject first if needed) or the \
        workflowId for an existing one, and needs an AI provider enabled; if it reports none, author the workflow \
        yourself.""";

    private static final String IMPORTED_WORKFLOW_NAME = "Imported workflow";

    @Bean
    public AgentToolContributor workflowAgentToolContributor(
        @Qualifier("workflowEditorAskSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowEditorAskFactoryProvider,
        @Qualifier("workflowEditorBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowEditorBuildFactoryProvider,
        @Qualifier("converterBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> converterBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        TargetWorkflowManager targetWorkflowManager = getTargetWorkflowManager(
            projectWorkflowLifecycleToolsProvider.getIfAvailable());

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                "buildWorkflow", AutomationConfigurationAgentType.BUILD_WORKFLOW,
                Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT),
                variant -> factoryForVariant(
                    variant, workflowEditorAskFactoryProvider, workflowEditorBuildFactoryProvider),
                chatClientFactory -> new ProjectWorkflowAgentToolCallback(
                    chatClientFactory, chatModelResolver, persistedWorkflowCheckerProvider.getIfAvailable()))
                        .withInstructions(toolNames -> BUILD_WORKFLOW_INSTRUCTIONS),
            new SimpleAgentToolDefinition(
                "importWorkflow", AutomationConfigurationAgentType.IMPORT_WORKFLOW,
                Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP, AgentToolScope.PROJECT),
                variant -> variant == AgentToolVariant.BUILD
                    ? converterBuildFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new ConverterAgentToolCallback(
                    chatClientFactory, chatModelResolver, targetWorkflowManager),
                false)
                    .withInstructions(toolNames -> IMPORT_WORKFLOW_INSTRUCTIONS));

        return () -> definitions;
    }

    @Nullable
    private static TargetWorkflowManager getTargetWorkflowManager(
        @Nullable ProjectWorkflowLifecycleTools projectWorkflowLifecycleTools) {

        if (projectWorkflowLifecycleTools == null) {
            return null;
        }

        return new TargetWorkflowManager() {

            @Override
            public String createWorkflow(long projectId, ToolContext toolContext) {
                ProjectWorkflowInfo projectWorkflowInfo = projectWorkflowLifecycleTools.createProjectWorkflow(
                    projectId, IMPORTED_WORKFLOW_NAME, null, toolContext);

                return projectWorkflowInfo.workflowId();
            }

            @Override
            public void deleteWorkflow(String workflowId, ToolContext toolContext) {
                projectWorkflowLifecycleTools.deleteWorkflow(workflowId, toolContext);
            }
        };
    }

    @Nullable
    private static AgentToolChatClientFactory factoryForVariant(
        AgentToolVariant variant, ObjectProvider<AgentToolChatClientFactory> askProvider,
        ObjectProvider<AgentToolChatClientFactory> buildProvider) {

        return switch (variant) {
            case ASK -> askProvider.getIfAvailable();
            case BUILD -> buildProvider.getIfAvailable();
        };
    }
}
