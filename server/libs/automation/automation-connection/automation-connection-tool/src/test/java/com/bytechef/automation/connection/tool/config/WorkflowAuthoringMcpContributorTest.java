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

package com.bytechef.automation.connection.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.connection.tool.ConnectionTools;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.component.tool.TaskTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowAuthoringMcpContributorTest {

    private static final List<String> AUTHORING_TOOL_NAMES = List.of(
        "getComponent", "getTrigger", "getTriggerDefinition", "listActions", "listComponents", "listTriggers",
        "searchComponents", "searchTriggers", "getAction", "searchClusterElements", "getClusterElement",
        "searchActions", "getActionDefinition", "getOutputProperty", "getProperties", "getTask",
        "getTaskProperties", "getTaskOutputProperty", "getTaskDefinition", "getTaskDispatcherBuildInstructions",
        "listTasks", "searchTasks", "getClusterElementsInstructions", "getScriptCodeInstructions",
        "getWorkflowBuildInstructions", "listConnections");

    private final WorkflowAuthoringMcpContributorConfiguration configuration =
        new WorkflowAuthoringMcpContributorConfiguration();

    @Test
    void testContributesExactlyTheReadOnlyAuthoringTools() {
        List<String> toolNames = getToolNames(getToolCallbacks());

        assertThat(toolNames)
            .hasSize(26)
            .doesNotHaveDuplicates()
            .containsExactlyInAnyOrderElementsOf(AUTHORING_TOOL_NAMES);
    }

    @Test
    void testDoesNotContributeWritesOrValidators() {
        assertThat(getToolNames(getToolCallbacks())).doesNotContain(
            "validateTask", "validateWorkflow", "updateScriptComponentCode", "lookupPropertyOptions");
    }

    @Test
    void testListConnectionsIsWorkspaceScoped() {
        ToolCallback listConnectionsToolCallback = getToolCallbacks().stream()
            .filter(toolCallback -> "listConnections".equals(
                toolCallback.getToolDefinition()
                    .name()))
            .findFirst()
            .orElseThrow();

        assertThat(listConnectionsToolCallback).isInstanceOf(WorkspaceScopedFlatToolCallback.class);
        assertThat(listConnectionsToolCallback.getToolDefinition()
            .inputSchema()).contains("workspaceId");
    }

    @Test
    void testOmitsListConnectionsWhenConnectionToolsAreAbsent() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of(
                "componentTools", mock(ComponentTools.class), "taskTools", mock(TaskTools.class),
                "workflowInstructionTools", mock(WorkflowInstructionTools.class)));

        List<String> toolNames = getToolNames(getToolCallbacks(beanFactory));

        assertThat(toolNames)
            .hasSize(25)
            .doesNotContain("listConnections");
    }

    @Test
    void testContributesOnlyListConnectionsWhenAnAuthoringToolBeanIsAbsent() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of(
                "componentTools", mock(ComponentTools.class), "taskTools", mock(TaskTools.class),
                "connectionTools", mock(ConnectionTools.class)));

        assertThat(getToolNames(getToolCallbacks(beanFactory))).containsExactly("listConnections");
    }

    @Test
    void testContributesNothingWithoutAnyToolBeans() {
        assertThat(getToolCallbacks(new StaticListableBeanFactory())).isEmpty();
    }

    @Test
    void testDescribesTheAuthoringLoopInOrder() {
        String instructions = WorkflowAuthoringMcpContributorConfiguration.authoringInstructions(
            authoringLoopToolNames());

        List<String> loop = List.of(
            "getWorkflowBuildInstructions", "searchComponents", "createProjectWorkflow", "getWorkflow",
            "updateWorkflow", "listConnections", "saveWorkflowTestConnection", "publishProject");

        int previous = -1;

        for (String name : loop) {
            Matcher matcher = Pattern.compile("\\b" + Pattern.quote(name) + "\\b")
                .matcher(instructions);

            assertThat(matcher.find()).as(name)
                .isTrue();
            assertThat(matcher.start()).as(name)
                .isGreaterThan(previous);

            previous = matcher.start();
        }
    }

    @Test
    void testOmitsTheStepsOfToolsThatAreNotRegistered() {
        Set<String> toolNames = authoringLoopToolNames();

        toolNames.removeAll(Set.of("listConnections", "publishProject"));

        assertThat(WorkflowAuthoringMcpContributorConfiguration.authoringInstructions(toolNames))
            .doesNotContain("listConnections", "publishProject", "\u2014");
    }

    @Test
    void testSuppliesTheAuthoringLoopOnlyWhenTheBuildInstructionsToolIsRegistered() {
        McpServerToolCallbackContributor contributor = getContributor(defaultBeanFactory());

        assertThat(contributor.getInstructions(authoringLoopToolNames()))
            .singleElement(InstanceOfAssertFactories.STRING)
            .startsWith("To author a workflow yourself");

        Set<String> toolNames = authoringLoopToolNames();

        toolNames.remove("getWorkflowBuildInstructions");

        assertThat(contributor.getInstructions(toolNames)).isEmpty();
    }

    private static Set<String> authoringLoopToolNames() {
        return new HashSet<>(
            Set.of(
                "createProject", "createProjectWorkflow", "getWorkflow", "updateWorkflow", "listConnections",
                "saveWorkflowTestConnection", "getWorkflowBuildInstructions", "searchComponents",
                "getActionDefinition", "searchTriggers", "getTriggerDefinition", "publishProject"));
    }

    private static StaticListableBeanFactory defaultBeanFactory() {
        return new StaticListableBeanFactory(
            Map.of(
                "componentTools", mock(ComponentTools.class), "taskTools", mock(TaskTools.class),
                "workflowInstructionTools", mock(WorkflowInstructionTools.class),
                "connectionTools", mock(ConnectionTools.class)));
    }

    private List<ToolCallback> getToolCallbacks() {
        return getToolCallbacks(defaultBeanFactory());
    }

    private List<ToolCallback> getToolCallbacks(StaticListableBeanFactory beanFactory) {
        McpServerToolCallbackContributor contributor = getContributor(beanFactory);

        return contributor.getToolCallbacks();
    }

    private McpServerToolCallbackContributor getContributor(StaticListableBeanFactory beanFactory) {
        return configuration.workflowAuthoringMcpContributor(
            beanFactory.getBeanProvider(ComponentTools.class), beanFactory.getBeanProvider(TaskTools.class),
            beanFactory.getBeanProvider(WorkflowInstructionTools.class),
            beanFactory.getBeanProvider(ConnectionTools.class), mock(WorkspaceFacade.class));
    }

    private static List<String> getToolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
