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

package com.bytechef.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowMcpTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ProjectMcpContributorConfigurationTest {

    private static final String DEFINITION_JSON =
        "{\"label\":\"Test\",\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"manual/v1/manual\"}],\"tasks\":[]}";

    private final ProjectMcpContributorConfiguration configuration = new ProjectMcpContributorConfiguration();

    @Test
    void testOmitsTheExcludedProjectTools() {
        List<String> toolNames = getToolNames(createContributor(true));

        assertThat(toolNames)
            .contains("listProjects", "createProject", "getWorkflow", "updateWorkflow", "listWorkspaces")
            .doesNotContain("getProjectStatus", "searchProjects");
    }

    @Test
    void testWrapsTheToolsThatValidateOrBindInAnEnvironment() {
        List<ToolCallback> toolCallbacks = createContributor(true).getToolCallbacks();

        assertThat(toolCallbacks)
            .filteredOn(toolCallback -> toolCallback instanceof EnvironmentScopedToolCallback)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "checkWorkflow", "createProjectWorkflow", "saveWorkflowTestConnection", "updateWorkflow");
    }

    @Test
    void testServesTheCreateProjectWorkflowThatTakesADefinition() {
        List<ToolCallback> createToolCallbacks = createContributor(true).getToolCallbacks()
            .stream()
            .filter(toolCallback -> "createProjectWorkflow".equals(toolCallback.getToolDefinition()
                .name()))
            .toList();

        assertThat(createToolCallbacks).hasSize(1);

        String inputSchema = createToolCallbacks.getFirst()
            .getToolDefinition()
            .inputSchema();

        assertThat(JsonUtils.readMap(inputSchema)).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("projectId", "name", "description", "definition");
    }

    @Test
    void testContributesNothingWhenNoProjectToolBeanIsPresent() {
        assertThat(createContributor(false).getToolCallbacks()).isEmpty();
    }

    @Test
    void testContributesTheWorkflowEditorDescriptorForGetWorkflow() {
        Map<String, McpAppUiDescriptor> descriptors = createContributor(true).getMcpAppUiDescriptors();

        assertThat(descriptors).containsOnlyKeys("getWorkflow");

        McpAppUiDescriptor descriptor = descriptors.get("getWorkflow");

        assertThat(descriptor.resourceUri()).isEqualTo(ProjectMcpContributorConfiguration.WORKFLOW_EDITOR_URI);
        assertThat(descriptor.viewerInstruction()).startsWith("getWorkflow shows a workflow's canvas");
    }

    @Test
    void testWorkflowShaperReadsTheDefinitionStringOfAGetWorkflowResult() {
        Map<String, Object> structuredContent = ProjectMcpContributorConfiguration.shapeWorkflow(
            "{\"id\":\"abc\",\"name\":\"Test\",\"definition\":" + JsonUtils.write(DEFINITION_JSON) + "}");

        assertDefinition(structuredContent);
    }

    @Test
    void testWorkflowShaperReadsADefinitionObject() {
        Map<String, Object> structuredContent = ProjectMcpContributorConfiguration.shapeWorkflow(
            "{\"id\":\"abc\",\"definition\":" + DEFINITION_JSON + "}");

        assertDefinition(structuredContent);
    }

    @Test
    void testWorkflowShaperReturnsNullWithoutADefinition() {
        assertThat(ProjectMcpContributorConfiguration.shapeWorkflow("{\"error\":\"Workflow not found\"}"))
            .isNull();
        assertThat(ProjectMcpContributorConfiguration.shapeWorkflow("{\"id\":\"abc\",\"definition\":\" \"}"))
            .isNull();
    }

    @SuppressWarnings("unchecked")
    private static void assertDefinition(Map<String, Object> structuredContent) {
        assertThat(structuredContent).containsOnlyKeys("definition");

        Map<String, Object> definition = (Map<String, Object>) structuredContent.get("definition");

        assertThat(definition).containsEntry("label", "Test");
        assertThat(definition.get("triggers")).isInstanceOf(List.class);
    }

    private McpServerToolCallbackContributor createContributor(boolean withTools) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        if (withTools) {
            beanFactory.registerSingleton("projectTools", mock(ProjectTools.class));
            beanFactory.registerSingleton(
                "projectWorkflowLifecycleTools", mock(ProjectWorkflowLifecycleTools.class));
            beanFactory.registerSingleton("projectWorkflowMcpTools", mock(ProjectWorkflowMcpTools.class));
            beanFactory.registerSingleton("workspaceTools", mock(WorkspaceTools.class));
        }

        return configuration.projectMcpContributor(
            beanFactory.getBeanProvider(ProjectTools.class),
            beanFactory.getBeanProvider(ProjectWorkflowLifecycleTools.class),
            beanFactory.getBeanProvider(ProjectWorkflowMcpTools.class),
            beanFactory.getBeanProvider(WorkspaceTools.class));
    }

    private static List<String> getToolNames(McpServerToolCallbackContributor contributor) {
        return contributor.getToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
