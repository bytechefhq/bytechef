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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.copilot.tool.catalog.AgentToolContributor;
import com.bytechef.ai.copilot.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.copilot.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.automation.configuration.tool.PersistedWorkflowChecker;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.WorkflowAgentToolContributorConfiguration;
import com.bytechef.automation.workflow.execution.tool.WorkflowExecutionAgentToolContributorConfiguration;
import com.bytechef.platform.ai.skill.tool.SkillsAgentToolContributorConfiguration;
import com.bytechef.platform.component.tool.ClusterElementAgentToolContributorConfiguration;
import com.bytechef.platform.workflow.tool.CodeEditorAgentToolContributorConfiguration;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
final class AgentToolAskCapabilityTest {

    @Test
    void testOnlyImportWorkflowIsNotAskCapable() {
        List<AgentToolDefinition> definitions = definitions();

        assertThat(definitions).hasSize(6);

        assertThat(definitions).filteredOn(definition -> !definition.askCapable())
            .extracting(AgentToolDefinition::name)
            .containsExactly("importWorkflow");
    }

    @Test
    void testConverterPromptStillForbidsAsking() throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream("/prompt_converter_build.txt")) {
            assertThat(inputStream).isNotNull();

            String prompt = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(prompt).contains("You must NEVER ask the user any questions");
        }
    }

    @Test
    void testSubAgentPromptSaysItHasNoConnectionPickers() throws IOException {
        try (InputStream inputStream =
            getClass().getResourceAsStream("/prompt_workflow_editor_build_sub_agent.txt")) {

            assertThat(inputStream).isNotNull();

            String prompt = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(prompt).contains("You do not have these tools: selectConnection")
                .doesNotContain("askUserQuestion");
        }
    }

    private static List<AgentToolDefinition> definitions() {
        AgentToolContributor workflowContributor = workflowAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(SubAgentChatModelResolver.class)),
            absent(), absent());

        AgentToolContributor platformContributor = platformAgentToolContributor(
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(AgentToolChatClientFactory.class)),
            present(mock(SubAgentChatModelResolver.class)));

        List<AgentToolDefinition> definitions = new ArrayList<>(
            workflowContributor.getAgentToolDefinitions());

        definitions.addAll(platformContributor.getAgentToolDefinitions());

        return definitions;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(value);

        return objectProvider;
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> absent() {
        return mock(ObjectProvider.class);
    }

    private static AgentToolContributor platformAgentToolContributor(
        ObjectProvider<AgentToolChatClientFactory> clusterElementAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> clusterElementBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> codeEditorAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> codeEditorBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> skillsAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> skillsBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider) {

        AgentToolContributor contributor1 =
            new ClusterElementAgentToolContributorConfiguration().clusterElementAgentToolContributor(
                clusterElementAskFactoryProvider, clusterElementBuildFactoryProvider, chatModelResolverProvider);
        AgentToolContributor contributor2 =
            new CodeEditorAgentToolContributorConfiguration().codeEditorAgentToolContributor(
                codeEditorAskFactoryProvider, codeEditorBuildFactoryProvider, chatModelResolverProvider);
        AgentToolContributor contributor3 =
            new SkillsAgentToolContributorConfiguration().skillsAgentToolContributor(
                skillsAskFactoryProvider, skillsBuildFactoryProvider, chatModelResolverProvider);

        List<String> order = List.of("configureClusterElement", "writeScript", "authorSkill");

        return () -> Stream.of(contributor1, contributor2, contributor3)
            .flatMap(contributor -> contributor.getAgentToolDefinitions()
                .stream())
            .sorted(Comparator.comparingInt(definition -> order.indexOf(definition.name())))
            .toList();
    }

    private static AgentToolContributor workflowAgentToolContributor(
        ObjectProvider<AgentToolChatClientFactory> workflowEditorAskFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> workflowEditorBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> converterBuildFactoryProvider,
        ObjectProvider<AgentToolChatClientFactory> workflowExecutionBuildFactoryProvider,
        ObjectProvider<SubAgentChatModelResolver> chatModelResolverProvider,
        ObjectProvider<ProjectWorkflowLifecycleTools> projectWorkflowLifecycleToolsProvider,
        ObjectProvider<PersistedWorkflowChecker> persistedWorkflowCheckerProvider) {

        AgentToolContributor contributor1 =
            new WorkflowExecutionAgentToolContributorConfiguration().workflowExecutionAgentToolContributor(
                workflowExecutionBuildFactoryProvider, chatModelResolverProvider);
        AgentToolContributor contributor2 =
            new WorkflowAgentToolContributorConfiguration().workflowAgentToolContributor(
                workflowEditorAskFactoryProvider, workflowEditorBuildFactoryProvider, converterBuildFactoryProvider,
                chatModelResolverProvider, projectWorkflowLifecycleToolsProvider, persistedWorkflowCheckerProvider);

        List<String> order = List.of("buildWorkflow", "importWorkflow", "debugWorkflowExecution");

        return () -> Stream.of(contributor1, contributor2)
            .flatMap(contributor -> contributor.getAgentToolDefinitions()
                .stream())
            .sorted(Comparator.comparingInt(definition -> order.indexOf(definition.name())))
            .toList();
    }
}
