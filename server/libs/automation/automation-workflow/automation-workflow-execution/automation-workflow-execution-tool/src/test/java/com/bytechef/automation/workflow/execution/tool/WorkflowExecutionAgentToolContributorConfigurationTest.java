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

package com.bytechef.automation.workflow.execution.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ScriptTools;
import com.bytechef.automation.workflow.execution.tool.config.WorkflowExecutionAgentConfiguration;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
class WorkflowExecutionAgentToolContributorConfigurationTest {

    private static final Resource PROMPT_RESOURCE = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

    private final WorkflowExecutionAgentConfiguration workflowExecutionAgentConfiguration =
        new WorkflowExecutionAgentConfiguration(
            PROMPT_RESOURCE, mock(WorkflowValidatorTools.class), mock(WorkflowInstructionTools.class));

    @Test
    void testContributesDebugWorkflowExecutionToTheAiHubAndTheManagementMcpServer() {
        AgentToolDefinition definition = debugWorkflowExecutionDefinition(
            present(mock(AgentToolChatClientFactory.class)), present(mock(AgentToolChatClientFactory.class)));

        assertThat(definition.name()).isEqualTo("debugWorkflowExecution");
        assertThat(definition.agentType()).isEqualTo(WorkflowExecutionAgentType.DEBUG_WORKFLOW_EXECUTION);
        assertThat(definition.scopes()).isEqualTo(Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP));
        assertThat(definition.askCapable()).isTrue();
        assertThat(definition.instructions(Set.of())).isNull();
    }

    @Test
    void testTheAskFactoryReturnsTheBeanClientForANullModelAndRebuildsForAnOverrideModel() {
        WorkflowExecutionTools workflowExecutionTools = mock(WorkflowExecutionTools.class);
        ReadProjectWorkflowTools readProjectWorkflowTools = mock(ReadProjectWorkflowTools.class);
        ComponentTools componentTools = mock(ComponentTools.class);

        ChatClient beanClient = workflowExecutionAgentConfiguration.workflowExecutionAskSubAgentChatClient(
            mock(ChatModel.class), workflowExecutionTools, readProjectWorkflowTools, componentTools, PROMPT_RESOURCE);

        AgentToolChatClientFactory factory =
            workflowExecutionAgentConfiguration.workflowExecutionAskSubAgentChatClientFactory(
                beanClient, workflowExecutionTools, readProjectWorkflowTools, componentTools, PROMPT_RESOURCE);

        AgentToolChatClientFactory askFactory = debugWorkflowExecutionDefinition(
            present(factory), present(mock(AgentToolChatClientFactory.class)))
                .chatClientFactory(AgentToolVariant.ASK);

        assertThat(askFactory.get(null)).isSameAs(beanClient);
        assertThat(askFactory.get(mock(ChatModel.class))).isNotSameAs(beanClient);
    }

    @Test
    void testTheBuildFactoryReturnsTheBeanClientForANullModelAndRebuildsForAnOverrideModel() {
        WorkflowExecutionTools workflowExecutionTools = mock(WorkflowExecutionTools.class);
        ProjectWorkflowTools projectWorkflowTools = mock(ProjectWorkflowTools.class);
        ScriptTools scriptTools = mock(ScriptTools.class);
        TaskTools taskTools = mock(TaskTools.class);

        ChatClient beanClient = workflowExecutionAgentConfiguration.workflowExecutionBuildSubAgentChatClient(
            mock(ChatModel.class), workflowExecutionTools, projectWorkflowTools, scriptTools, taskTools);

        AgentToolChatClientFactory factory =
            workflowExecutionAgentConfiguration.workflowExecutionBuildSubAgentChatClientFactory(
                beanClient, workflowExecutionTools, projectWorkflowTools, scriptTools, taskTools);

        AgentToolChatClientFactory buildFactory = debugWorkflowExecutionDefinition(
            present(mock(AgentToolChatClientFactory.class)), present(factory))
                .chatClientFactory(AgentToolVariant.BUILD);

        assertThat(buildFactory.get(null)).isSameAs(beanClient);
        assertThat(buildFactory.get(mock(ChatModel.class))).isNotSameAs(beanClient);
    }

    private static AgentToolDefinition debugWorkflowExecutionDefinition(
        ObjectProvider<AgentToolChatClientFactory> workflowExecutionAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> workflowExecutionBuildFactoryProvider) {

        List<AgentToolDefinition> definitions = new WorkflowExecutionAgentToolContributorConfiguration()
            .workflowExecutionAgentToolContributor(
                workflowExecutionAskFactoryProvider, workflowExecutionBuildFactoryProvider,
                present(mock(SubAgentChatModelResolver.class)))
            .getAgentToolDefinitions();

        assertThat(definitions).hasSize(1);

        return definitions.getFirst();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }
}
