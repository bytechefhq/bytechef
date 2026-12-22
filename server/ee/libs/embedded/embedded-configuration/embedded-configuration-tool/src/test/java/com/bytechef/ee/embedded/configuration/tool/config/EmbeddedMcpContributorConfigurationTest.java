/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.ScopedProjectGuard;
import com.bytechef.ee.embedded.configuration.dto.IntegrationWorkflowDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationScopedToolCallback;
import com.bytechef.ee.embedded.configuration.tool.EmbeddedAutomationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationTools;
import com.bytechef.ee.embedded.configuration.tool.IntegrationWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadEmbeddedAutomationCodeWorkflowTools;
import com.bytechef.ee.embedded.configuration.tool.ReadIntegrationCodeWorkflowTools;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class EmbeddedMcpContributorConfigurationTest {

    private McpServerToolCallbackContributor contributor;

    @BeforeEach
    void beforeEach() {
        contributor = contributor();
    }

    @Test
    void testServesTheIntegrationToolsUnderNamesThatDoNotCollideWithAutomation() {
        assertThat(toolCallbacksByName().keySet())
            .contains(
                "listIntegrations", "createIntegration", "publishIntegration", "createIntegrationWorkflow",
                "getIntegrationWorkflow", "listIntegrationWorkflows", "searchIntegrationWorkflows",
                "updateIntegrationWorkflow", "deleteIntegrationWorkflow")
            .doesNotContain("getWorkflow", "listWorkflows", "searchWorkflows", "updateWorkflow", "deleteWorkflow");
    }

    @Test
    void testDescriptionsNameTheRenamedTools() {
        ToolDefinition toolDefinition = toolCallbacksByName().get("updateIntegrationWorkflow")
            .getToolDefinition();

        assertThat(toolDefinition.description()).contains("getIntegrationWorkflow")
            .doesNotContainPattern("\\bgetWorkflow\\b");
        assertThat(toolDefinition.inputSchema()).doesNotContainPattern("\\bgetWorkflow\\b");
    }

    @Test
    void testOnlyTheValidatingToolsTakeAnEnvironment() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.get("createIntegrationWorkflow"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("updateIntegrationWorkflow"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("listIntegrations"))
            .isNotInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("updateIntegrationWorkflow")
            .getToolDefinition()
            .inputSchema()).contains("environment");
    }

    @Test
    void testEveryToolIsAnEmbeddedTool() {
        assertThat(contributor.getPlatformTypes("listIntegrations")).containsExactly(PlatformType.EMBEDDED);
    }

    @Test
    void testOnlyToolsWhoseFacadeNeedsATenantAdminRequireAnAdmin() {
        assertThat(toolCallbacksByName().keySet())
            .filteredOn(contributor::isAdminRequired)
            .containsExactlyInAnyOrder(
                "createEmbeddedAutomationCodeWorkflow", "createEmbeddedAutomationWorkflow",
                "createIntegrationCodeWorkflow", "getEmbeddedAutomationCodeWorkflowSource",
                "getIntegrationCodeWorkflowSource", "listEmbeddedAutomationCodeWorkflows",
                "listEmbeddedAutomationWorkflows", "listIntegrationCodeWorkflows",
                "updateEmbeddedAutomationCodeWorkflowSource", "updateIntegrationCodeWorkflowSource");
    }

    @Test
    void testInstructionsDescribeAuthoringTheIntegrationWorkflowDirectly() {
        assertThat(contributor.getInstructions(Set.of("createIntegrationWorkflow")))
            .singleElement()
            .asString()
            .contains("updateIntegrationWorkflow", "getWorkflowBuildInstructions");
        assertThat(contributor.getInstructions(Set.of("listProjects"))).isEmpty();
    }

    @Test
    void testServesTheEmbeddedAutomationToolsScopedToOneAutomation() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.keySet())
            .contains(
                "listEmbeddedAutomations", "getEmbeddedAutomation", "createEmbeddedAutomation",
                "publishEmbeddedAutomation", "createEmbeddedAutomationWorkflow", "getEmbeddedAutomationWorkflow",
                "listEmbeddedAutomationWorkflows", "updateEmbeddedAutomationWorkflow")
            .doesNotContain("createProjectWorkflow", "saveWorkflowTestConnection");
        assertThat(toolCallbacksByName.get("getEmbeddedAutomationWorkflow"))
            .isInstanceOf(EmbeddedAutomationScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("createEmbeddedAutomationWorkflow"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("updateEmbeddedAutomationWorkflow")
            .getToolDefinition()
            .description()).contains("getEmbeddedAutomationWorkflow")
                .doesNotContainPattern("\\bgetWorkflow\\b");
        assertThat(contributor.getPlatformTypes("updateEmbeddedAutomationWorkflow"))
            .containsExactly(PlatformType.EMBEDDED);
    }

    @Test
    void testServesTheSampleOutputToolsUnderEmbeddedNamesScopedToAnEnvironment() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.keySet())
            .contains("saveIntegrationWorkflowNodeSampleOutput", "saveEmbeddedAutomationWorkflowNodeSampleOutput")
            .doesNotContain("saveWorkflowNodeSampleOutput");
        assertThat(toolCallbacksByName.get("saveIntegrationWorkflowNodeSampleOutput"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("saveEmbeddedAutomationWorkflowNodeSampleOutput"))
            .isInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(toolCallbacksByName.get("saveIntegrationWorkflowNodeSampleOutput")
            .getToolDefinition()
            .description()).contains("createIntegrationWorkflow or updateIntegrationWorkflow");
        assertThat(toolCallbacksByName.get("saveEmbeddedAutomationWorkflowNodeSampleOutput")
            .getToolDefinition()
            .description()).contains("createEmbeddedAutomationWorkflow or updateEmbeddedAutomationWorkflow");
    }

    @Test
    void testInstructionsNameTheSampleOutputTools() {
        assertThat(contributor.getInstructions(Set.of("createIntegrationWorkflow")))
            .singleElement()
            .asString()
            .contains("saveIntegrationWorkflowNodeSampleOutput");
        assertThat(contributor.getInstructions(Set.of("createEmbeddedAutomationWorkflow")))
            .singleElement()
            .asString()
            .contains("saveEmbeddedAutomationWorkflowNodeSampleOutput");
    }

    @Test
    void testInstructionsDescribeAuthoringTheEmbeddedAutomationWorkflowDirectly() {
        assertThat(contributor.getInstructions(Set.of("createEmbeddedAutomationWorkflow")))
            .singleElement()
            .asString()
            .contains("updateEmbeddedAutomationWorkflow", "listEmbeddedAutomations");
    }

    @Test
    void testServesTheEmbeddedCodeWorkflowTools() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.keySet())
            .contains(
                "listIntegrationCodeWorkflows", "getIntegrationCodeWorkflowSource", "createIntegrationCodeWorkflow",
                "updateIntegrationCodeWorkflowSource");
        assertThat(toolCallbacksByName.get("updateIntegrationCodeWorkflowSource"))
            .isNotInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(contributor.getPlatformTypes("createIntegrationCodeWorkflow"))
            .containsExactly(PlatformType.EMBEDDED);
    }

    @Test
    void testInstructionsDescribeWritingTheEmbeddedCodeWorkflowSourceDirectly() {
        assertThat(contributor.getInstructions(Set.of("updateIntegrationCodeWorkflowSource")))
            .singleElement()
            .asString()
            .contains("createIntegrationCodeWorkflow", "listIntegrationCodeWorkflows", "publishIntegration");
    }

    @Test
    void testServesTheEmbeddedAutomationCodeWorkflowTools() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        assertThat(toolCallbacksByName.keySet())
            .contains(
                "listEmbeddedAutomationCodeWorkflows", "getEmbeddedAutomationCodeWorkflowSource",
                "createEmbeddedAutomationCodeWorkflow", "updateEmbeddedAutomationCodeWorkflowSource");
        assertThat(toolCallbacksByName.get("updateEmbeddedAutomationCodeWorkflowSource"))
            .isNotInstanceOf(EnvironmentScopedToolCallback.class);
        assertThat(contributor.isAdminRequired("createEmbeddedAutomationCodeWorkflow")).isTrue();
    }

    @Test
    void testInstructionsDescribeWritingTheEmbeddedAutomationCodeWorkflowSourceDirectly() {
        assertThat(contributor.getInstructions(Set.of("updateEmbeddedAutomationCodeWorkflowSource")))
            .singleElement()
            .asString()
            .contains(
                "createEmbeddedAutomationCodeWorkflow", "listEmbeddedAutomationCodeWorkflows",
                "publishEmbeddedAutomation");
    }

    @Test
    void testReadToolsOpenInTheWorkflowEditorAndTheCodeWorkflowViewer() {
        Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

        assertThat(toolCallbacksByName().keySet()).containsAll(descriptors.keySet());
        assertThat(descriptors).containsOnlyKeys(
            "getEmbeddedAutomationCodeWorkflowSource", "getEmbeddedAutomationWorkflow",
            "getIntegrationCodeWorkflowSource", "getIntegrationWorkflow");
        assertThat(
            List.of(descriptors.get("getEmbeddedAutomationWorkflow"), descriptors.get("getIntegrationWorkflow")))
                .extracting(McpAppUiDescriptor::resourceUri)
                .containsOnly(EmbeddedMcpContributorConfiguration.WORKFLOW_VIEWER_URI);
        assertThat(
            List.of(
                descriptors.get("getEmbeddedAutomationCodeWorkflowSource"),
                descriptors.get("getIntegrationCodeWorkflowSource")))
                    .extracting(McpAppUiDescriptor::resourceUri)
                    .containsOnly(EmbeddedMcpContributorConfiguration.CODE_WORKFLOW_VIEWER_URI);
        assertThat(descriptors)
            .allSatisfy(
                (toolName, descriptor) -> assertThat(descriptor.viewerInstruction()).startsWith(toolName + " shows "));
    }

    @Test
    void testEmbeddedAutomationOutlineStillDrawsTheCanvas() {
        McpAppUiDescriptor descriptor = contributor.getMcpAppUiDescriptors()
            .get("getEmbeddedAutomationWorkflow");

        assertThat(
            descriptor.structuredContentShaper()
                .apply("{\"id\":\"abc\",\"outline\":\"version 1\"}"))
                    .isEqualTo(Map.of("definition", Map.of("label", "Test")));
    }

    @Test
    void testIntegrationOutlineStillDrawsTheCanvas() {
        McpAppUiDescriptor descriptor = contributor.getMcpAppUiDescriptors()
            .get("getIntegrationWorkflow");

        assertThat(
            descriptor.structuredContentShaper()
                .apply("{\"workflow_id\":\"abc\",\"outline\":\"version 1\"}"))
                    .isEqualTo(Map.of("definition", Map.of("label", "Integration")));
    }

    @Test
    void testIntegrationOutlineDrawsNoCanvasWhenTheWorkflowCannotBeRead() {
        McpAppUiDescriptor descriptor = contributor.getMcpAppUiDescriptors()
            .get("getIntegrationWorkflow");

        assertThat(
            descriptor.structuredContentShaper()
                .apply("{\"workflow_id\":\"missing\",\"outline\":\"version 1\"}")).isNull();
    }

    @Test
    void testInstructionsDescribeChangingWorkflowsWithOperations() {
        assertThat(contributor.getInstructions(Set.of("createIntegrationWorkflow")))
            .singleElement()
            .asString()
            .contains("operations", "OUTLINE");
        assertThat(contributor.getInstructions(Set.of("createEmbeddedAutomationWorkflow")))
            .singleElement()
            .asString()
            .contains("operations", "OUTLINE");
    }

    @Test
    void testErrorsNameTheRenamedTools() {
        Map<String, ToolCallback> toolCallbacksByName = toolCallbacksByName();

        ToolCallback integrationToolCallback = toolCallbacksByName.get("updateIntegrationWorkflow");

        assertThat(
            integrationToolCallback.call(
                "{\"workflowId\":\"abc\",\"version\":3,\"definition\":\"{}\",\"environment\":\"DEVELOPMENT\"}"))
                    .contains("was modified after version 3 was read", "Call getIntegrationWorkflow")
                    .contains("retry updateIntegrationWorkflow");

        ToolCallback deleteToolCallback = toolCallbacksByName.get("deleteIntegrationWorkflow");

        assertThatThrownBy(() -> deleteToolCallback.call("{\"workflowId\":\"missing\"}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage("Failed to delete workflow: NullPointerException");
    }

    @Test
    void testServesNothingWithoutTheEmbeddedTools() {
        McpServerToolCallbackContributor emptyContributor = new EmbeddedMcpContributorConfiguration()
            .embeddedMcpContributor(emptyProvider(), emptyProvider(), emptyProvider(), emptyProvider(),
                emptyProvider(), emptyProvider(), emptyProvider(), emptyProvider(), emptyProvider(), emptyProvider(),
                emptyProvider());

        assertThat(emptyContributor.getToolCallbacks()).isEmpty();
    }

    private Map<String, ToolCallback> toolCallbacksByName() {
        return contributor.getToolCallbacks()
            .stream()
            .collect(Collectors.toMap(toolCallback -> toolCallback.getToolDefinition()
                .name(), toolCallback -> toolCallback));
    }

    private static McpServerToolCallbackContributor contributor() {
        ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);
        ProjectWorkflowFacade projectWorkflowFacade = mock(ProjectWorkflowFacade.class);

        when(projectWorkflowDTO.getDefinition()).thenReturn("{\"label\":\"Test\"}");
        when(projectWorkflowFacade.getProjectWorkflow("abc")).thenReturn(projectWorkflowDTO);

        IntegrationWorkflowDTO integrationWorkflowDTO = mock(IntegrationWorkflowDTO.class);
        IntegrationWorkflowFacade integrationWorkflowFacade = mock(IntegrationWorkflowFacade.class);

        when(integrationWorkflowDTO.getDefinition()).thenReturn("{\"label\":\"Integration\"}");
        when(integrationWorkflowFacade.getIntegrationWorkflow("abc")).thenReturn(integrationWorkflowDTO);

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of(
                "integrationTools", new IntegrationTools(mock(IntegrationFacade.class)),
                "integrationWorkflowTools",
                new IntegrationWorkflowTools(
                    integrationWorkflowFacade, emptyProvider(), emptyProvider(), emptyProvider()),
                "automationProjectFacade", mock(AutomationProjectFacade.class),
                "embeddedAutomationTools", new EmbeddedAutomationTools(mock(AutomationProjectFacade.class)),
                "embeddedAutomationCodeWorkflowTools",
                new EmbeddedAutomationCodeWorkflowTools(mock(AutomationProjectCodeWorkflowFacade.class)),
                "readEmbeddedAutomationCodeWorkflowTools",
                new ReadEmbeddedAutomationCodeWorkflowTools(
                    mock(AutomationProjectCodeWorkflowFacade.class), mock(AutomationProjectFacade.class)),
                "integrationCodeWorkflowTools",
                new IntegrationCodeWorkflowTools(mock(IntegrationCodeWorkflowFacade.class)),
                "readIntegrationCodeWorkflowTools",
                new ReadIntegrationCodeWorkflowTools(mock(IntegrationCodeWorkflowFacade.class)),
                "projectWorkflowFacade", projectWorkflowFacade,
                "projectWorkflowTools",
                new ProjectWorkflowTools(
                    mock(ComponentDefinitionFacade.class), mock(ProjectFacade.class),
                    projectWorkflowFacade, mock(ScopedProjectGuard.class), emptyProvider(),
                    mock(ToolArtifactRecorder.class), emptyProvider(), emptyProvider(),
                    mock(WorkspaceConnectionFacade.class), mock(WorkspaceFacade.class))));

        StaticListableBeanFactory facadeBeanFactory = new StaticListableBeanFactory(
            Map.of("integrationWorkflowFacade", integrationWorkflowFacade));

        return new EmbeddedMcpContributorConfiguration().embeddedMcpContributor(
            beanFactory.getBeanProvider(AutomationProjectFacade.class),
            beanFactory.getBeanProvider(EmbeddedAutomationCodeWorkflowTools.class),
            beanFactory.getBeanProvider(EmbeddedAutomationTools.class),
            beanFactory.getBeanProvider(IntegrationCodeWorkflowTools.class),
            beanFactory.getBeanProvider(IntegrationTools.class),
            facadeBeanFactory.getBeanProvider(IntegrationWorkflowFacade.class),
            beanFactory.getBeanProvider(IntegrationWorkflowTools.class),
            beanFactory.getBeanProvider(ProjectWorkflowFacade.class),
            beanFactory.getBeanProvider(ProjectWorkflowTools.class),
            beanFactory.getBeanProvider(ReadEmbeddedAutomationCodeWorkflowTools.class),
            beanFactory.getBeanProvider(ReadIntegrationCodeWorkflowTools.class));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
