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

package com.bytechef.ai.copilot.config;

import com.bytechef.ai.copilot.tool.ClusterElementAgentToolCallback;
import com.bytechef.ai.copilot.tool.CodeEditorAgentToolCallback;
import com.bytechef.ai.copilot.tool.ConverterAgentToolCallback;
import com.bytechef.ai.copilot.tool.CopilotAgentType;
import com.bytechef.ai.copilot.tool.ProjectWorkflowAgentToolCallback;
import com.bytechef.ai.copilot.tool.SkillsAgentToolCallback;
import com.bytechef.ai.copilot.tool.WorkflowExecutionAgentToolCallback;
import com.bytechef.ai.copilot.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.copilot.tool.catalog.AgentToolContributor;
import com.bytechef.ai.copilot.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.copilot.tool.catalog.AgentToolScope;
import com.bytechef.ai.copilot.tool.catalog.AgentToolVariant;
import com.bytechef.ai.copilot.tool.catalog.SimpleAgentToolDefinition;
import com.bytechef.ai.copilot.tool.catalog.SubAgentChatModelResolver;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
class CopilotAgentToolContributorConfiguration {

    @Bean
    AgentToolContributor copilotAgentToolContributor(
        @Qualifier("workflowEditorAskSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowEditorAskFactoryProvider,
        @Qualifier("workflowEditorBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowEditorBuildFactoryProvider,
        @Qualifier("converterBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> converterBuildFactoryProvider,
        @Qualifier("clusterElementAskSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> clusterElementAskFactoryProvider,
        @Qualifier("clusterElementBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> clusterElementBuildFactoryProvider,
        @Qualifier("codeEditorAskSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> codeEditorAskFactoryProvider,
        @Qualifier("codeEditorBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> codeEditorBuildFactoryProvider,
        @Qualifier("skillsAskSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> skillsAskFactoryProvider,
        @Qualifier("skillsBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> skillsBuildFactoryProvider,
        @Qualifier("workflowExecutionBuildSubAgentChatClientFactory") //
        ObjectProvider<AgentToolChatClientFactory> workflowExecutionBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        SubAgentChatModelResolver chatModelResolver = chatModelResolverProvider.getIfAvailable();

        List<AgentToolDefinition> definitions = List.of(
            new SimpleAgentToolDefinition(
                "buildWorkflow", CopilotAgentType.BUILD_WORKFLOW,
                Set.of(AgentToolScope.PROJECT),
                variant -> factoryForVariant(
                    variant, workflowEditorAskFactoryProvider, workflowEditorBuildFactoryProvider),
                chatClientFactory -> new ProjectWorkflowAgentToolCallback(chatClientFactory, chatModelResolver)),
            new SimpleAgentToolDefinition(
                "importWorkflow", CopilotAgentType.IMPORT_WORKFLOW, Set.of(AgentToolScope.PROJECT),
                variant -> variant == AgentToolVariant.BUILD
                    ? converterBuildFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new ConverterAgentToolCallback(chatClientFactory, chatModelResolver)),
            new SimpleAgentToolDefinition(
                "configureClusterElement", CopilotAgentType.CONFIGURE_CLUSTER_ELEMENT, Set.of(),
                variant -> factoryForVariant(
                    variant, clusterElementAskFactoryProvider, clusterElementBuildFactoryProvider),
                chatClientFactory -> new ClusterElementAgentToolCallback(chatClientFactory, chatModelResolver)),
            new SimpleAgentToolDefinition(
                "writeScript", CopilotAgentType.WRITE_SCRIPT, Set.of(),
                variant -> factoryForVariant(variant, codeEditorAskFactoryProvider, codeEditorBuildFactoryProvider),
                chatClientFactory -> new CodeEditorAgentToolCallback(chatClientFactory, chatModelResolver)),
            new SimpleAgentToolDefinition(
                "authorSkill", CopilotAgentType.SKILLS, Set.of(),
                variant -> factoryForVariant(variant, skillsAskFactoryProvider, skillsBuildFactoryProvider),
                chatClientFactory -> new SkillsAgentToolCallback(chatClientFactory, chatModelResolver)),
            new SimpleAgentToolDefinition(
                "debugWorkflowExecution", CopilotAgentType.DEBUG_WORKFLOW_EXECUTION, Set.of(),
                variant -> variant == AgentToolVariant.BUILD
                    ? workflowExecutionBuildFactoryProvider.getIfAvailable() : null,
                chatClientFactory -> new WorkflowExecutionAgentToolCallback(chatClientFactory, chatModelResolver)));

        return () -> definitions;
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
