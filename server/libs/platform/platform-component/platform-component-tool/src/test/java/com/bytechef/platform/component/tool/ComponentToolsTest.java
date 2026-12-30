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

package com.bytechef.platform.component.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.util.AllowedComponentNamesUtils;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.StringProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ComponentDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.tool.ComponentTools.ActionMinimalInfo;
import com.bytechef.platform.component.tool.ComponentTools.ComponentInfo;
import com.bytechef.platform.component.tool.ComponentTools.ComponentMinimalInfo;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools;
import com.bytechef.platform.workflow.validator.WorkflowTaskValidatorImpl;
import com.bytechef.platform.workflow.validator.model.PropertyInfo;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.document.Document;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

class ComponentToolsTest {

    @Mock
    private ComponentDefinitionFacade componentDefinitionFacade;

    @Mock
    private ActionDefinitionFacade actionDefinitionFacade;

    @Mock
    private TriggerDefinitionFacade triggerDefinitionFacade;

    private ComponentTools componentTools;

    @Mock
    private VectorStore vectorStore;

    @BeforeEach
    void beforeEach() {
        MockitoAnnotations.openMocks(this);
        componentTools = new ComponentTools(
            actionDefinitionFacade, componentDefinitionFacade, triggerDefinitionFacade, vectorStore);
    }

    @Test
    void testGetOutputPropertyForTriggerWithOutputSchema() {
        String componentName = "testComponent";
        String triggerName = "testTrigger";
        Integer version = 1;

        StringProperty outputProperty = mock(StringProperty.class);
        when(outputProperty.getName()).thenReturn("result");

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        TriggerDefinition trigger = mock(TriggerDefinition.class);
        when(trigger.getName()).thenReturn(triggerName);
        when(trigger.isOutputDefined()).thenReturn(true);
        when(trigger.isOutputSchemaDefined()).thenReturn(true);
        when(trigger.getOutputResponse()).thenReturn(outputResponse);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of(trigger));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, triggerName, version, null);

        assertNotNull(result);
        assertEquals("result", result.name());
        verify(componentDefinitionFacade).getComponentDefinition(componentName, version);
        verify(triggerDefinitionFacade, never()).executeTrigger(
            anyString(), anyInt(), anyString(), any(), any(), any(), anyMap(), any(), any(), any(), any(), any(),
            anyBoolean());
    }

    @Test
    void testGetOutputPropertyForTriggerWithOutputFunction() {
        String componentName = "testComponent";
        String triggerName = "testTrigger";
        Integer version = 1;

        StringProperty outputProperty = mock(StringProperty.class);
        when(outputProperty.getName()).thenReturn("dynamicResult");

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        TriggerDefinition trigger = mock(TriggerDefinition.class);
        when(trigger.getName()).thenReturn(triggerName);
        when(trigger.isOutputDefined()).thenReturn(true);
        when(trigger.isOutputFunctionDefined()).thenReturn(true);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of(trigger));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        when(triggerDefinitionFacade.executeOutput(
            eq(componentName), eq(version), eq(triggerName), anyMap(), isNull()))
                .thenReturn(outputResponse);

        PropertyInfo result = componentTools.getOutputProperty(componentName, triggerName, version, null);

        assertNotNull(result);
        assertEquals("dynamicResult", result.name());
        verify(triggerDefinitionFacade).executeOutput(eq(componentName), eq(version), eq(triggerName), anyMap(),
            isNull());
    }

    @Test
    void testGetOutputPropertyForActionWithOutputSchema() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        StringProperty outputProperty = mock(StringProperty.class);
        when(outputProperty.getName()).thenReturn("actionResult");

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(true);
        when(action.getOutputResponse()).thenReturn(outputResponse);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, version, null);

        assertNotNull(result);
        assertEquals("actionResult", result.name());
        verify(componentDefinitionFacade).getComponentDefinition(componentName, version);
        verify(actionDefinitionFacade, never()).executePerform(
            anyString(), anyInt(), anyString(), any(), any(), any(), any(), anyString(), anyMap(), anyMap(), anyMap(),
            any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void testGetOutputPropertyForActionWithOutputFunction() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        StringProperty outputProperty = mock(StringProperty.class);
        when(outputProperty.getName()).thenReturn("dynamicActionResult");

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(false);
        when(action.isOutputFunctionDefined()).thenReturn(true);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        when(actionDefinitionFacade.executeOutput(
            eq(componentName), eq(version), eq(actionName), anyMap(), anyMap()))
                .thenReturn(outputResponse);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, version, null);

        assertNotNull(result);
        assertEquals("dynamicActionResult", result.name());
        verify(actionDefinitionFacade).executeOutput(eq(componentName), eq(version), eq(actionName), anyMap(),
            anyMap());
    }

    @Test
    void testGetOutputPropertyForActionWithFailingOutputFunctionNeverExecutesPerform() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(false);
        when(action.isOutputFunctionDefined()).thenReturn(true);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinition.isConnectionRequired()).thenReturn(false);
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        when(actionDefinitionFacade.executeOutput(
            eq(componentName), eq(version), eq(actionName), anyMap(), anyMap()))
                .thenThrow(new IllegalStateException("Output function failed"));

        ExecutionException exception = assertThrows(ExecutionException.class,
            () -> componentTools.getOutputProperty(componentName, actionName, version, null));

        assertEquals(
            "The output function of action '" + actionName + "' failed: IllegalStateException",
            exception.getMessage());
        assertInstanceOf(IllegalStateException.class, exception.getCause());
        verify(actionDefinitionFacade, never()).executePerform(
            any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
            any(), any(), any());
    }

    @Test
    void testGetOutputPropertyForActionRequiringConnectionReportsCause() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(false);
        when(action.isOutputFunctionDefined()).thenReturn(true);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        when(actionDefinitionFacade.executeOutput(
            eq(componentName), eq(version), eq(actionName), anyMap(), anyMap()))
                .thenThrow(new NullPointerException());

        ExecutionException exception = assertThrows(ExecutionException.class,
            () -> componentTools.getOutputProperty(componentName, actionName, version, null));

        String message = exception.getMessage();

        assertTrue(message.contains("needs a " + componentName + " connection"), message);
        assertTrue(message.contains("cause: NullPointerException"), message);
        verify(actionDefinitionFacade, never()).executePerform(
            any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
            any(), any(), any());
    }

    @Test
    void testGetOutputPropertyForOperationNotFound() {
        // Given
        String componentName = "testComponent";
        String operationName = "nonExistentOperation";
        Integer version = 1;

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of());
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        RuntimeException exception = assertThrows(RuntimeException.class,
            () -> componentTools.getOutputProperty(componentName, operationName, version, null));

        assertEquals(
            "Operation '" + operationName + "' not found in component '" + componentName + "'",
            exception.getMessage());
    }

    @Test
    void testGetOutputPropertyIncludesOptions() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        Option option1 = mock(Option.class);

        when(option1.getLabel()).thenReturn("Active");
        when(option1.getValue()).thenReturn("active");

        Option option2 = mock(Option.class);

        when(option2.getLabel()).thenReturn("Inactive");
        when(option2.getValue()).thenReturn("inactive");

        StringProperty outputProperty = mock(StringProperty.class);

        when(outputProperty.getName()).thenReturn("status");
        when(outputProperty.getOptions()).thenReturn(List.of(option1, option2));

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        ActionDefinition action = mock(ActionDefinition.class);

        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(true);
        when(action.getOutputResponse()).thenReturn(outputResponse);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, version, null);

        assertNotNull(result);
        assertEquals(List.of("label:'Active', value:'active'", "label:'Inactive', value:'inactive'"), result.options());
    }

    @Test
    void testGetOutputPropertyReturnsNullWhenOutputResponseIsNull() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(false);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, version, null);

        assertNull(result);
    }

    @Test
    void testGetOutputPropertyReturnsNullWhenOutputSchemaIsNull() {
        String componentName = "testComponent";
        String actionName = "testAction";
        Integer version = 1;

        OutputResponse outputResponse = new OutputResponse(null, null);

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(true);
        when(action.getOutputResponse()).thenReturn(outputResponse);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getVersion()).thenReturn(version);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, version))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, version, null);

        assertNull(result);
    }

    @Test
    void testGetOutputPropertyWithNullVersion() {
        String componentName = "testComponent";
        String actionName = "testAction";

        StringProperty outputProperty = mock(StringProperty.class);
        when(outputProperty.getName()).thenReturn("result");

        OutputResponse outputResponse = new OutputResponse(outputProperty, null);

        ActionDefinition action = mock(ActionDefinition.class);
        when(action.getName()).thenReturn(actionName);
        when(action.isOutputDefined()).thenReturn(true);
        when(action.isOutputSchemaDefined()).thenReturn(true);
        when(action.getOutputResponse()).thenReturn(outputResponse);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getTriggers()).thenReturn(List.of());
        when(componentDefinition.getActions()).thenReturn(List.of(action));
        when(componentDefinitionFacade.getComponentDefinition(componentName, null))
            .thenReturn(componentDefinition);

        PropertyInfo result = componentTools.getOutputProperty(componentName, actionName, null, null);

        assertNotNull(result);
        assertEquals("result", result.name());
        verify(componentDefinitionFacade).getComponentDefinition(componentName, null);
    }

    @Test
    void testSearchComponentsReturnsOnlyAllowedComponentsWhenTheToolContextCarriesTheAllowList() {
        mockComponentDefinitions();

        List<ComponentMinimalInfo> result = componentTools.searchComponents("s", allowListToolContext("slack"));

        assertThat(result)
            .extracting(ComponentMinimalInfo::name)
            .containsExactly("slack");
    }

    @Test
    void testSearchActionsReturnsOnlyActionsOfAllowedComponents() {
        mockComponentDefinitions();

        List<ActionMinimalInfo> result = componentTools.searchActions("send", allowListToolContext("slack"));

        assertThat(result)
            .extracting(ActionMinimalInfo::componentName)
            .containsExactly("slack");
    }

    @Test
    void testSearchesReturnAtMostThirtyResults() {
        List<ComponentDefinition> componentDefinitions = IntStream.range(0, 40)
            .mapToObj(index -> {
                ComponentDefinition componentDefinition = mockComponentDefinition("slack" + index, "sendMessage");

                TriggerDefinition triggerDefinition = mock(TriggerDefinition.class);

                when(triggerDefinition.getName()).thenReturn("newMessage");
                when(componentDefinition.getTriggers()).thenReturn(List.of(triggerDefinition));

                return componentDefinition;
            })
            .toList();

        when(componentDefinitionFacade.getComponentDefinitions()).thenReturn(componentDefinitions);

        assertThat(componentTools.searchActions("message", null)).hasSize(30);
        assertThat(componentTools.searchComponents("slack", null)).hasSize(30);
        assertThat(componentTools.searchTriggers("message", null)).hasSize(30);
    }

    @Test
    void testSearchTasksReturnsMoreThanThirtyResultsWhenAskedTo() {
        List<ComponentDefinition> componentDefinitions = IntStream.range(0, 40)
            .mapToObj(index -> mockComponentDefinition("slack" + index, "sendMessage"))
            .toList();

        when(componentDefinitionFacade.getComponentDefinitions()).thenReturn(componentDefinitions);

        TaskTools taskTools = new TaskTools(
            componentTools, mock(TaskDispatcherTools.class), new WorkflowTaskValidatorImpl());

        assertThat(taskTools.searchTasks("message", "action", 35, null)).hasSize(35);
    }

    @Test
    void testListComponentsWithoutTheAllowListReturnsEverything() {
        mockComponentDefinitions();

        assertThat(componentTools.listComponents(null))
            .extracting(ComponentMinimalInfo::name)
            .containsExactlyInAnyOrder("slack", "salesforce");
        assertThat(componentTools.listComponents(new ToolContext(Map.of("other", "value"))))
            .extracting(ComponentMinimalInfo::name)
            .containsExactlyInAnyOrder("slack", "salesforce");
    }

    @Test
    void testGetComponentRejectsAComponentOutsideTheAllowList() {
        ExecutionException executionException = assertThrows(
            ExecutionException.class,
            () -> componentTools.getComponent("salesforce", null, allowListToolContext("slack")));

        assertEquals(
            "This chat can't use salesforce: it isn't one of the integrations available to this user.",
            executionException.getMessage());
        verify(componentDefinitionFacade, never()).getComponentDefinition(anyString(), any());
    }

    @Test
    void testGetActionRejectsAComponentOutsideTheAllowList() {
        assertThrows(
            ExecutionException.class,
            () -> componentTools.getAction("salesforce", "createRecord", null, allowListToolContext("slack")));

        verify(componentDefinitionFacade, never()).getComponentDefinition(anyString(), any());
    }

    @Test
    void testGetComponentReturnsAnAllowedComponentAndIgnoresAMissingAllowList() {
        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "sendMessage");

        when(componentDefinitionFacade.getComponentDefinition("slack", null)).thenReturn(slackComponentDefinition);

        ComponentInfo allowedComponentInfo = componentTools.getComponent("slack", null, allowListToolContext("slack"));
        ComponentInfo unrestrictedComponentInfo = componentTools.getComponent("slack", null, null);

        assertEquals("slack", allowedComponentInfo.name());
        assertEquals("slack", unrestrictedComponentInfo.name());
    }

    @Test
    void testGetComponentReturnsTheComponentWithoutAReadmeWhenTheReadmeLookupFails() {
        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "sendMessage");

        when(componentDefinitionFacade.getComponentDefinition("slack", null)).thenReturn(slackComponentDefinition);
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
            .thenThrow(new IllegalStateException("No embedding provider is activated"));

        ComponentInfo componentInfo = componentTools.getComponent("slack", null, null);

        assertEquals("slack", componentInfo.name());
        assertNull(componentInfo.readme());
    }

    @Test
    void testGetComponentReturnsTheReadmeFoundForTheComponent() {
        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "sendMessage");

        when(componentDefinitionFacade.getComponentDefinition("slack", null)).thenReturn(slackComponentDefinition);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(new Document("Slack readme")));

        ComponentInfo componentInfo = componentTools.getComponent("slack", null, null);

        assertEquals("Slack readme", componentInfo.readme());
    }

    @Test
    void testTheDefinitionLookupsOfTheToolCallBudgetAreToolsOfTheBuilder() {
        TaskTools taskTools = new TaskTools(
            componentTools, mock(TaskDispatcherTools.class), new WorkflowTaskValidatorImpl());

        List<String> toolNames = Stream.of(ToolCallbacks.from(componentTools, taskTools))
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).containsAll(ToolCallBudget.DEFINITION_LOOKUP_TOOL_NAMES);
    }

    @Test
    void testSearchClusterElementsNamesTheKnownTypesWhenTheTypeDoesNotExist() {
        mockClusterElementComponentDefinition();

        ExecutionException executionException = assertThrows(
            ExecutionException.class, () -> componentTools.searchClusterElements("document_loader", null, null));

        assertThat(executionException.getMessage())
            .contains("document_loader")
            .contains("document_reader, model");
    }

    @Test
    void testSearchClusterElementsReturnsNothingWhenTheComponentHasNoElementOfAKnownType() {
        mockClusterElementComponentDefinition();

        assertThat(componentTools.searchClusterElements("document_reader", "slack", null)).isEmpty();
        assertThat(componentTools.searchClusterElements("document_reader", null, null)).hasSize(1);
        assertThat(componentTools.searchClusterElements("documentReader", null, null)).hasSize(1);
    }

    @Test
    void testReturnsOnlyTheClusterElementTypesOfTheActionOrClusterElement() {
        ClusterElementType agentsClusterElementType = new ClusterElementType(
            "AGENTS", "agents", "Agents", true, false);
        ClusterElementType toolsClusterElementType = new ClusterElementType("TOOLS", "tools", "Tools", true, false);

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinition.getName()).thenReturn("run");

        ClusterElementDefinition agentClusterElementDefinition = mockClusterElementDefinition(
            "agent", agentsClusterElementType);
        ClusterElementDefinition otherClusterElementDefinition = mockClusterElementDefinition(
            "other", agentsClusterElementType);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn("acme");
        when(componentDefinition.isClusterElement()).thenReturn(true);
        when(componentDefinition.getActions()).thenReturn(List.of(actionDefinition));
        when(componentDefinition.getClusterElements()).thenReturn(
            List.of(agentClusterElementDefinition, otherClusterElementDefinition));
        when(componentDefinition.getClusterElementTypes()).thenReturn(
            List.of(agentsClusterElementType, toolsClusterElementType));
        when(componentDefinition.getActionClusterElementTypes()).thenReturn(Map.of("run", List.of("AGENTS")));
        when(componentDefinition.getClusterElementClusterElementTypes()).thenReturn(
            Map.of("agent", List.of("TOOLS")));
        when(componentDefinitionFacade.getComponentDefinition("acme", 1)).thenReturn(componentDefinition);

        assertThat(componentTools.getAction("acme", "run", 1, null)
            .clusterElements()).isEqualTo(Map.of("agents", "array"));
        assertThat(componentTools.getClusterElement("acme", "agent", 1, null)
            .clusterElements()).isEqualTo(Map.of("tools", "array"));
        assertThat(componentTools.getClusterElement("acme", "other", 1, null)
            .clusterElements()).isEqualTo(Map.of("agents", "array", "tools", "array"));
    }

    private void mockClusterElementComponentDefinition() {
        ClusterElementDefinition readerClusterElementDefinition = mockClusterElementDefinition(
            "read", new ClusterElementType("DOCUMENT_READER", "documentReader", "Document Reader", true));
        ClusterElementDefinition modelClusterElementDefinition = mockClusterElementDefinition(
            "chat", new ClusterElementType("MODEL", "model", "Model", true));

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn("acme");
        when(componentDefinition.getClusterElements()).thenReturn(
            List.of(readerClusterElementDefinition, modelClusterElementDefinition));
        when(componentDefinitionFacade.getComponentDefinitions()).thenReturn(List.of(componentDefinition));
    }

    private static ClusterElementDefinition mockClusterElementDefinition(
        String name, ClusterElementType clusterElementType) {

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("acme");
        when(clusterElementDefinition.getName()).thenReturn(name);
        when(clusterElementDefinition.getType()).thenReturn(clusterElementType);

        return clusterElementDefinition;
    }

    private static ToolContext allowListToolContext(String... componentNames) {
        return new ToolContext(
            Map.of(AllowedComponentNamesUtils.TOOL_CONTEXT_ALLOWED_COMPONENT_NAMES_KEY, Set.of(componentNames)));
    }

    private void mockComponentDefinitions() {
        ComponentDefinition slackComponentDefinition = mockComponentDefinition("slack", "sendMessage");
        ComponentDefinition salesforceComponentDefinition = mockComponentDefinition("salesforce", "sendEmail");

        when(componentDefinitionFacade.getComponentDefinitions())
            .thenReturn(List.of(slackComponentDefinition, salesforceComponentDefinition));
    }

    private static ComponentDefinition mockComponentDefinition(String componentName, String actionName) {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        when(actionDefinition.getName()).thenReturn(actionName);
        when(actionDefinition.getDescription()).thenReturn(actionName + " description");

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(componentName);
        when(componentDefinition.getDescription()).thenReturn(componentName + " component");
        when(componentDefinition.getVersion()).thenReturn(1);
        when(componentDefinition.getActions()).thenReturn(List.of(actionDefinition));

        return componentDefinition;
    }
}
